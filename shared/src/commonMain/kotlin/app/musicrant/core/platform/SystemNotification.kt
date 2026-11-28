package app.musicrant.core.platform

/** Posts a notification from the app itself (not a server push), e.g. while it's in the background. */
expect fun showSystemNotification(title: String, body: String)

/**
 * Asks the OS to keep the app running a little after it's backgrounded, so work already under
 * way (an upload) can finish. Returns the function that says it's done. iOS grants ~30 seconds
 * and calls [onExpired] if the time runs out first; on Android the process keeps running
 * anyway, so it's a no-op there.
 */
expect fun beginBackgroundWork(onExpired: () -> Unit = {}): () -> Unit
