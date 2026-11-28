package app.musicrant.core.offline

import app.musicrant.core.network.appJson
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * The last copy of the screens people open most (feed, following, notifications, inbox, a
 * chat's latest messages, profiles), saved on every successful load and served when the network
 * isn't there (audit D18). One folder per signed-in account, wiped on logout and before a new
 * login, so nothing from one account is ever shown to another. Small JSON files; the newest
 * [MAX_ENTRIES] are kept.
 */
class OfflineCache {
    private val mutex = Mutex()
    private var userId: Long? = null
    private var index: MutableList<String>? = null

    /** The signed-in account whose folder is used; null = none (nothing is read or written). */
    fun setUser(id: Long?) {
        if (id != userId) index = null
        userId = id
    }

    /**
     * [fetch] from the network and keep the result; if the network fails, the saved copy (or
     * the original error when there's none). A server answer (4xx/5xx) is never masked.
     */
    suspend fun <T> load(key: String, serializer: KSerializer<T>, fetch: suspend () -> T): T {
        try {
            val fresh = fetch()
            save(key, serializer, fresh)
            return fresh
        } catch (e: Throwable) {
            if (!Connectivity.isNetworkFailure(e)) throw e
            return read(key, serializer) ?: throw e
        }
    }

    suspend fun <T> save(key: String, serializer: KSerializer<T>, value: T) {
        val dir = userDir() ?: return
        val text = runCatching { appJson.encodeToString(serializer, value) }.getOrNull() ?: return
        mutex.withLock {
            writeTextAtomically(dir + fileName(key), text)
            val keys = loadIndex(dir)
            keys.remove(key)
            keys.add(0, key)
            while (keys.size > MAX_ENTRIES) deleteFile(dir + fileName(keys.removeAt(keys.lastIndex)))
            writeTextAtomically(dir + INDEX, appJson.encodeToString(ListSerializer(String.serializer()), keys))
        }
    }

    suspend fun <T> read(key: String, serializer: KSerializer<T>): T? {
        val dir = userDir() ?: return null
        val text = mutex.withLock { readText(dir + fileName(key)) } ?: return null
        return runCatching { appJson.decodeFromString(serializer, text) }.getOrNull()
    }

    /** The signed-in user, to open the app with when it starts offline. Not per-account. */
    suspend fun <T> saveSession(serializer: KSerializer<T>, value: T) = mutex.withLock {
        writeTextAtomically(root() + SESSION, appJson.encodeToString(serializer, value))
    }

    suspend fun <T> readSession(serializer: KSerializer<T>): T? {
        val text = mutex.withLock { readText(root() + SESSION) } ?: return null
        return runCatching { appJson.decodeFromString(serializer, text) }.getOrNull()
    }

    /** Logout, a refused session, or a new login: everything goes. */
    suspend fun clearAll() = mutex.withLock {
        deleteDirectory(root())
        index = null
    }

    private fun root(): String = offlineCacheDir().trimEnd('/') + "/"

    private fun userDir(): String? = userId?.let { root() + "u$it/" }

    private fun loadIndex(dir: String): MutableList<String> = index ?: (
        readText(dir + INDEX)
            ?.let { runCatching { appJson.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() }
            ?.toMutableList() ?: mutableListOf()
    ).also { index = it }

    private fun fileName(key: String) = key.map { if (it.isLetterOrDigit() || it == '-') it else '_' }.joinToString("") + ".json"

    private companion object {
        const val MAX_ENTRIES = 60
        const val INDEX = "index.json"
        const val SESSION = "session.json"
    }
}

/** A folder for this cache inside the app's own cache directory (created if needed). */
expect fun offlineCacheDir(): String

/** Writes [text] to [path] via a temp file and a rename, so a crash never leaves half a file. */
expect fun writeTextAtomically(path: String, text: String)

expect fun readText(path: String): String?

expect fun deleteFile(path: String)

expect fun deleteDirectory(path: String)
