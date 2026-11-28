package app.musicrant.feature.detail

import app.musicrant.ui.components.PersonPlaceholder
import app.musicrant.ui.components.ArtworkImage
import app.musicrant.ui.components.ObjectPlaceholder
import app.musicrant.ui.components.placeholderGray
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.CategoryRating
import app.musicrant.data.catalog.GenreRef
import app.musicrant.data.catalog.ContentType
import app.musicrant.feature.premium.PremiumPaywall
import app.musicrant.ui.components.ArtworkPreviewCard
import app.musicrant.ui.components.railCardWidth
import app.musicrant.ui.components.ViewerAction
import app.musicrant.ui.components.ViewerMedia
import app.musicrant.ui.components.FullscreenMediaViewer
import app.musicrant.ui.components.IconText
import app.musicrant.ui.components.ReportSheet
import app.musicrant.ui.components.contentIcon
import app.musicrant.ui.components.SectionTitle
import app.musicrant.ui.components.StarRow
import app.musicrant.ui.components.TierMark
import app.musicrant.ui.components.Tiers
import app.musicrant.ui.theme.ACCENT_FADE_MS
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.ResolvedColors
import app.musicrant.ui.theme.StarGold
import coil3.compose.AsyncImage

/**
 * The chrome every detail page in the old app shared: a colored band behind floating artwork, an
 * icon-prefixed title, an accent line, a bulleted meta line, the colored rating bar, a colored
 * stats card sitting on a gradient, and a gray tail of carousels. Each page picks its pieces.
 */

// MARK: palette

/** The four entity colors a page paints with, each cross-fading on its own. */
@Immutable
internal data class Palette(
    /** Fill for the band, the rating bar, the row pills and the stats card. */
    val box: Color,
    /** Readable text/icons on [box]. */
    val onBox: Color,
    /** Star glyphs on [box]. */
    val star: Color,
    /** The accent that reads on the page background (and becomes the app-wide accent). */
    val accent: Color,
) {
    /** The old `preferredSecondaryColor()`: a quieter [onBox] for chevrons and secondary actions. */
    val onBoxDim: Color get() = onBox.copy(alpha = 0.6f)
}

@Composable
internal fun animatedPalette(target: ResolvedColors): Palette {
    val spec = tween<Color>(ACCENT_FADE_MS)
    val box by animateColorAsState(target.primary, spec, label = "box")
    // Text and stars always readable on the box, whatever the stored colors say (a gray box
    // with gray text was unreadable).
    val onBox by animateColorAsState(readableOn(target.primary, target.onPrimary), spec, label = "onBox")
    val star by animateColorAsState(readableOn(target.primary, target.primaryStar, minContrast = 2f), spec, label = "star")
    val accent by animateColorAsState(target.secondary, spec, label = "accent")
    return Palette(box, onBox, star, accent)
}

/**
 * [fg] if it stands out enough on [bg] (WCAG contrast ratio of at least [minContrast]),
 * otherwise black or white, whichever stands out more.
 */
internal fun readableOn(bg: Color, fg: Color, minContrast: Float = 4.5f): Color {
    fun ratio(a: Color, b: Color): Float {
        val la = a.luminance() + 0.05f
        val lb = b.luminance() + 0.05f
        return if (la > lb) la / lb else lb / la
    }
    val solid = fg.compositeOver(bg)
    if (ratio(bg, solid) >= minContrast) return fg
    return if (ratio(bg, Color.Black) >= ratio(bg, Color.White)) Color.Black else Color.White
}

@Composable
internal fun neutralColors(): ResolvedColors = ResolvedColors(
    primary = MaterialTheme.colorScheme.surfaceVariant,
    onPrimary = MaterialTheme.colorScheme.onSurface,
    primaryStar = MaterialTheme.colorScheme.onSurface,
    secondary = MaterialTheme.colorScheme.primary,
    secondaryStar = MaterialTheme.colorScheme.primary,
)

// MARK: top bar

