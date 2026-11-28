package app.musicrant.data.profile

import kotlinx.serialization.Serializable

/**
 * A DEAFENING member's profile design: everything about how the top of their profile looks
 * and moves. Stored as one JSON document on their account (PUT /users/me/profile-design) and
 * drawn by ProfileDesignRenderer, both on the profile and live in Profile Studio.
 *
 * Every field has a default, so older documents keep working as options are added. Colors are
 * "#RRGGBB" strings; positions/sizes are in dp except x, which is a fraction of the width
 * (so a layout keeps its look on any phone).
 */
@Serializable
data class ProfileDesign(
    val version: Int = 1,
    /** Height of the designed header area, in dp. */
    val canvasHeight: Float = 560f,
    val page: PageStyle = PageStyle(),
    val banner: BannerStyle = BannerStyle(),
    val avatar: AvatarStyle = AvatarStyle(),
    val name: TextSpec = TextSpec(size = 28f, weight = 800, font = "title"),
    val handle: TextSpec = TextSpec(size = 16f, weight = 500, useAccent = true),
    val meta: TextSpec = TextSpec(size = 13f, weight = 600, opacity = 0.7f),
    val bio: BioStyle = BioStyle(),
    val stats: StatsStyle = StatsStyle(),
    val buttons: ButtonsStyle = ButtonsStyle(),
    val tabs: TabsStyle = TabsStyle(),
    /** Where each piece sits; keys are [DesignElement] ids. */
    val layout: Map<String, ElementLayout> = DesignPresets.classicLayout,
    val stickers: List<Sticker> = emptyList(),
    val effects: Effects = Effects(),
    /** The accent used for handles, active tabs and highlights; null = the profile's own. */
    val accent: String? = null,
    /** Text color on the page; null = the theme's. */
    val ink: String? = null,
)

/**
 * Every piece and sticker pulled back inside the header. A piece whose centre sits outside the
 * header is still drawn, but a phone only delivers touches inside it, so it could no longer be
 * selected or moved. This also rescues designs saved before positions were kept in bounds.
 */
fun ProfileDesign.sanitized(): ProfileDesign {
    val h = canvasHeight.coerceIn(260f, 1400f)
    return copy(
        canvasHeight = h,
        page = page.copy(
            background = page.background.bounded(),
            postCardOpacity = page.postCardOpacity.coerceIn(0f, 1f),
            postCardCorner = page.postCardCorner.coerceIn(0f, 64f),
        ),
        banner = banner.copy(
            height = banner.height.coerceIn(250f, 600f),
            fill = banner.fill.bounded(),
            shape = banner.shape.bounded(),
            border = banner.border.bounded(),
            fadeTop = banner.fadeTop.coerceIn(0f, 1f),
            fadeBottom = banner.fadeBottom.coerceIn(0f, 1f),
            fadeLeft = banner.fadeLeft.coerceIn(0f, 1f),
            fadeRight = banner.fadeRight.coerceIn(0f, 1f),
            blur = banner.blur.coerceIn(0f, 60f),
            dim = banner.dim.coerceIn(0f, 1f),
        ),
        avatar = avatar.copy(
            size = avatar.size.coerceIn(32f, 360f),
            shape = avatar.shape.bounded(),
            border = avatar.border.bounded(),
            shadow = avatar.shadow.coerceIn(0f, 64f),
            halo = avatar.halo.bounded(),
            haloWidth = avatar.haloWidth.coerceIn(0f, 64f),
        ),
        name = name.bounded(),
        handle = handle.bounded(),
        meta = meta.bounded(),
        bio = bio.copy(
            text = bio.text.bounded(),
            card = bio.card.bounded(),
            cardCorner = bio.cardCorner.coerceIn(0f, 64f),
            cardBorder = bio.cardBorder.bounded(),
            padding = bio.padding.coerceIn(0f, 64f),
        ),
        stats = stats.copy(fill = stats.fill.bounded(), corner = stats.corner.coerceIn(0f, 64f), border = stats.border.bounded()),
        buttons = buttons.copy(fill = buttons.fill.bounded(), border = buttons.border.bounded()),
        tabs = tabs.copy(fill = tabs.fill.bounded()),
        effects = effects.copy(
            particleDensity = effects.particleDensity.coerceIn(0f, 1f),
            grain = effects.grain.coerceIn(0f, 1f),
            vignette = effects.vignette.coerceIn(0f, 1f),
        ),
        layout = layout.mapValues { (_, l) ->
            l.copy(
                x = l.x.coerceIn(0f, 1f),
                y = l.y.coerceIn(0f, h),
                scale = l.scale.coerceIn(0.2f, 4f),
                width = l.width?.coerceIn(0.2f, 1.2f),
                opacity = l.opacity.coerceIn(0.1f, 1f),
            )
        },
        stickers = stickers.take(MAX_STICKERS).map { s ->
            s.copy(
                x = s.x.coerceIn(0f, 1f), y = s.y.coerceIn(0f, h), size = s.size.coerceIn(12f, 400f),
                opacity = s.opacity.coerceIn(0f, 1f), text = s.text.take(48), fill = s.fill.bounded(),
            )
        },
    )
}

/** The server's cap too. Each sticker can carry its own running animation. */
const val MAX_STICKERS = 100

