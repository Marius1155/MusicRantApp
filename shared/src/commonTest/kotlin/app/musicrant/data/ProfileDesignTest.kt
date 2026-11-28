package app.musicrant.data

import app.musicrant.data.profile.AvatarStyle
import app.musicrant.data.profile.BorderSpec
import app.musicrant.data.profile.DesignPresets
import app.musicrant.data.profile.Sticker
import app.musicrant.data.profile.TextSpec
import app.musicrant.data.profile.ElementLayout
import app.musicrant.data.profile.ProfileDesign
import app.musicrant.data.profile.reflowed
import app.musicrant.data.profile.sanitized
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProfileDesignTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    @Test
    fun anEmptyOrPartialDocumentFallsBackToDefaults() {
        assertEquals(ProfileDesign(), json.decodeFromString(ProfileDesign.serializer(), "{}"))
        val partial = json.decodeFromString(ProfileDesign.serializer(), """{"avatar":{"size":200,"shape":{"kind":"star"}},"future_option":true}""")
        assertEquals(200f, partial.avatar.size)
        assertEquals("star", partial.avatar.shape.kind)
        assertEquals(ProfileDesign().banner, partial.banner)
    }

    @Test
    fun aPieceStrandedOutsideTheHeaderIsPulledBackIn() {
        val stuck = ProfileDesign(canvasHeight = 400f).let { d ->
            d.copy(layout = d.layout + ("name" to ElementLayout(x = 1.3f, y = 460f, scale = 9f)))
        }
        val fixed = stuck.sanitized().layout.getValue("name")
        assertEquals(1f, fixed.x)
        assertEquals(400f, fixed.y)
        assertEquals(4f, fixed.scale)
    }

    @Test
    fun everyPresetSurvivesARoundTrip() {
        DesignPresets.all.forEach { (_, preset) ->
            val text = json.encodeToString(ProfileDesign.serializer(), preset)
            assertEquals(preset, json.decodeFromString(ProfileDesign.serializer(), text))
        }
    }

    @Test
    fun thereAreAtLeastTenLooksWithDistinctNamesAndNoneFadesOrGlows() {
        assertTrue(DesignPresets.all.size >= 10)
        assertEquals(DesignPresets.all.size, DesignPresets.all.map { it.first }.toSet().size)
        DesignPresets.all.forEach { (name, d) ->
            assertEquals(d, d.sanitized(), "$name is changed by sanitizing")
            assertEquals(0f, d.banner.fadeBottom + d.banner.fadeTop + d.banner.fadeLeft + d.banner.fadeRight, "$name fades its banner")
            assertEquals("none", d.effects.particles, name)
            assertTrue(d.avatar.border.style !in setOf("glow", "rainbow", "gradient"), name)
            assertTrue(d.stickers.all(DesignPresets::isPresetSticker), "$name: look stickers need ids below zero")
        }
    }

    /**
     * The picture and the buttons are the two pieces whose size is known without measuring
     * text. On the narrowest and a typical phone they must sit fully on screen and inside the
     * header (the buttons are widest on your own profile: "Edit profile" + "Customize").
     */
    @Test
    fun everyLookKeepsThePictureAndButtonsOnScreen() {
        val buttonsWidth = 280f
        val buttonsHeight = 40f
        DesignPresets.all.forEach { (name, d) ->
            for (screen in listOf(360f, 393f)) {
                val a = d.layout.getValue("avatar")
                val border = if (d.avatar.border.style == "none") 0f else d.avatar.border.width
                val avatar = (d.avatar.size + 2 * (border + d.avatar.border.gap)) * a.scale
                assertTrue(a.x * screen - avatar / 2 >= 0f && a.x * screen + avatar / 2 <= screen, "$name: picture off screen at $screen")
                assertTrue(a.y - avatar / 2 >= 0f && a.y + avatar / 2 <= d.canvasHeight, "$name: picture outside the header")

                val b = d.layout.getValue("buttons")
                val bw = buttonsWidth * b.scale
                assertTrue(b.x * screen - bw / 2 >= 0f && b.x * screen + bw / 2 <= screen, "$name: buttons off screen at $screen")
                assertTrue(b.y + buttonsHeight * b.scale / 2 <= d.canvasHeight, "$name: buttons outside the header")
                // The picture and the buttons never overlap.
                val apart = kotlin.math.abs(a.x * screen - b.x * screen) >= (avatar + bw) / 2 ||
                    kotlin.math.abs(a.y - b.y) >= (avatar + buttonsHeight * b.scale) / 2
                assertTrue(apart, "$name: buttons under the picture at $screen")

                val stats = d.layout.getValue("stats")
                assertTrue(stats.y + 30f <= d.canvasHeight, "$name: stats cut off")
            }
        }
    }

    @Test
    fun aLongBioPushesWhatIsBelowItDownAndLeavesTheRestAlone() {
        for ((name, look) in DesignPresets.all) {
            val bioY = look.layout.getValue("bio").y
            val grown = look.reflowed(60f)
            assertEquals(look.canvasHeight + 60f, grown.canvasHeight, name)
            assertEquals(bioY + 30f, grown.layout.getValue("bio").y, name)
            assertEquals(look.layout.getValue("banner"), grown.layout.getValue("banner"), name)
            for ((id, l) in look.layout) {
                if (id == "bio" || id == "banner") continue
                assertEquals(if (l.y > bioY) l.y + 60f else l.y, grown.layout.getValue(id).y, "$name $id")
            }
            assertEquals(look, look.reflowed(0f), name)
        }
    }

    @Test
    fun cleaningUpADesignLeavesEveryLookAsItIs() {
        // The bounds are for hand-built designs; they must never touch what the app itself makes.
        DesignPresets.all.forEach { (name, look) -> assertEquals(look, look.sanitized(), name) }
    }

    @Test
    fun anAbsurdDesignIsBroughtBackToWhatAPhoneCanDraw() {
        val wild = ProfileDesign(
            name = TextSpec(size = 1e9f),
            avatar = AvatarStyle(size = 1e9f, border = BorderSpec(width = 1e9f)),
            stickers = List(5000) { Sticker(id = it.toLong(), size = 1e9f) },
        ).sanitized()
        assertTrue(wild.name.size <= 120f)
        assertTrue(wild.avatar.size <= 360f && wild.avatar.border.width <= 64f)
        assertTrue(wild.stickers.size <= 100 && wild.stickers.all { it.size <= 400f })
    }
}