/** One entry of a detail page's "⋯" menu. [tier] gates it behind the paywall when set. */
internal data class DetailMenuAction(
    val icon: ImageVector,
    val label: String,
    val tier: String? = null,
    val onClick: () -> Unit,
)

@Composable
internal fun DetailTopBar(
    title: String,
    onBack: () -> Unit,
    userTier: String,
    actions: List<DetailMenuAction>,
    onReport: ((reason: String) -> Unit)? = null,
) {
    var reporting by remember { mutableStateOf(false) }
    val allActions = if (onReport == null) actions else {
        actions + DetailMenuAction(AppIcons.Flag, "Report an Issue") { reporting = true }
    }
    if (reporting) {
        ReportSheet(subject = title, onSubmit = { reason -> onReport?.invoke(reason) }, onDismiss = { reporting = false })
    }
    DetailTopBarContent(title, onBack, userTier, allActions)
}

@Composable
private fun DetailTopBarContent(title: String, onBack: () -> Unit, userTier: String, actions: List<DetailMenuAction>) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(AppIcons.Back, size = 24.dp, modifier = Modifier.clickable(onClick = onBack).padding(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        if (actions.isNotEmpty()) DetailMenu(actions, userTier)
    }
}

@Composable
private fun DetailMenu(actions: List<DetailMenuAction>, userTier: String) {
    var open by remember { mutableStateOf(false) }
    var paywallFor by remember { mutableStateOf<String?>(null) }
    Box {
        AppIcon(AppIcons.MoreHoriz, size = 24.dp, modifier = Modifier.clickable { open = true }.padding(8.dp))
        AppMenu(expanded = open, onDismiss = { open = false }) {
            actions.forEach { action ->
                AppMenuItem(
                    action.label,
                    icon = action.icon,
                    trailing = action.tier?.let { tier -> { TierMark(tier) } },
                    onClick = {
                        open = false
                        val tier = action.tier
                        if (tier == null || Tiers.meets(userTier, tier)) action.onClick() else paywallFor = tier
                    },
                )
            }
        }
    }
    paywallFor?.let { tier ->
        PremiumPaywall(currentTier = userTier, onDismiss = { paywallFor = null }, startTier = tier)
    }
}

// MARK: header band

/** Artwork sizes derived from the page width, keeping the old app's 393pt proportions. */
@Immutable
internal data class HeaderSizes(val square: Dp, val wideWidth: Dp, val wideHeight: Dp, val band: Dp)

/**
 * The colored band with the artwork floating over it. [height] picks how tall the header is from
 * the computed sizes (square artwork, 16:9 artwork, …).
 */
@Composable
internal fun DetailHeaderBand(
    palette: Palette,
    height: (HeaderSizes) -> Dp,
    content: @Composable BoxScope.(HeaderSizes) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = maxWidth
        val wide = (w * (336f / 393f)).coerceIn(200.dp, 520.dp)
        val sizes = HeaderSizes(
            square = (w * (256f / 393f)).coerceIn(160.dp, 320.dp),
            wideWidth = wide,
            wideHeight = wide / 16f * 9f,
            band = (w * (120f / 393f)).coerceIn(80.dp, 160.dp),
        )
        Box(Modifier.fillMaxWidth().height(height(sizes)), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(sizes.band).background(palette.box))
            content(sizes)
        }
    }
}