// A design is another person's data by the time a visitor draws it. Everything measurable is
// held to what a phone can lay out: one absurd size or width in a hand-built design would
// otherwise crash the app of everyone who opens that profile.
private fun Fill.bounded() = copy(
    colors = colors.take(8),
    tile = tile.coerceIn(4f, 512f),
    blur = blur.coerceIn(0f, 60f),
    dim = dim.coerceIn(0f, 1f),
    opacity = opacity.coerceIn(0f, 1f),
)

private fun BorderSpec.bounded() = copy(
    width = width.coerceIn(0f, 64f),
    fill = fill.bounded(),
    glow = glow.coerceIn(0f, 96f),
    gap = gap.coerceIn(0f, 64f),
)

private fun ShapeSpec.bounded() = copy(corner = corner.coerceIn(0f, 1f), points = points.coerceIn(3, 24))

private fun TextSpec.bounded() = copy(
    size = size.coerceIn(6f, 120f),
    weight = weight.coerceIn(100, 900),
    letterSpacing = letterSpacing.coerceIn(-8f, 40f),
    shadowBlur = shadowBlur.coerceIn(0f, 64f),
    gradient = gradient?.bounded(),
    opacity = opacity.coerceIn(0f, 1f),
)

/** The pieces of a profile header that can be moved, resized, rotated, hidden and layered. */
enum class DesignElement(val id: String, val label: String) {
    Banner("banner", "Banner"),
    Avatar("avatar", "Picture"),
    Name("name", "Name"),
    Handle("handle", "@handle"),
    Meta("meta", "Details"),
    Bio("bio", "Bio"),
    Buttons("buttons", "Buttons"),
    Stats("stats", "Stats");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
    }
}

@Serializable
data class ElementLayout(
    /** Center, as a fraction of the width (0 = left edge, 1 = right edge). */
    val x: Float = 0.5f,
    /** Center, in dp from the top of the header. */
    val y: Float = 100f,
    val scale: Float = 1f,
    /** Degrees, clockwise. */
    val rotation: Float = 0f,
    /** Stacking order: higher is on top. */
    val z: Int = 0,
    val visible: Boolean = true,
    val opacity: Float = 1f,
    /** Width as a fraction of the screen (text blocks, banner, stats); null = its natural width. */
    val width: Float? = null,
)

/**
 * The design with room made for a bio [growth] dp taller than the two lines a layout allows for:
 * the bio keeps its top edge, every piece and sticker below it moves down and the header grows
 * by the same amount. The banner stays put (it is the backdrop, not part of the column).
 */
fun ProfileDesign.reflowed(growth: Float): ProfileDesign {
    val bioY = layout[DesignElement.Bio.id]?.y
    if (growth <= 0f || bioY == null) return this
    return copy(
        canvasHeight = canvasHeight + growth,
        layout = layout.mapValues { (id, l) ->
            when {
                id == DesignElement.Banner.id -> l
                id == DesignElement.Bio.id -> l.copy(y = l.y + growth / 2f)
                l.y > bioY -> l.copy(y = l.y + growth)
                else -> l
            }
        },
        stickers = stickers.map { if (it.y > bioY) it.copy(y = it.y + growth) else it },
    )
}

/**
 * How a surface is painted: nothing, one color, a gradient, a photo, or a repeating pattern
 * image. Used for the page, the banner, borders, cards, buttons and stickers alike.
 */
@Serializable
data class Fill(
    /** none | solid | linear | radial | sweep | image | pattern */
    val type: String = "none",
    val colors: List<String> = listOf("#7F5AF0", "#2CB67D"),
    /** Linear gradients: degrees (0 = left→right, 90 = top→bottom). */
    val angle: Float = 90f,
    /** image / pattern: an uploaded design image. */
    val imageUrl: String? = null,
    /** pattern: size of one tile, dp. */
    val tile: Float = 64f,
    /** image: blur radius, dp. */
    val blur: Float = 0f,
    /** A wash of [tint] over images (0..1), for readability. */
    val dim: Float = 0f,
    val tint: String = "#000000",
    val opacity: Float = 1f,
)

@Serializable
data class BorderSpec(
    /** none | solid | dashed | dotted | double | gradient | rainbow | glow | pattern */
    val style: String = "none",
    val width: Float = 4f,
    val fill: Fill = Fill(type = "solid", colors = listOf("#FFFFFF")),
    /** Rotate the border's gradient continuously. */
    val spin: Boolean = false,
    /** glow: how far it spreads, dp. */
    val glow: Float = 12f,
    /** Gap between the border and the picture, dp. */
    val gap: Float = 0f,
)

@Serializable
data class ShapeSpec(
    /** circle | rounded | square | squircle | hexagon | octagon | diamond | star | heart | flower | blob | arch | ticket | wave */
    val kind: String = "circle",
    /** rounded: corner radius as a fraction of the short side (0..0.5). */
    val corner: Float = 0.18f,
    /** star / flower: number of points or petals. */
    val points: Int = 5,
)

@Serializable
data class PageStyle(
    /** Behind the whole profile, posts included. */
    val background: Fill = Fill(type = "none"),
    /** Slow background motion: none | drift | aurora | pulse */
    val motion: String = "none",
    /** Posts over a custom background sit on cards so they stay readable. */
    val postCards: Boolean = true,
    val postCardColor: String? = null,
    val postCardOpacity: Float = 0.92f,
    val postCardCorner: Float = 18f,
)

