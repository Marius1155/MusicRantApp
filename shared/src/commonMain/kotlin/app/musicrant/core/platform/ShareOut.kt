package app.musicrant.core.platform

/** Hands [text] to the OS share UI: Android's app chooser, iOS's share sheet. */
expect fun shareExternally(text: String)
