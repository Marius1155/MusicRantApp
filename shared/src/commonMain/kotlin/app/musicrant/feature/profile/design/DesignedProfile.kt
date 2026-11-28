package app.musicrant.feature.profile.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.musicrant.data.profile.DesignElement
import app.musicrant.data.profile.ElementLayout
import app.musicrant.data.profile.Fill
import app.musicrant.data.profile.PageStyle
import app.musicrant.data.profile.ProfileDesign
import app.musicrant.data.profile.PublicProfile
import app.musicrant.data.profile.Sticker
import app.musicrant.data.profile.TextSpec
import app.musicrant.data.profile.reflowed
import app.musicrant.ui.components.PersonPlaceholder
import app.musicrant.ui.components.rememberImageViewer
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.ThemeFor
import app.musicrant.ui.theme.blackHanSans
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hooks for Profile Studio: which piece is selected, and what a drag / pinch / twist on a piece
 * does. Null on a real profile (the pieces work normally there).
 */
class DesignEditHooks(
    val selected: String?,
    val onSelect: (String?) -> Unit,
    /** id, x change (fraction of width), y change (dp), scale factor, rotation change (deg). */
    val onTransform: (String, Float, Float, Float, Float) -> Unit,
    val onTransformEnd: () -> Unit,
    /** Bumped to replay the entrance animation. */
    val replay: Int = 0,
    /** The selected piece is being dragged, pinched or twisted (shows alignment guides). */
    val transforming: Boolean = false,
)

/** Everything the header's buttons and counts do. */
class DesignActions(
    val followBusy: Boolean = false,
    val onToggleFollow: () -> Unit = {},
    val onMessage: () -> Unit = {},
    val onEditProfile: () -> Unit = {},
    val onCustomize: () -> Unit = {},
    val onOpenConnections: (Boolean) -> Unit = {},
)

/**
 * A DEAFENING member's designed header: a canvas [ProfileDesign.canvasHeight] tall where every
 * piece (banner, picture, name, @handle, details, bio, buttons, stats, stickers) sits where they
 * put it, sized, turned and layered as they chose, painted with their fills, shapes and borders,
 * animated in on open, with their particles and finishing effects on top.
 */
@Composable
fun DesignedProfileHeader(
    design: ProfileDesign,
    profile: PublicProfile,
    fallbackAccent: Color,
    actions: DesignActions,
    modifier: Modifier = Modifier,
    edit: DesignEditHooks? = null,
) {
    // The width is needed first: how far a long bio pushes the layout down depends on it.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val growth = bioGrowth(design, profile, editing = edit != null, widthPx = constraints.maxWidth)
        val fitted = remember(design, growth) { design.reflowed(growth) }
        // No ink chosen: the theme's, for whichever of light or dark reads on their page.
        ThemeFor(design.page.background.tone(MaterialTheme.colorScheme.background)) {
            DesignedCanvas(fitted, profile, fallbackAccent, actions, edit)
        }
    }
}

/** Lines of bio a layout leaves room for; a longer one pushes what is below it down. */
private const val BIO_LINES = 2

/** How much taller (dp, on screen) the bio is than [BIO_LINES] lines of it. */
@Composable
private fun bioGrowth(design: ProfileDesign, profile: PublicProfile, editing: Boolean, widthPx: Int): Float {
    val layout = design.layout[DesignElement.Bio.id] ?: return 0f
    if (!layout.visible && !editing) return 0f
    val spec = design.bio.text
    val style = designTextStyle(spec, Color.Black)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val text = if (spec.upper) profile.bio.uppercase() else profile.bio
    return remember(text, style, layout.width, layout.scale, design.bio.padding, widthPx, density) {
        if (text.isBlank()) return@remember 0f
        val box = layout.width?.let { (it * widthPx).roundToInt().coerceAtLeast(1) } ?: widthPx
        val pad = with(density) { design.bio.padding.dp.roundToPx() }
        val lines = measurer.measure(text, style, constraints = Constraints(maxWidth = (box - pad * 2).coerceAtLeast(1)))
        if (lines.lineCount <= BIO_LINES) 0f
        else (lines.size.height - lines.getLineBottom(BIO_LINES - 1)) / density.density * layout.scale
    }
}

