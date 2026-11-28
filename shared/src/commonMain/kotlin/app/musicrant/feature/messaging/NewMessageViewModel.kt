package app.musicrant.feature.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.messaging.MessagingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The API's cap, including the creator (MAX_GROUP_PARTICIPANTS). */
const val MAX_GROUP_MEMBERS = 250

data class NewMessageUiState(
    val selected: List<PickUser> = emptyList(),
    /** What the user typed; blank means "use the suggested name". */
    val groupName: String = "",
    val busy: Boolean = false,
    val error: String? = null,
) {
    val isGroup: Boolean get() = selected.size > 1

    /** "Ana, Bob & Cara" / "Ana, Bob & 3 others": offered until the user names it. */
    val suggestedName: String get() {
        val names = selected.map { it.name.substringBefore(' ') }
        return when {
            names.size <= 3 -> names.dropLast(1).joinToString(", ") + (if (names.size > 1) " & " else "") + names.last()
            else -> "${names[0]}, ${names[1]} & ${names.size - 2} others"
        }
    }
}

/** One person picked: open (or start) your DM with them. Several: create a group. */
class NewMessageViewModel(private val messaging: MessagingRepository) : ViewModel() {

    private val _ui = MutableStateFlow(NewMessageUiState())
    val ui: StateFlow<NewMessageUiState> = _ui.asStateFlow()

    fun toggle(user: PickUser) = _ui.update { st ->
        val next = if (st.selected.any { it.id == user.id }) st.selected.filterNot { it.id == user.id } else st.selected + user
        st.copy(selected = next, error = null)
    }

    fun setGroupName(v: String) = _ui.update { it.copy(groupName = v) }

    fun start(onOpen: (Long) -> Unit) {
        val st = _ui.value
        if (st.busy || st.selected.isEmpty()) return
        _ui.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching {
                if (st.isGroup) messaging.createGroup(st.groupName.trim().ifBlank { st.suggestedName }, st.selected.map { it.id })
                else messaging.startDm(st.selected.single().id)
            }.onSuccess { conv ->
                _ui.update { it.copy(busy = false) }
                onOpen(conv.id)
            }.onFailure { e ->
                _ui.update {
                    it.copy(busy = false, error = (e as? ApiException)?.message
                        ?: if (st.isGroup) "Couldn't create the group." else "Couldn't start that conversation.")
                }
            }
        }
    }
}
