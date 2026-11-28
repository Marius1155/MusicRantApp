package app.musicrant.data.search

import app.musicrant.data.catalog.CardData
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Local cache of search activity: the queries you've typed and the catalog objects
 * you actually opened. Persisted as JSON in the shared Settings; exposed as flows so
 * the recents screen updates live.
 */
class SearchHistoryStore(private val settings: Settings) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _queries = MutableStateFlow(load(KEY_QUERIES, String.serializer()))
    val recentQueries: StateFlow<List<String>> = _queries

    private val _objects = MutableStateFlow(load(KEY_OBJECTS, CardData.serializer()))
    val recentObjects: StateFlow<List<CardData>> = _objects

    fun recordQuery(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) return
        val next = (listOf(q) + _queries.value.filter { !it.equals(q, ignoreCase = true) })
            .take(MAX_QUERIES)
        _queries.value = next
        save(KEY_QUERIES, String.serializer(), next)
    }

    fun recordObject(card: CardData) {
        val next = (listOf(card) + _objects.value.filter {
            !(it.contentType == card.contentType && it.id == card.id)
        }).take(MAX_OBJECTS)
        _objects.value = next
        save(KEY_OBJECTS, CardData.serializer(), next)
    }

    /**
     * Fills in a recent item's picture once its page has loaded. Cards are recorded from
     * whatever was tapped, and many places (song rows, artist credits, event lists) don't
     * carry an image; the page itself always knows it. Only touches items already in the list.
     */
    fun refreshObjectImage(contentType: String, id: Long, imageUrl: String?) {
        if (imageUrl.isNullOrBlank()) return
        val current = _objects.value
        val i = current.indexOfFirst { it.contentType == contentType && it.id == id }
        if (i < 0 || current[i].imageUrl == imageUrl) return
        val next = current.toMutableList().also { it[i] = it[i].copy(imageUrl = imageUrl) }
        _objects.value = next
        save(KEY_OBJECTS, CardData.serializer(), next)
    }

    fun clearQueries() {
        _queries.value = emptyList()
        settings.remove(KEY_QUERIES)
    }

    fun clearObjects() {
        _objects.value = emptyList()
        settings.remove(KEY_OBJECTS)
    }

    private fun <T> load(key: String, element: kotlinx.serialization.KSerializer<T>): List<T> =
        settings.getStringOrNull(key)?.let {
            runCatching { json.decodeFromString(ListSerializer(element), it) }.getOrNull()
        } ?: emptyList()

    private fun <T> save(key: String, element: kotlinx.serialization.KSerializer<T>, value: List<T>) {
        settings.putString(key, json.encodeToString(ListSerializer(element), value))
    }

    private companion object {
        const val KEY_QUERIES = "search_recent_queries"
        const val KEY_OBJECTS = "search_recent_objects"
        const val MAX_QUERIES = 12
        const val MAX_OBJECTS = 24
    }
}
