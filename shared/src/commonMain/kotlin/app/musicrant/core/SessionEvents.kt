package app.musicrant.core

import app.musicrant.data.review.ReviewResponse
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Something the user did that other screens already on the stack should reflect. */
sealed interface SessionEvent {
    /** Picture, banner, name, bio or colours changed. */
    data class ProfileChanged(val userId: Long) : SessionEvent
    /** A post, review or reply was published. */
    data class PostCreated(val post: ReviewResponse) : SessionEvent
    /**
     * A video post the user just shared, shown to them straight away (negative id, playing
     * from the phone) while it finishes uploading/processing in the background.
     */
    data class PostPending(val post: ReviewResponse) : SessionEvent
    /** The pending post [tempId] went up as [created], or failed ([created] null): swap or drop it. */
    data class PostPendingDone(val tempId: Long, val created: ReviewResponse?) : SessionEvent
}

/**
 * Screens stay alive under the ones pushed over them (and across tabs), so they don't reload by
 * themselves when you come back. Instead of each exit path remembering to poke them (the swipe
 * back gesture didn't), whatever changes something announces it here and whoever shows it
 * listens.
 */
object SessionEvents {
    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    fun emit(event: SessionEvent) {
        _events.tryEmit(event)
    }
}