@Composable
private fun DesignedCanvas(
    design: ProfileDesign,
    profile: PublicProfile,
    fallbackAccent: Color,
    actions: DesignActions,
    edit: DesignEditHooks?,
) {
    val ink = hex(design.ink, MaterialTheme.colorScheme.onSurface)
    val accent = hex(design.accent, fallbackAccent)
    val density = LocalDensity.current

    // Entrance: each piece gets its own 0→1, started one after another for "stagger".
    val order = remember(design.layout) {
        DesignElement.entries.sortedBy { design.layout[it.id]?.y ?: 0f }.map { it.id }
    }
    val progress = remember(profile.id) { DesignElement.entries.associate { it.id to Animatable(if (design.effects.entrance == "none") 1f else 0f) } }
    LaunchedEffect(profile.id, edit?.replay, design.effects.entrance) {
        if (design.effects.entrance == "none") { progress.values.forEach { it.snapTo(1f) }; return@LaunchedEffect }
        progress.values.forEach { it.snapTo(0f) }
        order.forEachIndexed { i, id ->
            launch {
                if (design.effects.entrance == "stagger") delay(70L * i)
                progress[id]?.animateTo(1f, tween(if (design.effects.entrance == "pop") 420 else 520, easing = FastOutSlowInEasing))
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().height(design.canvasHeight.dp)) {
        val widthPx = constraints.maxWidth
        // Tapping empty canvas in the studio deselects.
        if (edit != null) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapOnly { edit.onSelect(null) } })
        }
        if (design.effects.particles != "none") {
            ParticleField(design.effects.particles, hex(design.effects.particleColor, Color.White), design.effects.particleDensity, Modifier.fillMaxSize().zIndex(-1f))
        }

        DesignElement.entries.forEach { el ->
            val layout = design.layout[el.id] ?: return@forEach
            if (!layout.visible && edit == null) return@forEach
            val p = progress[el.id]?.value ?: 1f
            Piece(
                id = el.id,
                layout = layout,
                widthPx = widthPx,
                entrance = design.effects.entrance,
                progress = p,
                edit = edit,
                ghost = !layout.visible,
                hugAlign = when (el) {
                    DesignElement.Name -> design.name.align
                    DesignElement.Handle -> design.handle.align
                    DesignElement.Meta -> design.meta.align
                    else -> null
                },
            ) {
                when (el) {
                    DesignElement.Banner -> BannerPiece(design, profile, layout, widthPx)
                    DesignElement.Avatar -> AvatarPiece(design, profile, editing = edit != null)
                    DesignElement.Name -> DesignText(profile.displayName?.takeIf { it.isNotBlank() } ?: profile.username, design.name, ink, accent)
                    DesignElement.Handle -> DesignText("@${profile.username}", design.handle, ink, accent)
                    DesignElement.Meta -> {
                        val meta = listOfNotNull(
                            profile.pronouns.takeIf { it.isNotBlank() },
                            if (profile.followsYou && !profile.isSelf) "Follows you" else null,
                            if (profile.isFounder) "Founder" else null,
                            "DEAFENING",
                        ).joinToString("  •  ")
                        DesignText(meta, design.meta, ink, accent)
                    }
                    DesignElement.Bio -> BioPiece(design, profile, ink, accent, edit != null)
                    DesignElement.Buttons -> ButtonsPiece(design, profile, actions, enabled = edit == null)
                    DesignElement.Stats -> StatsPiece(design, profile, actions, enabled = edit == null)
                }
            }
        }

        design.stickers.forEach { s ->
            val id = STICKER_PREFIX + s.id
            Piece(
                id = id,
                layout = ElementLayout(x = s.x, y = s.y, scale = 1f, rotation = s.rotation, z = s.z, opacity = s.opacity),
                widthPx = widthPx,
                entrance = design.effects.entrance,
                progress = progress[DesignElement.Name.id]?.value ?: 1f,
                edit = edit,
            ) { StickerPiece(s) }
        }

        // Alignment guide: a centre line while the selected piece sits on it mid-gesture.
        if (edit != null && edit.transforming && edit.selected != null) {
            val sel = edit.selected
            val x = sel.stickerId()?.let { sid -> design.stickers.firstOrNull { it.id == sid }?.x } ?: design.layout[sel]?.x
            if (x == 0.5f) {
                Box(
                    Modifier.fillMaxSize().zIndex(60f).drawBehind {
                        drawLine(
                            Color(0xFF4DA3FF), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height),
                            strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                        )
                    },
                )
            }
        }

        // Finishing effects over everything (and never in the way of a tap).
        if (design.effects.vignette > 0f) {
            Box(
                Modifier.fillMaxSize().zIndex(50f).drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.75f * design.effects.vignette),
                            center = Offset(size.width / 2, size.height / 2),
                            radius = size.maxDimension * 0.75f,
                        ),
                    )
                },
            )
        }
        if (design.effects.grain > 0f) Grain(design.effects.grain, Modifier.fillMaxSize().zIndex(51f))
        if (design.effects.shimmer) Shimmer(Modifier.fillMaxSize().zIndex(52f))
    }
}

