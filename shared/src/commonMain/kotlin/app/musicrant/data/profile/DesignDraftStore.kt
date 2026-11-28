package app.musicrant.data.profile

import com.russhwolf.settings.Settings
import kotlinx.serialization.json.Json

/**
 * The unsaved Profile Studio draft, kept on the device so leaving the studio by accident (a
 * back swipe, a crash, a phone call) never loses work. One draft per account; cleared when the
 * design is saved, removed, or the draft is discarded on purpose.
 */
class DesignDraftStore(private val settings: Settings) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(userId: Long): ProfileDesign? =
        settings.getStringOrNull(key(userId))?.let { runCatching { json.decodeFromString(ProfileDesign.serializer(), it) }.getOrNull() }

    fun save(userId: Long, design: ProfileDesign) {
        runCatching { settings.putString(key(userId), json.encodeToString(ProfileDesign.serializer(), design)) }
    }

    fun clear(userId: Long) = settings.remove(key(userId))

    private fun key(userId: Long) = "profile_design_draft_$userId"
}