@Serializable
data class BannerStyle(
    /** Show the banner photo (if they have one) inside [fill]'s frame. */
    val usePhoto: Boolean = true,
    /** Behind/instead of the photo. */
    val fill: Fill = Fill(type = "linear", colors = listOf("#7F5AF0", "#2CB67D")),
    /** At least 250, so it reaches the top of the screen and halfway down the picture. */
    val height: Float = 250f,
    val shape: ShapeSpec = ShapeSpec(kind = "rounded", corner = 0f),
    val border: BorderSpec = BorderSpec(),
    /** Fade edges into the page (0..1 of the banner's size). */
    val fadeTop: Float = 0f,
    val fadeBottom: Float = 0.45f,
    val fadeLeft: Float = 0f,
    val fadeRight: Float = 0f,
    val blur: Float = 0f,
    val dim: Float = 0f,
)

@Serializable
data class AvatarStyle(
    val size: Float = 150f,
    val shape: ShapeSpec = ShapeSpec(),
    val border: BorderSpec = BorderSpec(style = "solid", width = 5f),
    val shadowColor: String = "#000000",
    val shadow: Float = 18f,
    /** none | float | pulse | spin | wobble | bounce */
    val motion: String = "none",
    /** A second ring outside the border. */
    val halo: Fill = Fill(type = "none"),
    val haloWidth: Float = 10f,
)

@Serializable
data class TextSpec(
    /** default | title | serif | mono | cursive */
    val font: String = "default",
    val size: Float = 16f,
    val weight: Int = 400,
    val italic: Boolean = false,
    val upper: Boolean = false,
    val letterSpacing: Float = 0f,
    /** null = the page ink. */
    val color: String? = null,
    /** Use the design's accent instead of [color]. */
    val useAccent: Boolean = false,
    /** start | center | end */
    val align: String = "center",
    val shadowColor: String? = null,
    val shadowBlur: Float = 8f,
    /** Paint the letters with a gradient instead of a flat color. */
    val gradient: Fill? = null,
    val opacity: Float = 1f,
)

@Serializable
data class BioStyle(
    val text: TextSpec = TextSpec(size = 15f),
    /** A card behind the bio. */
    val card: Fill = Fill(type = "none", colors = listOf("#000000"), opacity = 0.25f),
    val cardCorner: Float = 18f,
    val cardBorder: BorderSpec = BorderSpec(),
    val padding: Float = 12f,
)

@Serializable
data class StatsStyle(
    /** bar | chips | minimal | stacked */
    val style: String = "bar",
    val fill: Fill = Fill(type = "solid", colors = listOf("#7F5AF0")),
    val ink: String = "#FFFFFF",
    val corner: Float = 14f,
    val border: BorderSpec = BorderSpec(),
    val showPosts: Boolean = true,
    val showReviews: Boolean = true,
    val showFollowers: Boolean = true,
    val showFollowing: Boolean = true,
)

@Serializable
data class ButtonsStyle(
    val fill: Fill = Fill(type = "solid", colors = listOf("#7F5AF0")),
    val ink: String = "#FFFFFF",
    /** pill | rounded | square | outline */
    val style: String = "pill",
    val border: BorderSpec = BorderSpec(),
)

@Serializable
data class TabsStyle(
    val fill: Fill = Fill(type = "solid", colors = listOf("#7F5AF0")),
    val ink: String = "#FFFFFF",
)

/** A decoration placed anywhere on the header. */
@Serializable
data class Sticker(
    val id: Long = 0,
    /** star | heart | note | sparkle | bolt | disc | flame | crown | moon | flower | circle | emoji | text */
    val kind: String = "star",
    /** emoji / text stickers: what to show. */
    val text: String = "",
    val fill: Fill = Fill(type = "solid", colors = listOf("#FFD166")),
    val x: Float = 0.5f,
    val y: Float = 100f,
    val size: Float = 48f,
    val rotation: Float = 0f,
    val z: Int = 5,
    val opacity: Float = 1f,
    /** none | spin | float | pulse | twinkle */
    val motion: String = "none",
)

@Serializable
data class Effects(
    /** How the header arrives when the profile opens: none | fade | rise | pop | stagger | slide */
    val entrance: String = "stagger",
    /** Floating particles over the background: none | sparkles | notes | hearts | stars | bubbles | confetti | snow */
    val particles: String = "none",
    val particleColor: String = "#FFFFFF",
    /** 0..1 */
    val particleDensity: Float = 0.4f,
    /** Soft shine that sweeps across the header now and then. */
    val shimmer: Boolean = false,
    /** Grain over the whole header, 0..1. */
    val grain: Float = 0f,
    /** A vignette darkening the header's edges, 0..1. */
    val vignette: Float = 0f,
)