/**
 * One positioned piece: centred at (x × width, y), scaled, turned, faded, layered; animated in
 * by [entrance]. In the studio it's selectable and draggable/pinchable/twistable.
 */
@Composable
private fun Piece(
    id: String,
    layout: ElementLayout,
    widthPx: Int,
    entrance: String,
    progress: Float,
    edit: DesignEditHooks?,
    ghost: Boolean = false,
    /**
     * For one-line text pieces: their width is a limit, not a size, so the box (and its
     * selection outline and touch area) is only as wide as the text. The value is the text's
     * alignment ("start" | "center" | "end"), which says where inside the limit it sits.
     */
    hugAlign: String? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val yPx = with(density) { layout.y.dp.toPx() }
    val fixedWidth = layout.width?.let { (it * widthPx).roundToInt().coerceAtLeast(1) }
    val selected = edit?.selected == id
    val hooks by rememberUpdatedState(edit)
    val current by rememberUpdatedState(layout)
    Box(
        Modifier
            // Natural stacking even when selected: pieces above it stay tappable.
            .zIndex(layout.z.toFloat())
            .layout { measurable, constraints ->
                val c = if (fixedWidth != null) Constraints(minWidth = if (hugAlign != null) 0 else fixedWidth, maxWidth = fixedWidth)
                else Constraints(maxWidth = constraints.maxWidth)
                val p = measurable.measure(c)
                val centre = layout.x * constraints.maxWidth
                val left = if (hugAlign != null && fixedWidth != null) when (hugAlign) {
                    "start" -> centre - fixedWidth / 2f
                    "end" -> centre + fixedWidth / 2f - p.width
                    else -> centre - p.width / 2f
                } else centre - p.width / 2f
                layout(constraints.maxWidth, constraints.maxHeight) {
                    p.place(left.roundToInt(), (yPx - p.height / 2f).roundToInt())
                }
            }
            .graphicsLayer {
                val a = progress.coerceIn(0f, 1f)
                alpha = layout.opacity.coerceIn(0f, 1f) * (if (entrance == "none") 1f else a) * (if (ghost) 0.35f else 1f)
                var s = layout.scale
                when (entrance) {
                    "rise", "stagger" -> translationY = (1f - a) * 28.dp.toPx()
                    "pop" -> s *= 0.6f + 0.4f * a
                    "slide" -> translationX = (1f - a) * -48.dp.toPx()
                }
                scaleX = s
                scaleY = s
                rotationZ = layout.rotation
            }
            .then(
                if (selected) Modifier.drawWithContent {
                    drawContent()
                    val pad = 5.dp.toPx()
                    val tl = Offset(-pad, -pad)
                    val sz = Size(size.width + pad * 2, size.height + pad * 2)
                    val r = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx())
                    drawRoundRect(Color.Black.copy(alpha = 0.45f), topLeft = tl, size = sz, cornerRadius = r, style = Stroke(4.dp.toPx()))
                    drawRoundRect(Color.White, topLeft = tl, size = sz, cornerRadius = r,
                        style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
                    // Corner handles, so it reads as "this is movable".
                    listOf(tl, Offset(tl.x + sz.width, tl.y), Offset(tl.x, tl.y + sz.height), Offset(tl.x + sz.width, tl.y + sz.height)).forEach { c ->
                        drawCircle(Color.Black.copy(alpha = 0.45f), 5.dp.toPx(), c)
                        drawCircle(Color.White, 3.5.dp.toPx(), c)
                    }
                } else Modifier,
            ),
    ) {
        content()
        if (edit != null) {
            // Over the piece, so its own buttons don't fire. An unselected piece only takes a tap
            // (to select it); a drag starting on it scrolls the preview. Only the selected piece
            // moves, pinches and turns; tapping it again deselects.
            Box(
                Modifier.matchParentSize().pointerInput(id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (hooks?.selected != id) {
                            while (true) {
                                val e = awaitPointerEvent()
                                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) { hooks?.onSelect(id); c.consume(); break }
                                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                            }
                            return@awaitEachGesture
                        }
                        down.consume()
                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val turn = event.calculateRotation()
                            if (pan != Offset.Zero || zoom != 1f || turn != 0f) {
                                moved = true
                                // Local (scaled, turned) movement back to screen movement.
                                val l = current
                                val r = l.rotation * PI / 180
                                val gx = (pan.x * cos(r) - pan.y * sin(r)).toFloat() * l.scale
                                val gy = (pan.x * sin(r) + pan.y * cos(r)).toFloat() * l.scale
                                hooks?.onTransform(id, gx / widthPx, with(density) { gy.toDp().value }, zoom, turn)
                                event.changes.forEach { it.consume() }
                            }
                        }
                        // A plain tap on the selected piece lets go of it (so whatever is under it
                        // can be picked next); a drag, pinch or twist ends the transform.
                        if (moved) hooks?.onTransformEnd() else hooks?.onSelect(null)
                    }
                },
            )
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectTapOnly(onTap: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        var up = false
        while (true) {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == down.id } ?: break
            if (!c.pressed) { up = true; break }
            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
        }
        if (up) onTap()
    }
}