/** A single piece of floating artwork: shadowed, rounded (or circular), hairline-outlined. */
@Composable
internal fun FloatingArtwork(
    imageUrl: String?,
    width: Dp,
    height: Dp,
    palette: Palette,
    modifier: Modifier = Modifier,
    circle: Boolean = false,
    /** A person (a user's profile): no picture shows the person placeholder, not plain gray. */
    person: Boolean = false,
    /** What it is, shown on the gray when there's no picture (the album's disc, the event's calendar…). */
    placeholderIcon: ImageVector? = null,
    /** Extra button in the fullscreen viewer. */
    viewerAction: ViewerAction? = null,
    /** What a tap does instead of opening the art fullscreen (e.g. go to the album's page). */
    onOpen: (() -> Unit)? = null,
    /** The viewer's save-to-device button: people's own pictures only, never catalog art. */
    allowSave: Boolean = false,
) {
    val shape: Shape = if (circle) CircleShape else RoundedCornerShape(10.dp)
    var fullscreen by remember { mutableStateOf(false) }
    val onClick: (() -> Unit)? = onOpen ?: if (!imageUrl.isNullOrBlank()) ({ fullscreen = true }) else null
    if (fullscreen && imageUrl != null) {
        FullscreenMediaViewer(
            items = listOf(ViewerMedia(imageUrl, isVideo = false)),
            startIndex = 0,
            onDismiss = { fullscreen = false },
            action = viewerAction,
            allowSave = allowSave,
        )
    }
    Box(
        modifier = modifier
            .width(width).height(height)
            .shadow(10.dp, shape)
            .clip(shape)
            // Opaque: a see-through gray let the shadow's outline show through as a polygon.
            .background(placeholderGray())
            .border(0.5.dp, Color.White.copy(alpha = 0.2f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        ArtworkImage(imageUrl, placeholderIcon, Modifier.fillMaxSize(), person = person)
    }
}

// MARK: header text

@Composable
internal fun EntityTitle(icon: ImageVector, title: String) {
    IconText(
        icon = icon,
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, start = 16.dp, end = 16.dp),
    )
}

/** The accent-colored line under the title (artist names, the series an event belongs to, …). */
@Composable
internal fun AccentLine(
    text: String,
    palette: Palette,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    if (text.isBlank()) return
    val base = modifier.fillMaxWidth().padding(horizontal = 16.dp)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    if (icon != null) {
        IconText(
            icon = icon,
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = palette.accent,
            textAlign = TextAlign.Center,
            modifier = base,
        )
    } else {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = palette.accent,
            textAlign = TextAlign.Center,
            modifier = base,
        )
    }
}

