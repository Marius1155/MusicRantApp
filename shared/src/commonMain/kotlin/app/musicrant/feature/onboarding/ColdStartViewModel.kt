package app.musicrant.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.catalog.CardData
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.search.SearchRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One musical object the user picked to rate: stars are required, title is optional. */
data class RatingDraft(
    val card: CardData,
    val stars: Double = 0.0,
    val title: String = "",
)

data class ColdStartUiState(
    val query: String = "",
    val results: List<CardData> = emptyList(),
    val searching: Boolean = false,
    val picks: List<RatingDraft> = emptyList(),
    val submitting: Boolean = false,
    val error: String? = null,
) {
    val atLimit: Boolean get() = picks.size >= MAX_PICKS
    val canSubmit: Boolean get() = picks.any { it.stars > 0.0 } && !submitting

    companion object { const val MAX_PICKS = 5 }
}

/** Backs the first-run rating flow: search reviewable music, pick up to five, rate each (title
 * optional, no body), then submit as basic reviews. Everything here is skippable. */
class ColdStartViewModel(
    private val search: SearchRepository,
    private val reviews: ReviewRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow(ColdStartUiState())
    val ui: StateFlow<ColdStartUiState> = _ui.asStateFlow()
    private var searchJob: Job? = null

    fun setQuery(q: String) {
        _ui.update { it.copy(query = q) }
        searchJob?.cancel()
        if (q.isBlank()) {
            _ui.update { it.copy(results = emptyList(), searching = false) }
            return
        }
        _ui.update { it.copy(searching = true) }
        searchJob = viewModelScope.launch {
            delay(300)
            runCatching { search.searchMusic(q).items.filter { c -> c.reviewable } }
                .onSuccess { res -> _ui.update { it.copy(results = res, searching = false) } }
                .onFailure { _ui.update { it.copy(searching = false) } }
        }
    }

    fun pick(card: CardData) {
        _ui.update { s ->
            when {
                s.picks.any { it.card.contentType == card.contentType && it.card.id == card.id } -> s
                s.picks.size >= ColdStartUiState.MAX_PICKS -> s
                else -> s.copy(picks = s.picks + RatingDraft(card))
            }
        }
    }

    fun remove(index: Int) = _ui.update {
        it.copy(picks = it.picks.toMutableList().also { l -> if (index in l.indices) l.removeAt(index) })
    }

    fun setStars(index: Int, stars: Double) = _ui.update {
        it.copy(picks = it.picks.mapIndexed { i, d -> if (i == index) d.copy(stars = stars) else d })
    }

    fun setTitle(index: Int, title: String) = _ui.update {
        it.copy(picks = it.picks.mapIndexed { i, d -> if (i == index) d.copy(title = title) else d })
    }

    /** Submit every rated pick as a basic review, then hand back to the caller. Unrated picks
     * are ignored. A failure still lets the user proceed — onboarding must never trap them. */
    fun submit(onDone: () -> Unit) {
        val rated = _ui.value.picks.filter { it.stars > 0.0 }
        if (rated.isEmpty()) { onDone(); return }
        _ui.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            var failed = 0
            for (draft in rated) {
                runCatching {
                    reviews.createReview(
                        contentType = draft.card.contentType,
                        objectId = draft.card.id,
                        stars = draft.stars,
                        title = draft.title.trim(),
                        text = "",
                    )
                }.onFailure { failed++ }
            }
            _ui.update { it.copy(submitting = false) }
            onDone()
        }
    }
}