// MARK: pieces

@Composable
private fun BannerPiece(design: ProfileDesign, profile: PublicProfile, layout: ElementLayout, widthPx: Int) {
    val b = design.banner
    val shape = shapeOf(b.shape)
    val spin = rememberSpin(b.border.spin)
    val photo = profile.bannerPicture?.takeIf { b.usePhoto && it.isNotBlank() }
    Box(
        Modifier.fillMaxWidth().height(b.height.dp)
            .fadeEdges(b.fadeTop, b.fadeBottom, b.fadeLeft, b.fadeRight)
            .designBorder(b.border, shape) { spin.value },
    ) {
        FillLayer(b.fill, shape, Modifier.fillMaxSize())
        if (photo != null) {
            AsyncImage(
                model = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape).then(if (b.blur > 0f) Modifier.blur(b.blur.dp) else Modifier),
            )
        }
        if (b.dim > 0f) Box(Modifier.fillMaxSize().clip(shape).background(Color.Black.copy(alpha = b.dim.coerceIn(0f, 1f))))
    }
}

/** Fades the given edges to transparent (fractions of the size), like the classic banner's bottom. */
private fun Modifier.fadeEdges(top: Float, bottom: Float, left: Float, right: Float): Modifier {
    if (top <= 0f && bottom <= 0f && left <= 0f && right <= 0f) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        fun vertical() = Brush.verticalGradient(
            0f to (if (top > 0f) Color.Transparent else Color.Black),
            top.coerceIn(0f, 1f) to Color.Black,
            (1f - bottom.coerceIn(0f, 1f)) to Color.Black,
            1f to (if (bottom > 0f) Color.Transparent else Color.Black),
        )
        fun horizontal() = Brush.horizontalGradient(
            0f to (if (left > 0f) Color.Transparent else Color.Black),
            left.coerceIn(0f, 1f) to Color.Black,
            (1f - right.coerceIn(0f, 1f)) to Color.Black,
            1f to (if (right > 0f) Color.Transparent else Color.Black),
        )
        if (top > 0f || bottom > 0f) drawRect(vertical(), blendMode = BlendMode.DstIn)
        if (left > 0f || right > 0f) drawRect(horizontal(), blendMode = BlendMode.DstIn)
    }
}

