package app.musicrant.core.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

actual fun fileSize(path: String): Long = File(path).let { if (it.exists()) it.length() else -1L }

/**
 * Fixed-length streaming: the connection sends a Content-Length (a presigned S3 PUT refuses
 * chunked bodies) and reads the file 64 KB at a time, so a clip is never in memory whole.
 */
actual suspend fun putFile(url: String, headers: Map<String, String>, contentType: String, path: String) {
    withContext(Dispatchers.IO) {
        val file = File(path)
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "PUT"
            conn.doOutput = true
            conn.connectTimeout = 30_000
            conn.readTimeout = 120_000
            conn.setFixedLengthStreamingMode(file.length())
            headers.forEach { (name, value) ->
                if (!name.equals("Content-Type", ignoreCase = true)) conn.setRequestProperty(name, value)
            }
            conn.setRequestProperty("Content-Type", contentType)
            conn.outputStream.use { out ->
                file.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()  // a removed clip stops mid-upload
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                }
            }
            val status = conn.responseCode
            if (status !in 200..299) {
                val body = runCatching { conn.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
                error("Upload failed ($status): ${body.take(300)}")
            }
        } finally {
            conn.disconnect()
        }
    }
}
