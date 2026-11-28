package app.musicrant.data.media

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

actual suspend fun sha256Hex(bytes: ByteArray): String = withContext(Dispatchers.Default) {
    MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
}