/** Ready-made starting points in Profile Studio. */
object DesignPresets {
    val classicLayout: Map<String, ElementLayout> = mapOf(
        "banner" to ElementLayout(x = 0.5f, y = 125f, width = 1f, z = 0),
        "avatar" to ElementLayout(x = 0.5f, y = 220f, z = 3),
        "name" to ElementLayout(x = 0.5f, y = 322f, width = 0.9f, z = 2),
        "handle" to ElementLayout(x = 0.5f, y = 352f, width = 0.9f, z = 2),
        "meta" to ElementLayout(x = 0.5f, y = 376f, width = 0.9f, z = 2),
        "bio" to ElementLayout(x = 0.5f, y = 420f, width = 0.86f, z = 2),
        "buttons" to ElementLayout(x = 0.5f, y = 474f, z = 2),
        "stats" to ElementLayout(x = 0.5f, y = 526f, width = 0.94f, z = 2),
    )

    private fun solid(c: String, opacity: Float = 1f) = Fill(type = "solid", colors = listOf(c), opacity = opacity)
    private val none = Fill(type = "none")

    private fun at(x: Float, y: Float, z: Int = 2, width: Float? = null, scale: Float = 1f, rotation: Float = 0f) =
        ElementLayout(x = x, y = y, z = z, width = width, scale = scale, rotation = rotation)

    /** Stickers that belong to a look (ids below zero), as opposed to ones the member added. */
    fun isPresetSticker(s: Sticker) = s.id < 0

