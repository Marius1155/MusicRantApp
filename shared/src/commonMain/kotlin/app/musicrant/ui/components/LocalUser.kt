package app.musicrant.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/** The signed-in user's id, so cards can show owner-only actions (e.g. delete). */
val LocalCurrentUserId = staticCompositionLocalOf<Long?> { null }

/** The signed-in user's tier code (Tier.*), which sets how long their posts stay editable. */
val LocalCurrentUserTier = staticCompositionLocalOf { "free" }

/** Opens the full editor for one of your posts or replies (reviews edit in a sheet). */
val LocalEditPost = staticCompositionLocalOf<(app.musicrant.data.review.ReviewResponse) -> Unit> { {} }

/** Deletes a post/review by id (wired to PostActions at the app root). */
val LocalDeletePost = staticCompositionLocalOf<(Long) -> Unit> { {} }
