package app.musicrant.core.offline

import app.musicrant.core.network.ApiException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@Serializable
private data class Page(val items: List<Int>)

/** D18: the saved copy is served only when the network fails, per account, and wiped on logout. */
class OfflineCacheTest {
    private val cache = OfflineCache()

    @BeforeTest fun clean() = runBlocking { cache.clearAll(); cache.setUser(1) }
    @AfterTest fun tidy() = runBlocking { cache.clearAll() }

    @Test fun servesTheSavedCopyWhenTheNetworkFails() = runBlocking {
        assertEquals(Page(listOf(1, 2)), cache.load("feed", Page.serializer()) { Page(listOf(1, 2)) })
        val offline = cache.load("feed", Page.serializer()) { throw java.io.IOException("no route") }
        assertEquals(Page(listOf(1, 2)), offline)
    }

    @Test fun aServerAnswerIsNeverMasked() = runBlocking {
        cache.load("feed", Page.serializer()) { Page(listOf(1)) }
        assertFailsWith<ApiException> {
            cache.load("feed", Page.serializer()) { throw ApiException(500, "boom") }
        }
        Unit
    }

    @Test fun nothingSavedMeansTheErrorComesThrough() = runBlocking {
        assertFailsWith<java.io.IOException> {
            cache.load("inbox", Page.serializer()) { throw java.io.IOException("no route") }
        }
        Unit
    }

    @Test fun accountsDontSeeEachOthersCopies() = runBlocking {
        cache.load("feed", Page.serializer()) { Page(listOf(7)) }
        cache.setUser(2)
        assertNull(cache.read("feed", Page.serializer()))
        cache.setUser(1)
        assertEquals(Page(listOf(7)), cache.read("feed", Page.serializer()))
    }

    @Test fun logoutWipesEverything() = runBlocking {
        cache.load("feed", Page.serializer()) { Page(listOf(3)) }
        cache.saveSession(Page.serializer(), Page(listOf(9)))
        cache.clearAll()
        assertNull(cache.read("feed", Page.serializer()))
        assertNull(cache.readSession(Page.serializer()))
    }

    @Test fun keepsOnlyTheNewestSixty() = runBlocking {
        repeat(65) { i -> cache.save("chat-$i", Page.serializer(), Page(listOf(i))) }
        assertNull(cache.read("chat-0", Page.serializer()))
        assertNull(cache.read("chat-4", Page.serializer()))
        assertEquals(Page(listOf(5)), cache.read("chat-5", Page.serializer()))
        assertEquals(Page(listOf(64)), cache.read("chat-64", Page.serializer()))
    }
}