/** Gray, semibold, bullet-separated facts (genre • year • tracks). */
@Composable
internal fun MetaLine(parts: List<String>) {
    val shown = parts.filter { it.isNotBlank() }
    if (shown.isEmpty()) return
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEachIndexed { index, part ->
            if (index > 0) {
                Text(
                    "•",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                part,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The rating summary every reviewable page shows: stars, the average, the review count and the
 * write-review action, separated by hairlines. [RatingBar] gives it its own colored bar; the cover
 * page drops the same row into the top of its plaque, so both read identically.
 */
@Composable
internal fun RatingRow(
    starAverage: Double,
    reviewsCount: Int,
    palette: Palette,
    onOpenReviews: () -> Unit,
    onWriteReview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mine = LocalMyReview.current
    val myCurrent = mine?.state?.review
    Column(modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.clickable(onClick = onOpenReviews).padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StarRow(starAverage, color = palette.star, size = 17.dp)
            Text(
                formatStars(starAverage),
                color = palette.onBox,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp).width(34.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        VerticalDivider(Modifier.height(30.dp), color = palette.onBox.copy(alpha = 0.4f))
        Spacer(Modifier.weight(1f))
        Text(
            "(${abbreviatedCount(reviewsCount)} review${if (reviewsCount == 1) "" else "s"})",
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            color = palette.onBox,
            modifier = Modifier.clickable(onClick = onOpenReviews).padding(vertical = 5.dp, horizontal = 4.dp),
        )
        Spacer(Modifier.weight(1f))
        VerticalDivider(Modifier.height(30.dp), color = palette.onBox.copy(alpha = 0.4f))
        Spacer(Modifier.weight(1f))
        AppIcon(
            // Reviewed: a check, or the re-review arrow for those who may write another.
            when {
                myCurrent == null -> AppIcons.Edit
                mine.state.canReview -> AppIcons.Replay
                else -> AppIcons.Check
            },
            tint = if (myCurrent != null) palette.star else palette.onBox,
            size = 22.dp,
            modifier = Modifier.clickable(onClick = onWriteReview).padding(4.dp),
        )
        Spacer(Modifier.weight(1f))
    }
    if (myCurrent != null) MyReviewStrip(myCurrent, mine.state.versionsCount, palette, onOpen = { mine.onOpen(myCurrent.id) })
    }
}

/** [RatingRow] on its own colored bar, as the album / video / event pages show it. */
@Composable
internal fun RatingBar(
    starAverage: Double,
    reviewsCount: Int,
    palette: Palette,
    onOpenReviews: () -> Unit,
    onWriteReview: () -> Unit,
) {
    RatingRow(
        starAverage = starAverage,
        reviewsCount = reviewsCount,
        palette = palette,
        onOpenReviews = onOpenReviews,
        onWriteReview = onWriteReview,
        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.box)
            .padding(horizontal = 5.dp, vertical = 10.dp),
    )
}

// MARK: colored card + gray tail

/**
 * The colored stats card: it rides 10dp up into the section above and sits on the gradient that
 * fades the page background into the gray tail below.
 */
@Composable
internal fun ColoredCard(palette: Palette, content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalIsDark.current
    Box(
        // The card rides 10dp up into the section above; the 14dp of gradient above it means the
        // ride never lands on someone else's text, whatever page this card is on.
        Modifier.fillMaxWidth().padding(top = 14.dp).background(
            Brush.verticalGradient(
                listOf(MaterialTheme.colorScheme.background, grayTailColor(dark)),
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 5.dp).offset(y = (-10).dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.box)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = content,
        )
    }
}

internal fun grayTailColor(dark: Boolean): Color = Color.Gray.copy(alpha = if (dark) 0.2f else 0.1f)

/** Section title inside a colored card. */
@Composable
internal fun CardHeading(text: String, palette: Palette, trailing: @Composable (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = palette.onBox,
        )
        trailing?.invoke()
    }
}

/**
 * The flat gray field the carousels sit on at the bottom of every page. The gray is painted far
 * past its own bottom edge, so iOS's bounce past the end of the page (or a page shorter than the
 * screen) shows more gray instead of the white background.
 */
@Composable
internal fun GrayTail(content: @Composable ColumnScope.() -> Unit) {
    val gray = grayTailColor(LocalIsDark.current)
    Column(
        Modifier.fillMaxWidth()
            .drawBehind { drawRect(gray, size = Size(size.width, size.height + 4000.dp.toPx())) }
            .padding(bottom = 24.dp),
        content = content,
    )
}

/** The shared section heading, re-exported here so the detail pages read naturally. */
@Composable
internal fun SectionHeader(title: String, onSeeAll: (() -> Unit)?, modifier: Modifier = Modifier) {
    SectionTitle(title, onSeeAll, modifier)
}

@Composable
internal fun CarouselSection(
    title: String,
    onSeeAll: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    SectionHeader(title, onSeeAll)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
    Spacer(Modifier.height(2.dp))
}

/** One horizontal rail of catalog cards, styled by what the cards are. */
@Composable
internal fun RailSection(
    rail: DetailRail,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: ((CatalogListSource) -> Unit)? = null,
) {
    if (rail.cards.isEmpty()) return
    val seeAll = rail.seeAll?.let { source -> onSeeAll?.let { open -> { open(source) } } }
    CarouselSection(rail.title, seeAll) {
        items(rail.cards) { card ->
            ArtworkPreviewCard(
                card = card,
                icon = iconFor(card.contentType),
                subtitle = card.subtitle,
                width = railCardWidth(card.contentType, 153.dp),
                aspect = if (ContentType.isWide(card.contentType)) 16f / 9f else 1f,
                circle = card.contentType == ContentType.ARTISTS,
                onClick = { onOpenCard(card) },
            )
        }
    }
}

internal fun iconFor(contentType: String): ImageVector = contentIcon(contentType)

/** "Ratings" heading + the interactive histogram, as they appear inside the colored card. */
@Composable
internal fun RatingsBlock(buckets: List<Int>, palette: Palette) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardHeading("Ratings", palette)
        RatingsChart(buckets, barColor = palette.star, textColor = palette.onBox)
    }
}