    /**
     * (label, design). Every look is flat and matte: solid colors, one accent, hard edges. No
     * gradients, fades, glows or particles. The first is the plain one; each of the others is
     * a single idea (a record sleeve, a gig poster, a ticket stub...) carried through the
     * shapes, the type and where the pieces sit.
     */
    val all: List<Pair<String, ProfileDesign>> = listOf(
        // The plain one: the app's own page, one calm blue, everything where you expect it.
        "Basic" to ProfileDesign(
            banner = BannerStyle(fill = solid("#4A7DF0"), fadeBottom = 0f),
            avatar = AvatarStyle(size = 132f, border = BorderSpec(style = "solid", width = 4f, fill = solid("#FFFFFF")), shadow = 0f),
            name = TextSpec(size = 26f, weight = 700),
            handle = TextSpec(size = 15f, weight = 500, useAccent = true),
            meta = TextSpec(size = 13f, weight = 500, opacity = 0.65f),
            stats = StatsStyle(fill = solid("#4A7DF0"), ink = "#FFFFFF", corner = 12f),
            buttons = ButtonsStyle(style = "rounded", fill = solid("#4A7DF0"), ink = "#FFFFFF"),
            tabs = TabsStyle(fill = solid("#4A7DF0"), ink = "#FFFFFF"),
            effects = Effects(entrance = "fade"),
            accent = "#4A7DF0",
            layout = classicLayout + mapOf(
                "avatar" to at(0.5f, 236f, z = 3),
                "name" to at(0.5f, 330f, width = 0.9f),
                "handle" to at(0.5f, 358f, width = 0.9f),
                "meta" to at(0.5f, 380f, width = 0.9f),
            ),
        ),
        // A record sleeve: charcoal, brass, a little grain.
        "Vinyl" to ProfileDesign(
            page = PageStyle(background = solid("#141414"), postCardColor = "#1C1C1C", postCardOpacity = 1f),
            banner = BannerStyle(fill = Fill(type = "radial", colors = listOf("#343434", "#0E0E0E")), shape = ShapeSpec(kind = "arch"), height = 260f, fadeBottom = 0f, border = BorderSpec(style = "solid", width = 1.5f, fill = solid("#D9B66A"))),
            avatar = AvatarStyle(size = 164f, border = BorderSpec(style = "double", width = 7f, fill = solid("#D9B66A")), shadow = 12f),
            name = TextSpec(size = 28f, font = "title", color = "#D9B66A", upper = true, letterSpacing = 2f),
            handle = TextSpec(size = 14f, weight = 500, color = "#BDBDBD", font = "mono"),
            meta = TextSpec(size = 11f, weight = 600, color = "#8C8C8C", upper = true, letterSpacing = 1.5f),
            bio = BioStyle(text = TextSpec(size = 15f, color = "#E6E6E6", font = "serif")),
            stats = StatsStyle(style = "minimal", fill = none, ink = "#D9B66A"),
            buttons = ButtonsStyle(style = "outline", fill = solid("#D9B66A"), ink = "#D9B66A"),
            tabs = TabsStyle(fill = solid("#D9B66A"), ink = "#141414"),
            effects = Effects(entrance = "fade", grain = 0.3f, vignette = 0.35f),
            accent = "#D9B66A", ink = "#E6E6E6",
        ),
        // Paper white, ink black, nothing else. The picture hangs off the banner's lower edge
        // on the left, the buttons sit level with it on the right, the text reads from the left.
        "Minimal" to ProfileDesign(
            canvasHeight = 530f,
            page = PageStyle(background = solid("#F6F5F2"), postCardColor = "#FFFFFF", postCardOpacity = 1f, postCardCorner = 14f),
            banner = BannerStyle(height = 250f, fill = solid("#E6E3DD"), fadeBottom = 0f),
            avatar = AvatarStyle(size = 96f, shape = ShapeSpec(kind = "squircle"), border = BorderSpec(style = "solid", width = 4f, fill = solid("#F6F5F2")), shadow = 0f),
            name = TextSpec(size = 26f, weight = 700, align = "start"),
            handle = TextSpec(size = 15f, weight = 500, color = "#6B6B6B", align = "start"),
            meta = TextSpec(size = 13f, weight = 500, opacity = 0.6f, align = "start"),
            bio = BioStyle(text = TextSpec(size = 15f, align = "start"), padding = 0f),
            stats = StatsStyle(style = "minimal", fill = none, ink = "#141414"),
            buttons = ButtonsStyle(style = "rounded", fill = solid("#141414"), ink = "#FFFFFF"),
            tabs = TabsStyle(fill = solid("#141414"), ink = "#FFFFFF"),
            effects = Effects(entrance = "fade"),
            accent = "#141414", ink = "#141414",
            layout = mapOf(
                "banner" to at(0.5f, 125f, z = 0, width = 1f),
                "avatar" to at(0.19f, 250f, z = 3),
                "buttons" to at(0.68f, 282f, scale = 0.78f),
                "name" to at(0.5f, 334f, width = 0.9f),
                "handle" to at(0.5f, 362f, width = 0.9f),
                "meta" to at(0.5f, 384f, width = 0.9f),
                "bio" to at(0.5f, 424f, width = 0.9f),
                "stats" to at(0.5f, 490f, width = 0.94f),
            ),
        ),
        // A risograph gig poster: red block, black type, tilted square photo.
        "Poster" to ProfileDesign(
            page = PageStyle(background = solid("#EFE8DA"), postCardColor = "#F8F3E9", postCardOpacity = 1f, postCardCorner = 4f),
            banner = BannerStyle(height = 250f, fill = solid("#E5412D"), fadeBottom = 0f),
            avatar = AvatarStyle(size = 132f, shape = ShapeSpec(kind = "square"), border = BorderSpec(style = "solid", width = 5f, fill = solid("#111111")), shadow = 0f),
            name = TextSpec(size = 38f, font = "title", color = "#111111", upper = true),
            handle = TextSpec(size = 14f, weight = 700, font = "mono", color = "#E5412D"),
            meta = TextSpec(size = 11f, weight = 700, color = "#111111", upper = true, letterSpacing = 1.5f, opacity = 0.7f),
            bio = BioStyle(text = TextSpec(size = 15f, color = "#111111")),
            stats = StatsStyle(fill = solid("#111111"), ink = "#EFE8DA", corner = 0f),
            buttons = ButtonsStyle(style = "square", fill = solid("#111111"), ink = "#EFE8DA"),
            tabs = TabsStyle(fill = solid("#E5412D"), ink = "#FFFFFF"),
            effects = Effects(entrance = "slide", grain = 0.25f),
            accent = "#E5412D", ink = "#111111",
            layout = classicLayout + mapOf("avatar" to ElementLayout(x = 0.5f, y = 220f, z = 3, rotation = -4f)),
        ),
        // A cassette's J-card: cream paper, an orange label with a hard outline, typewriter text.
        "Cassette" to ProfileDesign(
            canvasHeight = 606f,
            page = PageStyle(background = solid("#E9E2D0"), postCardColor = "#F3EEE0", postCardOpacity = 1f, postCardCorner = 6f),
            banner = BannerStyle(height = 250f, fill = solid("#D9622B"), fadeBottom = 0f, shape = ShapeSpec(kind = "rounded", corner = 0.06f), border = BorderSpec(style = "solid", width = 3f, fill = solid("#23211E"))),
            avatar = AvatarStyle(size = 120f, shape = ShapeSpec(kind = "rounded", corner = 0.16f), border = BorderSpec(style = "solid", width = 4f, fill = solid("#23211E")), shadow = 0f),
            name = TextSpec(size = 24f, weight = 700, font = "mono", color = "#23211E", upper = true, letterSpacing = 1f),
            handle = TextSpec(size = 13f, weight = 700, font = "mono", color = "#D9622B"),
            meta = TextSpec(size = 10.5f, weight = 600, font = "mono", color = "#23211E", upper = true, letterSpacing = 2f, opacity = 0.65f),
            bio = BioStyle(text = TextSpec(size = 14.5f, color = "#23211E"), card = solid("#F3EEE0"), cardCorner = 6f, cardBorder = BorderSpec(style = "dashed", width = 1.5f, fill = solid("#23211E"))),
            stats = StatsStyle(style = "chips", fill = solid("#F3EEE0"), ink = "#23211E", corner = 6f, border = BorderSpec(style = "solid", width = 1.5f, fill = solid("#23211E"))),
            buttons = ButtonsStyle(style = "square", fill = solid("#23211E"), ink = "#E9E2D0"),
            tabs = TabsStyle(fill = solid("#D9622B"), ink = "#FFF8EC"),
            effects = Effects(entrance = "rise", grain = 0.2f),
            accent = "#D9622B", ink = "#23211E",
            layout = mapOf(
                "banner" to at(0.5f, 140f, z = 0, width = 0.9f),
                "avatar" to at(0.5f, 265f, z = 3),
                "name" to at(0.5f, 354f, width = 0.9f),
                "handle" to at(0.5f, 380f, width = 0.9f),
                "meta" to at(0.5f, 400f, width = 0.9f),
                "bio" to at(0.5f, 446f, width = 0.86f),
                "buttons" to at(0.5f, 506f),
                "stats" to at(0.5f, 562f, width = 0.9f),
            ),
        ),
        // A ticket stub: navy night, a mustard stub with bites out of its sides, stamped type.
        "Ticket" to ProfileDesign(
            canvasHeight = 600f,
            page = PageStyle(background = solid("#1B2233"), postCardColor = "#232C40", postCardOpacity = 1f, postCardCorner = 10f),
            banner = BannerStyle(height = 250f, fill = solid("#E3B23C"), fadeBottom = 0f, shape = ShapeSpec(kind = "ticket")),
            avatar = AvatarStyle(size = 124f, border = BorderSpec(style = "solid", width = 6f, fill = solid("#1B2233")), shadow = 0f),
            name = TextSpec(size = 30f, font = "title", color = "#F2EAD7", upper = true, letterSpacing = 1f),
            handle = TextSpec(size = 13f, weight = 700, font = "mono", color = "#E3B23C"),
            meta = TextSpec(size = 10.5f, weight = 600, font = "mono", color = "#8E99B0", upper = true, letterSpacing = 2f),
            bio = BioStyle(text = TextSpec(size = 15f, color = "#E6DEC9")),
            stats = StatsStyle(fill = solid("#232C40"), ink = "#F2EAD7", corner = 10f, border = BorderSpec(style = "dashed", width = 1.5f, fill = solid("#E3B23C"))),
            buttons = ButtonsStyle(style = "square", fill = solid("#E3B23C"), ink = "#1B2233"),
            tabs = TabsStyle(fill = solid("#E3B23C"), ink = "#1B2233"),
            effects = Effects(entrance = "fade", grain = 0.15f),
            accent = "#E3B23C", ink = "#F2EAD7",
            layout = mapOf(
                "banner" to at(0.5f, 137f, z = 0, width = 0.92f),
                "avatar" to at(0.5f, 262f, z = 3),
                "name" to at(0.5f, 356f, width = 0.9f),
                "handle" to at(0.5f, 384f, width = 0.9f),
                "meta" to at(0.5f, 404f, width = 0.9f),
                "bio" to at(0.5f, 444f, width = 0.86f),
                "buttons" to at(0.5f, 500f),
                "stats" to at(0.5f, 556f, width = 0.92f),
            ),
        ),
        // The booklet inside the case: warm paper, a portrait in an arch, serif italics, oxblood.
        "Liner Notes" to ProfileDesign(
            canvasHeight = 544f,
            page = PageStyle(background = solid("#F7F3EA"), postCardColor = "#FFFDF8", postCardOpacity = 1f, postCardCorner = 6f),
            banner = BannerStyle(height = 250f, fill = solid("#D8D0BF"), fadeBottom = 0f),
            avatar = AvatarStyle(size = 136f, shape = ShapeSpec(kind = "arch"), border = BorderSpec(style = "solid", width = 4f, fill = solid("#F7F3EA")), shadow = 0f),
            name = TextSpec(size = 32f, weight = 700, font = "serif", italic = true, color = "#1E1C19", align = "start"),
            handle = TextSpec(size = 14f, weight = 600, color = "#7A2E2E", align = "start"),
            meta = TextSpec(size = 11f, weight = 600, color = "#6F6A60", upper = true, letterSpacing = 1.5f, align = "start"),
            bio = BioStyle(text = TextSpec(size = 16f, font = "serif", color = "#1E1C19", align = "start"), padding = 0f),
            stats = StatsStyle(style = "minimal", fill = none, ink = "#1E1C19"),
            buttons = ButtonsStyle(style = "outline", fill = solid("#7A2E2E"), ink = "#7A2E2E"),
            tabs = TabsStyle(fill = solid("#7A2E2E"), ink = "#F7F3EA"),
            effects = Effects(entrance = "fade", grain = 0.1f),
            accent = "#7A2E2E", ink = "#1E1C19",
            layout = mapOf(
                "banner" to at(0.5f, 125f, z = 0, width = 1f),
                "avatar" to at(0.24f, 250f, z = 3),
                "name" to at(0.72f, 284f, width = 0.5f),
                "handle" to at(0.72f, 318f, width = 0.5f),
                "meta" to at(0.5f, 352f, width = 0.9f),
                "bio" to at(0.5f, 394f, width = 0.9f),
                "buttons" to at(0.36f, 450f, scale = 0.85f),
                "stats" to at(0.5f, 506f, width = 0.94f),
            ),
        ),
        // A photocopied fanzine: black, paper grey and one highlighter yellow, nothing straight.
        "Zine" to ProfileDesign(
            canvasHeight = 606f,
            page = PageStyle(background = solid("#EDEBE6"), postCardColor = "#F7F5F0", postCardOpacity = 1f, postCardCorner = 0f),
            banner = BannerStyle(height = 250f, fill = solid("#111111"), fadeBottom = 0f),
            avatar = AvatarStyle(size = 128f, shape = ShapeSpec(kind = "square"), border = BorderSpec(style = "solid", width = 6f, fill = solid("#F2C230")), shadow = 0f),
            name = TextSpec(size = 34f, font = "title", color = "#111111", upper = true),
            handle = TextSpec(size = 14f, weight = 700, font = "mono", color = "#111111"),
            meta = TextSpec(size = 10.5f, weight = 700, font = "mono", color = "#111111", upper = true, letterSpacing = 2f, opacity = 0.7f),
            bio = BioStyle(text = TextSpec(size = 15f, color = "#F4F2EC"), card = solid("#111111"), cardCorner = 0f),
            stats = StatsStyle(fill = solid("#EDEBE6"), ink = "#111111", corner = 0f, border = BorderSpec(style = "solid", width = 2.5f, fill = solid("#111111"))),
            buttons = ButtonsStyle(style = "square", fill = solid("#F2C230"), ink = "#111111"),
            tabs = TabsStyle(fill = solid("#111111"), ink = "#F2C230"),
            effects = Effects(entrance = "pop", grain = 0.35f),
            accent = "#111111", ink = "#111111",
            layout = mapOf(
                "banner" to at(0.5f, 125f, z = 0, width = 1f),
                "avatar" to at(0.3f, 238f, z = 3, rotation = 5f),
                "name" to at(0.5f, 344f, width = 0.9f, rotation = -2f),
                "handle" to at(0.5f, 376f, width = 0.9f),
                "meta" to at(0.5f, 396f, width = 0.9f),
                "bio" to at(0.5f, 446f, width = 0.84f, rotation = 1.5f),
                "buttons" to at(0.5f, 508f),
                "stats" to at(0.5f, 564f, width = 0.9f),
            ),
            stickers = listOf(
                Sticker(id = -1, kind = "burst", fill = solid("#F2C230"), x = 0.76f, y = 252f, size = 76f, rotation = 12f, z = 4),
            ),
        ),
        // A jazz sleeve: a cobalt block down the left, a square photo, heavy type set flush left.
        "Blue Note" to ProfileDesign(
            canvasHeight = 516f,
            page = PageStyle(background = solid("#EFE9DD"), postCardColor = "#F8F4EB", postCardOpacity = 1f, postCardCorner = 2f),
            banner = BannerStyle(height = 300f, fill = solid("#1F4E8C"), fadeBottom = 0f),
            avatar = AvatarStyle(size = 150f, shape = ShapeSpec(kind = "square"), border = BorderSpec(style = "none"), shadow = 0f),
            name = TextSpec(size = 28f, weight = 900, color = "#14181F", upper = true, align = "start"),
            handle = TextSpec(size = 14f, weight = 700, color = "#1F4E8C", align = "start"),
            meta = TextSpec(size = 10.5f, weight = 700, color = "#14181F", upper = true, letterSpacing = 1.5f, opacity = 0.65f, align = "start"),
            bio = BioStyle(text = TextSpec(size = 15f, color = "#14181F", align = "start"), padding = 0f),
            stats = StatsStyle(fill = solid("#1F4E8C"), ink = "#EFE9DD", corner = 0f),
            buttons = ButtonsStyle(style = "square", fill = solid("#14181F"), ink = "#EFE9DD"),
            tabs = TabsStyle(fill = solid("#1F4E8C"), ink = "#EFE9DD"),
            effects = Effects(entrance = "slide", grain = 0.15f),
            accent = "#1F4E8C", ink = "#14181F",
            layout = mapOf(
                "banner" to at(0.22f, 150f, z = 0, width = 0.44f),
                "avatar" to at(0.72f, 95f, z = 3),
                "name" to at(0.72f, 216f, width = 0.5f),
                "handle" to at(0.72f, 252f, width = 0.5f),
                "meta" to at(0.72f, 276f, width = 0.5f),
                "bio" to at(0.5f, 350f, width = 0.9f),
                "buttons" to at(0.36f, 410f, scale = 0.85f),
                "stats" to at(0.5f, 470f, width = 0.94f),
            ),
        ),
        // A page from a scrapbook: cream, sage and clay, a flower-cut photo, a wavy banner.
        "Scrapbook" to ProfileDesign(
            canvasHeight = 598f,
            page = PageStyle(background = solid("#F4EDE4"), postCardColor = "#FBF7F1", postCardOpacity = 1f, postCardCorner = 20f),
            banner = BannerStyle(height = 250f, fill = solid("#B9C7A5"), fadeBottom = 0f, shape = ShapeSpec(kind = "wave")),
            avatar = AvatarStyle(size = 150f, shape = ShapeSpec(kind = "flower", points = 8), border = BorderSpec(style = "solid", width = 5f, fill = solid("#F4EDE4")), shadow = 0f),
            name = TextSpec(size = 28f, weight = 700, font = "serif", color = "#3A332C"),
            handle = TextSpec(size = 15f, weight = 500, color = "#C9795C"),
            meta = TextSpec(size = 12f, weight = 500, color = "#3A332C", opacity = 0.65f),
            bio = BioStyle(text = TextSpec(size = 15f, color = "#3A332C"), card = solid("#FBF7F1"), cardCorner = 18f),
            stats = StatsStyle(style = "chips", fill = solid("#DDE4D0"), ink = "#3A332C", corner = 16f),
            buttons = ButtonsStyle(style = "pill", fill = solid("#C9795C"), ink = "#FFF8F0"),
            tabs = TabsStyle(fill = solid("#B9C7A5"), ink = "#3A332C"),
            effects = Effects(entrance = "rise", grain = 0.1f),
            accent = "#C9795C", ink = "#3A332C",
            layout = mapOf(
                "banner" to at(0.5f, 125f, z = 0, width = 1f),
                "avatar" to at(0.5f, 232f, z = 3),
                "name" to at(0.5f, 336f, width = 0.9f),
                "handle" to at(0.5f, 364f, width = 0.9f),
                "meta" to at(0.5f, 386f, width = 0.9f),
                "bio" to at(0.5f, 434f, width = 0.86f),
                "buttons" to at(0.5f, 496f),
                "stats" to at(0.5f, 554f, width = 0.92f),
            ),
            stickers = listOf(
                Sticker(id = -1, kind = "heart", fill = solid("#C9795C"), x = 0.17f, y = 284f, size = 34f, rotation = -14f, z = 4),
                Sticker(id = -2, kind = "flower", fill = solid("#E5C36A"), x = 0.84f, y = 290f, size = 40f, rotation = 10f, z = 4),
            ),
        ),
        // A theatre front: maroon velvet, a red sign ringed with bulbs, cream lettering.
        "Marquee" to ProfileDesign(
            canvasHeight = 602f,
            page = PageStyle(background = solid("#2E1418"), postCardColor = "#3A1B20", postCardOpacity = 1f, postCardCorner = 10f),
            banner = BannerStyle(height = 250f, fill = solid("#B3362B"), fadeBottom = 0f, shape = ShapeSpec(kind = "rounded", corner = 0.08f), border = BorderSpec(style = "dotted", width = 5f, fill = solid("#E2B85A"))),
            avatar = AvatarStyle(size = 132f, border = BorderSpec(style = "solid", width = 5f, fill = solid("#F3E6C8")), shadow = 0f),
            name = TextSpec(size = 32f, font = "title", color = "#F3E6C8", upper = true, letterSpacing = 1.5f),
            handle = TextSpec(size = 13f, weight = 700, font = "mono", color = "#E2B85A"),
            meta = TextSpec(size = 10.5f, weight = 600, color = "#B89A8F", upper = true, letterSpacing = 2f),
            bio = BioStyle(text = TextSpec(size = 15f, color = "#EBDCC0")),
            stats = StatsStyle(fill = solid("#F3E6C8"), ink = "#2E1418", corner = 6f),
            buttons = ButtonsStyle(style = "rounded", fill = solid("#F3E6C8"), ink = "#2E1418"),
            tabs = TabsStyle(fill = solid("#E2B85A"), ink = "#2E1418"),
            effects = Effects(entrance = "fade", grain = 0.2f),
            accent = "#E2B85A", ink = "#F3E6C8",
            layout = mapOf(
                "banner" to at(0.5f, 139f, z = 0, width = 0.9f),
                "avatar" to at(0.5f, 264f, z = 3),
                "name" to at(0.5f, 360f, width = 0.9f),
                "handle" to at(0.5f, 390f, width = 0.9f),
                "meta" to at(0.5f, 410f, width = 0.9f),
                "bio" to at(0.5f, 448f, width = 0.86f),
                "buttons" to at(0.5f, 502f),
                "stats" to at(0.5f, 558f, width = 0.92f),
            ),
        ),
        // A tracker screen: near-black, dusty sage, every letter monospaced, dashed frames.
        "Tracker" to ProfileDesign(
            canvasHeight = 562f,
            page = PageStyle(background = solid("#101311"), postCardColor = "#171B18", postCardOpacity = 1f, postCardCorner = 4f),
            banner = BannerStyle(height = 250f, fill = solid("#171B18"), fadeBottom = 0f, dim = 0.3f, border = BorderSpec(style = "dashed", width = 1.5f, fill = solid("#A9C2A4"))),
            avatar = AvatarStyle(size = 116f, shape = ShapeSpec(kind = "square"), border = BorderSpec(style = "solid", width = 2f, fill = solid("#A9C2A4"), gap = 4f), shadow = 0f),
            name = TextSpec(size = 21f, weight = 700, font = "mono", color = "#E4EBE1", align = "start"),
            handle = TextSpec(size = 13f, weight = 500, font = "mono", color = "#A9C2A4", align = "start"),
            meta = TextSpec(size = 10f, weight = 600, font = "mono", color = "#6E7E6C", upper = true, letterSpacing = 1.5f, align = "start"),
            bio = BioStyle(text = TextSpec(size = 13.5f, font = "mono", color = "#C9D3C6", align = "start"), card = solid("#171B18"), cardCorner = 4f),
            stats = StatsStyle(style = "chips", fill = solid("#171B18"), ink = "#E4EBE1", corner = 4f, border = BorderSpec(style = "solid", width = 1f, fill = solid("#2B332C"))),
            buttons = ButtonsStyle(style = "outline", fill = solid("#A9C2A4"), ink = "#A9C2A4"),
            tabs = TabsStyle(fill = solid("#A9C2A4"), ink = "#101311"),
            effects = Effects(entrance = "fade", grain = 0.12f),
            accent = "#A9C2A4", ink = "#E4EBE1",
            layout = mapOf(
                "banner" to at(0.5f, 133f, z = 0, width = 0.94f),
                "avatar" to at(0.21f, 258f, z = 3),
                "name" to at(0.7f, 286f, width = 0.54f),
                "handle" to at(0.7f, 310f, width = 0.54f),
                "meta" to at(0.5f, 344f, width = 0.9f),
                "bio" to at(0.5f, 396f, width = 0.9f),
                "buttons" to at(0.5f, 458f),
                "stats" to at(0.5f, 516f, width = 0.92f),
            ),
        ),
    )
}