@Composable
private fun AvatarPiece(design: ProfileDesign, profile: PublicProfile, editing: Boolean) {
    val a = design.avatar
    val shape = shapeOf(a.shape)
    val spin = rememberSpin(a.border.spin || a.motion == "spin", 5000)
    val wave by rememberWave(a.motion in setOf("float", "pulse", "wobble", "bounce"), if (a.motion == "bounce") 900 else 2600)
    val bw = if (a.border.style == "none") 0f else a.border.width
    val halo = if (a.halo.type == "none") 0f else a.haloWidth
    val inner = a.size
    val outer = inner + 2 * (bw + a.border.gap) + 2 * halo
    val open = rememberImageViewer()
    val picture = profile.profilePicture?.takeIf { it.isNotBlank() }
    Box(
        Modifier.size(outer.dp)
            .graphicsLayer {
                when (a.motion) {
                    "float" -> translationY = (wave - 0.5f) * 12.dp.toPx()
                    "pulse" -> { scaleX = 1f + 0.05f * wave; scaleY = 1f + 0.05f * wave }
                    "wobble" -> rotationZ = (wave - 0.5f) * 10f
                    "bounce" -> translationY = -wave * wave * 14.dp.toPx()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (halo > 0f) FillLayer(a.halo, shape, Modifier.fillMaxSize()) { spin.value }
        Box(
            Modifier.size((inner + 2 * (bw + a.border.gap)).dp)
                .softShadow(shape, hex(a.shadowColor, Color.Black), a.shadow)
                .designBorder(a.border, shape) { spin.value },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(inner.dp).clip(shape)
                    .then(if (!editing && picture != null) Modifier.clickable { open(picture) } else Modifier),
            ) {
                if (picture != null) {
                    AsyncImage(model = picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    PersonPlaceholder(Modifier.fillMaxSize())
                }
            }
        }
    }
}

/** A line of text styled by [spec]: font, size, weight, case, spacing, color or gradient, shadow. */
@Composable
fun DesignText(text: String, spec: TextSpec, ink: Color, accent: Color, modifier: Modifier = Modifier) {
    val color = when {
        spec.useAccent -> accent
        spec.color != null -> hex(spec.color, ink)
        else -> ink
    }
    Text(
        if (spec.upper) text.uppercase() else text,
        style = designTextStyle(spec, color),
        modifier = modifier.then(
            if (spec.gradient != null) Modifier.drawWithGradient(spec.gradient) else Modifier,
        ),
    )
}

/** [spec] as a text style, shared by what is drawn and what is measured ahead of drawing. */
@Composable
private fun designTextStyle(spec: TextSpec, color: Color): TextStyle {
    val family = when (spec.font) {
        "title" -> blackHanSans()
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "cursive" -> FontFamily.Cursive
        else -> FontFamily.Default
    }
    val align = when (spec.align) { "start" -> TextAlign.Start; "end" -> TextAlign.End; else -> TextAlign.Center }
    return TextStyle(
        fontFamily = family,
        fontSize = spec.size.sp,
        // Black Han Sans has one (already heavy) weight: asking for more fakes a smudge.
        fontWeight = if (spec.font == "title") FontWeight.Normal else FontWeight(spec.weight.coerceIn(100, 900)),
        fontStyle = if (spec.italic) FontStyle.Italic else FontStyle.Normal,
        letterSpacing = spec.letterSpacing.sp,
        color = color.copy(alpha = color.alpha * spec.opacity.coerceIn(0f, 1f)),
        textAlign = align,
        shadow = spec.shadowColor?.let { Shadow(hex(it, Color.Black), Offset(0f, 3f), spec.shadowBlur) },
    )
}

private fun Modifier.drawWithGradient(fill: Fill): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        fillBrush(fill, size)?.let { drawRect(it, blendMode = BlendMode.SrcIn) }
    }

@Composable
private fun BioPiece(design: ProfileDesign, profile: PublicProfile, ink: Color, accent: Color, editing: Boolean) {
    val b = design.bio
    val shape = RoundedCornerShape(b.cardCorner.dp)
    val bio = profile.bio.ifBlank { if (editing) "Your bio shows here." else "" }
    if (bio.isBlank()) return
    Box(Modifier.designBorder(b.cardBorder, shape)) {
        FillLayer(b.card, shape, Modifier.matchParentSize())
        DesignText(bio, b.text, ink, accent, Modifier.fillMaxWidth().padding(b.padding.dp))
    }
}

@Composable
private fun ButtonsPiece(design: ProfileDesign, profile: PublicProfile, actions: DesignActions, enabled: Boolean) {
    val s = design.buttons
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (profile.isSelf) {
            DesignButton("Edit profile", AppIcons.Edit, s, filled = true, enabled = enabled, onClick = actions.onEditProfile)
            DesignButton("Customize", AppIcons.Palette, s, filled = false, enabled = enabled, onClick = actions.onCustomize)
        } else {
            DesignButton(
                if (profile.isFollowing) "Following" else "Follow",
                if (profile.isFollowing) AppIcons.Check else AppIcons.PersonAdd,
                s, filled = !profile.isFollowing, enabled = enabled && !actions.followBusy, onClick = actions.onToggleFollow,
            )
            DesignButton("Message", AppIcons.Mail, s, filled = false, enabled = enabled, onClick = actions.onMessage)
        }
    }
}