/** The DEAFENING category averages, colored to sit on the card. */
@Composable
internal fun CategoriesBlock(
    categories: List<CategoryRating>,
    palette: Palette,
    userTier: String,
    contentType: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardHeading("Categories", palette) { TierMark(Tiers.PRO) }
        CategoryRatingsChart(
            categories = categories,
            userTier = userTier,
            textColor = palette.onBox,
            barColor = palette.star,
            contentType = contentType,
            onOpenTopic = LocalOpenTopicReviews.current,
        )
    }
}

/**
 * Genre rows inside a colored card: capitalized, tappable through to the genre's page, and folded
 * down to three with a "See All" when there are more.
 */
@Composable
internal fun GenreRowsBlock(
    genres: List<GenreRef>,
    palette: Palette,
    onOpenGenre: (Long, String) -> Unit,
) {
    if (genres.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val shown = if (expanded) genres else genres.take(3)
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.animateContentSize(),
    ) {
        CardHeading("Genres", palette)
        shown.forEachIndexed { index, genre ->
            val label = genreLabel(genre.title)
            Row(
                Modifier.fillMaxWidth().clickable { onOpenGenre(genre.id, label) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBox,
                    modifier = Modifier.weight(1f),
                )
                AppIcon(AppIcons.ChevronRight, tint = palette.onBoxDim, size = 14.dp)
            }
            if (index != shown.lastIndex) CardDivider(palette)
        }
        if (genres.size > 3) {
            Row(
                modifier = Modifier.clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    if (expanded) "Hide" else "See All",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.onBoxDim,
                )
                AppIcon(
                    if (expanded) AppIcons.ArrowUp else AppIcons.ArrowDown,
                    tint = palette.onBoxDim,
                    size = 14.dp,
                )
            }
        }
    }
}

// MARK: rows

/**
 * A track row: number, title (+ its own artists when they differ), and the colored pill with the
 * preview toggle and the track's rating. Tracks with no clip keep the button, grayed out.
 */
@Composable
internal fun TrackRow(
    title: String,
    artistsLine: String?,
    stars: Double,
    palette: Palette,
    position: Int? = null,
    isOut: Boolean = true,
    preview: String? = null,
    playingUrl: String? = null,
    onTogglePreview: (String) -> Unit = {},
    onOpenSong: () -> Unit = {},
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    Row(
        // The whole row is the track: tapping anywhere but the play button opens its page.
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSong).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (position != null) {
            Text(
                "$position",
                color = if (isOut) MaterialTheme.colorScheme.onSurfaceVariant else muted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(25.dp).padding(end = 5.dp),
            )
        }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                title,
                color = if (isOut) MaterialTheme.colorScheme.onSurface else muted,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!artistsLine.isNullOrBlank()) {
                Text(
                    artistsLine,
                    color = if (isOut) MaterialTheme.colorScheme.onSurfaceVariant else muted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(palette.box).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The pill keeps its shape even when a track has no clip to play: the button just
            // reads as disabled rather than vanishing and shifting the row's layout.
            val clip = preview?.takeIf { it.isNotBlank() }
            AppIcon(
                if (clip != null && clip == playingUrl) AppIcons.Pause else AppIcons.Play,
                tint = if (clip != null) palette.onBox else palette.onBox.copy(alpha = 0.35f),
                size = 22.dp,
                modifier = Modifier
                    .clickable(enabled = clip != null) { onTogglePreview(clip ?: return@clickable) }
                    .padding(vertical = 8.dp),
            )
            VerticalDivider(Modifier.height(20.dp).padding(horizontal = 8.dp), color = palette.onBox.copy(alpha = 0.4f))
            Row(
                modifier = Modifier.clickable(onClick = onOpenSong).padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    formatStars(stars),
                    color = palette.onBox,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                AppIcon(AppIcons.Star, tint = palette.star, size = 15.dp)
            }
        }
    }
}

