package app.musicrant.data.media

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.posix.uint8_tVar

@OptIn(ExperimentalForeignApi::class)
actual suspend fun sha256Hex(bytes: ByteArray): String = withContext(Dispatchers.Default) {
    memScoped {
        val digest = allocArray<uint8_tVar>(CC_SHA256_DIGEST_LENGTH)
        bytes.usePinned { CC_SHA256(it.addressOf(0), bytes.size.toUInt(), digest) }
        digest.readBytes(CC_SHA256_DIGEST_LENGTH)
            .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }
}
