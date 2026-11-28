package app.musicrant.data.media

/**
 * SHA-256 of [bytes] as lowercase hex.
 *
 * Sent with a DM upload request so the server can tell whether this sender already stored
 * these exact bytes and skip the transfer entirely.
 */
expect suspend fun sha256Hex(bytes: ByteArray): String