@Composable
private fun DesignButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    style: app.musicrant.data.profile.ButtonsStyle,
    filled: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = when (style.style) {
        "square" -> RoundedCornerShape(4.dp)
        "rounded" -> RoundedCornerShape(12.dp)
        else -> RoundedCornerShape(50)
    }
    val outline = style.style == "outline" || !filled
    val ink = if (outline) hex(style.fill.colors.firstOrNull(), Color.White) else hex(style.ink, Color.White)
    Box(
        Modifier.clip(shape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .designBorder(
                if (outline) app.musicrant.data.profile.BorderSpec(style = "solid", width = 1.5f, fill = style.fill) else style.border,
                shape,
            ),
    ) {
        if (!outline) FillLayer(style.fill, shape, Modifier.matchParentSize())
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            AppIcon(icon, size = 17.dp, tint = ink)
            Text(label, color = ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StatsPiece(design: ProfileDesign, profile: PublicProfile, actions: DesignActions, enabled: Boolean) {
    val s = design.stats
    val ink = hex(s.ink, Color.White)
    val items = listOfNotNull(
        if (s.showPosts) Triple(profile.postsCount, "Posts", null) else null,
        if (s.showReviews) Triple(profile.reviewsCount, "Reviews", null) else null,
        if (s.showFollowers) Triple(profile.followersCount, "Followers", { actions.onOpenConnections(true) }) else null,
        if (s.showFollowing) Triple(profile.followingCount, "Following", { actions.onOpenConnections(false) }) else null,
    )
    if (items.isEmpty()) return
    val shape = RoundedCornerShape(s.corner.dp)
    @Composable
    fun Stat(count: Int, label: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
        Column(
            modifier.then(if (enabled && onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(app.musicrant.feature.detail.abbreviatedCount(count), color = ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(label, color = ink.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
        }
    }
    when (s.style) {
        "chips" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (c, l, click) ->
                Box(Modifier.weight(1f).designBorder(s.border, shape)) {
                    FillLayer(s.fill, shape, Modifier.matchParentSize())
                    Stat(c, l, click, Modifier.fillMaxWidth().padding(vertical = 10.dp))
                }
            }
        }
        "stacked" -> Box(Modifier.fillMaxWidth().designBorder(s.border, shape)) {
            FillLayer(s.fill, shape, Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                items.forEach { (c, l, click) ->
                    Row(
                        Modifier.fillMaxWidth().then(if (enabled && click != null) Modifier.clickable(onClick = click) else Modifier)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Text(l, color = ink.copy(alpha = 0.8f), modifier = Modifier.weight(1f))
                        Text(app.musicrant.feature.detail.abbreviatedCount(c), color = ink, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        else -> Box(Modifier.fillMaxWidth().designBorder(s.border, shape)) {
            // "bar", or "minimal" (no fill, just the numbers).
            if (s.style != "minimal") FillLayer(s.fill, shape, Modifier.matchParentSize())
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                items.forEachIndexed { i, (c, l, click) ->
                    if (i > 0 && s.style != "minimal") Box(Modifier.width(1.dp).height(28.dp).background(ink.copy(alpha = 0.3f)))
                    Stat(c, l, click, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StickerPiece(s: Sticker) {
    val spin = rememberSpin(s.motion == "spin", 6000)
    val wave = rememberWave(s.motion in setOf("float", "pulse", "twinkle"), if (s.motion == "twinkle") 1200 else 2400)
    // Read while drawing the layer, so a moving sticker never recomposes.
    val mod = Modifier.graphicsLayer {
        val w = wave.value
        when (s.motion) {
            "spin" -> rotationZ = spin.value
            "float" -> translationY = (w - 0.5f) * 10.dp.toPx()
            "pulse" -> { scaleX = 1f + 0.12f * w; scaleY = 1f + 0.12f * w }
            "twinkle" -> alpha = 0.35f + 0.65f * w
        }
    }
    when (s.kind) {
        "emoji" -> Text(s.text.ifBlank { "✨" }, fontSize = (s.size * 0.8f).sp, modifier = mod)
        "text" -> Text(
            s.text.ifBlank { "text" },
            fontSize = (s.size * 0.45f).sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            modifier = mod.drawWithGradient(s.fill),
        )
        else -> {
            val icon = when (s.kind) {
                "note" -> AppIcons.MusicNote
                "disc" -> AppIcons.Disc
                "star" -> AppIcons.Star
                "heart" -> AppIcons.Heart
                else -> null
            }
            Box(mod.size(s.size.dp)) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.fillMaxSize().drawWithGradient(s.fill))
                } else {
                    // A drawn glyph: sparkle, bolt, crown, moon, flame, burst, or any frame shape.
                    val kind = s.kind
                    Box(Modifier.fillMaxSize().drawBehind {
                        val path = pathFor(kind, size, 5)
                        fillBrush(if (s.fill.type in listOf("none", "image", "pattern")) s.fill.copy(type = "solid") else s.fill, size)?.let { drawPath(path, it) }
                    })
                }
            }
        }
    }
}

// MARK: page + effects

/** The page behind the whole profile: their fill, and its slow motion. */
@Composable
fun DesignedPageBackground(page: PageStyle, modifier: Modifier = Modifier) {
    if (page.background.type == "none") return
    val drift = rememberSpin(page.motion == "drift", 20000)
    val pulse = rememberWave(page.motion == "pulse", 5000)
    Box(modifier.graphicsLayer { if (page.motion == "pulse") alpha = 0.85f + 0.15f * pulse.value }) {
        FillLayer(page.background, androidx.compose.ui.graphics.RectangleShape, Modifier.fillMaxSize()) { drift.value }
        if (page.motion == "aurora") Aurora(page.background.colors, Modifier.fillMaxSize())
    }
}

/** Soft blobs of the background's colors drifting around. */
@Composable
private fun Aurora(colors: List<String>, modifier: Modifier) {
    val phase by rememberLoop(0f, (2 * PI).toFloat(), 16000)
    val cs = colors.map { hex(it, Color.Magenta) }.ifEmpty { listOf(Color.Magenta, Color.Cyan) }
    // The radial gradients are already soft; a blur on top, redone every frame, is costly on iOS.
    Canvas(modifier) {
        cs.forEachIndexed { i, c ->
            val a = phase + i * 2.1f
            val center = Offset(size.width * (0.5f + 0.35f * cos(a)), size.height * (0.35f + 0.25f * sin(a * 1.3f)))
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.55f), Color.Transparent), center, size.width * 0.6f), size.width * 0.6f, center)
        }
    }
}

/** Floating particles: sparkles, notes, hearts, stars, bubbles, confetti or snow. */
@Composable
private fun ParticleField(kind: String, color: Color, density: Float, modifier: Modifier) {
    val count = (6 + density.coerceIn(0f, 1f) * 40).toInt()
    val time by rememberLoop(0f, 1f, 14000)
    val note = rememberVectorPainter(AppIcons.MusicNote)
    val seeds = remember(count) { List(count) { i -> Triple(rand(i, 1), rand(i, 2), rand(i, 3)) } }
    Canvas(modifier) {
        seeds.forEachIndexed { i, (sx, sy, sz) ->
            val falling = kind == "snow" || kind == "confetti"
            val progress = (time + sy) % 1f
            val y = if (falling) progress * size.height else (1f - progress) * size.height
            val x = (sx * size.width + sin((progress * 6 + i) * 1.0).toFloat() * 14.dp.toPx())
            val s = (6 + sz * 12).dp.toPx()
            val fade = sin(progress * PI).toFloat()
            val c = if (kind == "confetti") RAINBOW[i % (RAINBOW.size - 1)] else color
            translate(x - s / 2, y - s / 2) {
                when (kind) {
                    "sparkles" -> drawPath(pathFor("sparkle", Size(s, s)), c.copy(alpha = fade))
                    "stars" -> drawPath(pathFor("star", Size(s, s)), c.copy(alpha = fade))
                    "hearts" -> drawPath(pathFor("heart", Size(s, s)), c.copy(alpha = fade))
                    "bubbles" -> drawCircle(c.copy(alpha = fade * 0.8f), s / 2, Offset(s / 2, s / 2), style = Stroke(1.5.dp.toPx()))
                    "snow" -> drawCircle(c.copy(alpha = fade), s / 4, Offset(s / 2, s / 2))
                    "confetti" -> rotate(progress * 720f + i * 40, Offset(s / 2, s / 2)) {
                        drawRect(c.copy(alpha = fade), Offset(0f, s * 0.35f), Size(s, s * 0.3f))
                    }
                    "notes" -> with(note) { draw(Size(s, s), alpha = fade, colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(c)) }
                }
            }
        }
    }
}

/** A stable pseudo-random 0..1 per (index, salt), so particles don't jump between frames. */
private fun rand(i: Int, salt: Int): Float {
    var x = (i * 374761393 + salt * 668265263) xor 0x5bd1e995
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0x7fffffff) / 2147483647f
}

@Composable
private fun Grain(amount: Float, modifier: Modifier) {
    val dots = remember { List(900) { i -> Triple(rand(i, 7), rand(i, 11), rand(i, 13)) } }
    // 900 dots that never change: drawn once into a texture instead of on every frame the
    // header scrolls or anything under it animates.
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        dots.forEach { (x, y, v) ->
            drawCircle(
                (if (v > 0.5f) Color.White else Color.Black).copy(alpha = amount * 0.22f),
                0.8.dp.toPx(),
                Offset(x * size.width, y * size.height),
            )
        }
    }
}

@Composable
private fun Shimmer(modifier: Modifier) {
    val p by rememberLoop(-0.5f, 1.8f, 4200)
    Canvas(modifier) {
        val x = p * size.width
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                start = Offset(x - size.width * 0.25f, 0f),
                end = Offset(x + size.width * 0.05f, size.height),
            ),
        )
    }
}

/** A small preview of a shape, for the shape pickers. */
@Composable
fun ShapeSwatch(kind: String, selected: Boolean, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(44.dp).drawBehind {
            val p = pathFor(kind, size, 5)
            if (kind == "circle") drawCircle(color) else if (kind == "square") drawRect(color)
            else if (kind == "rounded") drawRoundRect(color, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.minDimension * 0.2f))
            else drawPath(p, color)
            if (selected) drawCircle(Color.White, 4.dp.toPx(), Offset(size.width - 5.dp.toPx(), 5.dp.toPx()))
        },
    )
}
