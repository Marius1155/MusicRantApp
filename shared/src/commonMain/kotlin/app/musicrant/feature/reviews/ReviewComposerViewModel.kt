package app.musicrant.feature.reviews

import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.review.CharLimits
import app.musicrant.data.review.MyReviewResponse
import app.musicrant.data.review.OrderingObject
import app.musicrant.data.review.PostAuthor
import app.musicrant.data.review.ReviewResponse
import app.musicrant.data.review.SubReviewResponse
import app.musicrant.feature.compose.PostUploader
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.review.SongRankingEntry
import app.musicrant.data.review.SubReviewItem
import app.musicrant.data.review.SubReviewTopic
import app.musicrant.data.review.SubReviewTopics
import app.musicrant.data.review.Tier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A category rating the user is drafting (DEAFENING). */
data class DraftSubReview(val topic: SubReviewTopic, val stars: Double = 0.0, val text: String = "")

data class ComposerUiState(
    val contentType: String = "",
    val stars: Double = 0.0,
    val title: String = "",
    val text: String = "",
    val textLimit: Int = 5000,
    // Song ranking (project reviews only). null = no ordering attached.
    val canRankSongs: Boolean = false,
    val ranking: List<SongRankingEntry>? = null,
    val rankingLoading: Boolean = false,
    // Category sub-ratings (DEAFENING only).
    val isDeafening: Boolean = false,
    val subreviews: List<DraftSubReview> = emptyList(),
    val topicMenuOpen: Boolean = false,
    val submitting: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
    /** The user's current review of this object, if any (null until checked). */
    val existing: MyReviewResponse? = null,
) {
    /** Writing a new version over a current review (DEAFENING). */
    val isRereview: Boolean get() = existing?.review != null && existing.canReview

    /** Has a current review and isn't allowed another until it's deleted. */
    val blocked: Boolean get() = existing?.let { !it.canReview } ?: false

    /** Topics for this object type not yet added. */
    val availableTopics: List<SubReviewTopic>
        get() = if (!isDeafening) emptyList()
        else SubReviewTopics.forType(contentType).filter { t -> subreviews.none { it.topic.key == t.key } }

    val canSubmit: Boolean
        get() = stars >= 0.5 && !submitting && !blocked &&
            text.length <= textLimit &&
            subreviews.all { it.stars >= 0.5 && it.text.length <= CharLimits.SUBREVIEW }
}

class ReviewComposerViewModel(
    private val repo: ReviewRepository,
    private val contentType: String,
    private val objectId: Long,
    tier: String = Tier.FREE,
    private val uploader: PostUploader,
    /** Who's reviewing, and what (its title), for the "Posting…" copy in the feed. */
    private val author: PostAuthor? = null,
    private val reviewedObject: OrderingObject? = null,
) : ViewModel() {

    private val _ui = MutableStateFlow(
        ComposerUiState(
            contentType = contentType,
            textLimit = CharLimits.review(tier),
            canRankSongs = contentType == "projects",
            isDeafening = tier == Tier.DEAFENING,
        )
    )
    val ui: StateFlow<ComposerUiState> = _ui.asStateFlow()

    init {
        // A best-effort check; the server enforces the same rule (409) if it's skipped.
        viewModelScope.launch {
            runCatching { repo.myReview(contentType, objectId) }
                .onSuccess { mine -> _ui.update { it.copy(existing = mine) } }
        }
    }

    fun setStars(v: Double) = _ui.update { it.copy(stars = v) }
    fun setTitle(v: String) = _ui.update { it.copy(title = v) }
    fun setText(v: String) = _ui.update { it.copy(text = v) }

    // Song ranking

    fun addRanking() {
        val s = _ui.value
        if (!s.canRankSongs || s.ranking != null || s.rankingLoading) return
        _ui.update { it.copy(rankingLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val scaffold = repo.songRanking(objectId)
                _ui.update { it.copy(rankingLoading = false, ranking = scaffold.items) }
            } catch (e: ApiException) {
                _ui.update { it.copy(rankingLoading = false, error = e.message) }
            } catch (e: Throwable) {
                _ui.update { it.copy(rankingLoading = false, error = "Couldn't load the tracklist.") }
            }
        }
    }

    fun removeRanking() = _ui.update { it.copy(ranking = null) }

    fun moveRanking(index: Int, up: Boolean) = moveRanking(index, if (up) index - 1 else index + 1)

    /** Moves the song at [from] to [to], shifting the ones between (drag and drop). */
    fun moveRanking(from: Int, to: Int) = _ui.update { state ->
        val list = state.ranking?.toMutableList() ?: return@update state
        if (from == to || from !in list.indices || to !in list.indices) return@update state
        list.add(to, list.removeAt(from))
        state.copy(ranking = list)
    }

    // Category sub-ratings

    fun openTopicMenu() = _ui.update { it.copy(topicMenuOpen = true) }
    fun closeTopicMenu() = _ui.update { it.copy(topicMenuOpen = false) }

    fun addSubreview(topic: SubReviewTopic) = _ui.update {
        if (it.subreviews.any { sr -> sr.topic.key == topic.key }) it.copy(topicMenuOpen = false)
        else it.copy(subreviews = it.subreviews + DraftSubReview(topic), topicMenuOpen = false)
    }

    fun removeSubreview(index: Int) = _ui.update {
        it.copy(subreviews = it.subreviews.toMutableList().also { l -> if (index in l.indices) l.removeAt(index) })
    }

    fun setSubreviewStars(index: Int, stars: Double) = _ui.update {
        it.copy(subreviews = it.subreviews.mapIndexed { i, sr -> if (i == index) sr.copy(stars = stars) else sr })
    }

    fun setSubreviewText(index: Int, text: String) = _ui.update {
        it.copy(subreviews = it.subreviews.mapIndexed { i, sr -> if (i == index) sr.copy(text = text) else sr })
    }

    /**
     * Same flow as posts (PostUploader): the composer closes, the review shows at the top of
     * the feed as "Posting…", it's created in the background, and a failure is notified.
     */
    @OptIn(ExperimentalTime::class)
    fun submit() {
        val s = _ui.value
        if (!s.canSubmit) return
        val subreviews = s.subreviews.map { SubReviewItem(it.topic.key, it.stars, it.text.trim()) }
        uploader.submitReview(
            local = { tempId ->
                val now = Clock.System.now().toString()
                ReviewResponse(
                    id = tempId, userId = author?.id ?: 0, author = author, kind = "review",
                    stars = s.stars, title = s.title.trim(), text = s.text.trim(),
                    contentType = contentType, objectId = objectId,
                    reviewedObject = reviewedObject,
                    dateCreated = now, dateUpdated = now,
                    subreviews = subreviews.map { SubReviewResponse(it.topic, it.stars, it.text) },
                    versionsCount = (s.existing?.versionsCount ?: 0) + 1,
                )
            },
            create = {
                repo.createReview(
                    contentType = contentType,
                    objectId = objectId,
                    stars = s.stars,
                    title = s.title,
                    text = s.text,
                    subreviews = subreviews,
                    songRanking = s.ranking?.map { it.songId },
                )
            },
        )
        _ui.update { it.copy(done = true) }
    }
}