/** The old SongListPreview: small artwork, note-prefixed title, artists, chevron — with an
 * optional chart position in front for ranked lists like "Top Tracks". */
@Composable
fun SongListRow(card: CardData, rank: Int? = null, showRating: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (rank != null) {
            Text(
                "$rank",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(20.dp),
            )
        }
        // Opaque: a see-through gray let the shadow's outline show through as a second box.
        ArtworkImage(
            card.imageUrl, contentIcon(card.contentType),
            Modifier.size(55.dp).shadow(2.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            IconText(
                icon = contentIcon(card.contentType),
                text = card.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                card.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showRating && (card.starAverage ?: 0.0) > 0.0) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                AppIcon(AppIcons.Star, tint = StarGold, size = 13.dp)
                Text(
                    formatStars(card.starAverage ?: 0.0),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        AppIcon(AppIcons.ChevronRight, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 16.dp)
    }
}

/**
 * "Top Tracks" / "Tracks Performed". Four rows at a time, paging sideways — a long list of tracks
 * shouldn't push everything else off the page, and swiping through pages of four reads far better
 * than scrolling twelve identical rows. Dots below show where you are; the header arrow opens the
 * full paginated list.
 */
@Composable
internal fun TrackListSection(
    rail: DetailRail,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: ((CatalogListSource) -> Unit)? = null,
) {
    if (rail.cards.isEmpty()) return
    val seeAll = rail.seeAll?.let { source -> onSeeAll?.let { open -> { open(source) } } }
    val pages = remember(rail.cards) { rail.cards.chunked(4) }
    val pager = rememberPagerState(pageCount = { pages.size })

    SectionHeader(rail.title, seeAll)
    HorizontalPager(
        state = pager,
        contentPadding = PaddingValues(horizontal = 16.dp),
        pageSpacing = 12.dp,
        // A short last page (e.g. 3 of 4 rows) sits at the top, not centred in the full height.
        verticalAlignment = Alignment.Top,
    ) { page ->
        Column(Modifier.fillMaxWidth()) {
            pages[page].forEachIndexed { index, card ->
                SongListRow(card, rank = page * 4 + index + 1, showRating = true) { onOpenCard(card) }
                if (index != pages[page].lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                        modifier = Modifier.padding(start = 85.dp),
                    )
                }
            }
        }
    }
    if (pages.size > 1) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(pages.size) { index ->
                val active = index == pager.currentPage
                Box(
                    Modifier.padding(horizontal = 3.dp).size(if (active) 7.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                        ),
                )
            }
        }
    }
}

/** One cell of the artist/series stat grid: icon, rating, label. */
@Composable
internal fun RatingStat(icon: ImageVector, label: String, rating: Double, palette: Palette, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AppIcon(icon, tint = palette.onBox, size = 20.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(formatStars(rating), style = MaterialTheme.typography.bodyMedium, color = palette.onBox)
            AppIcon(AppIcons.Star, tint = palette.star, size = 13.dp)
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = palette.onBox,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

/** "Overall Rating: 4.2 ★★★★" — the artist / series headline stat. */
@Composable
internal fun OverallRatingRow(starAverage: Double, palette: Palette) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Overall Rating: ",
            style = MaterialTheme.typography.titleMedium,
            color = palette.onBox,
        )
        Text(
            formatStars(starAverage),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = palette.onBox,
            modifier = Modifier.padding(end = 4.dp),
        )
        StarRow(starAverage, color = palette.star, size = 17.dp)
    }
}

@Composable
internal fun CardDivider(palette: Palette) {
    HorizontalDivider(color = palette.onBox.copy(alpha = 0.2f))
}
