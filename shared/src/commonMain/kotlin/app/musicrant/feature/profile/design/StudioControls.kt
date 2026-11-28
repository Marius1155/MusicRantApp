package app.musicrant.feature.profile.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.musicrant.data.profile.BorderSpec
import app.musicrant.data.profile.Fill
import app.musicrant.data.profile.ShapeSpec
import app.musicrant.data.profile.TextSpec
import app.musicrant.ui.components.ColorPicker
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.toHex
import kotlin.math.roundToInt

/**
 * A lens onto one part of the draft design. [set] is a discrete change (its own undo step);
 * [edit] is part of a continuous one (a slider mid-drag) that [commit] closes. [map] narrows it
 * to a field, so a border editor inside a picture editor inside the design all write through to
 * the one draft without any of them holding a stale copy.
 */
class Editor<T>(
    val value: T,
    val update: ((T) -> T) -> Unit,
    val edit: ((T) -> T) -> Unit,
    val commit: () -> Unit,
) {
    fun set(v: T) = update { v }
    fun <U> map(get: (T) -> U, put: (T, U) -> T): Editor<U> = Editor(
        value = get(value),
        update = { f -> update { p -> put(p, f(get(p))) } },
        edit = { f -> edit { p -> put(p, f(get(p))) } },
        commit = commit,
    )
}

/** Colors already used in the design, offered as swatches in every color sheet. */
val LocalDesignPalette = compositionLocalOf<List<Color>> { emptyList() }

/** The suggested colors in the color sheet. */
private val PALETTE = listOf(
    Color(0xFFFFFFFF), Color(0xFF000000), Color(0xFF141414), Color(0xFFF6F5F2), Color(0xFFFF3B30), Color(0xFFFF9500),
    Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF00C7BE), Color(0xFF007AFF), Color(0xFF5856D6), Color(0xFFAF52DE),
    Color(0xFFFF2D55), Color(0xFFD9B66A), Color(0xFF7F5AF0), Color(0xFF2CB67D), Color(0xFFD4FF3A), Color(0xFFEF7B6B),
)

fun pct(v: Float) = "${(v * 100).roundToInt()}%"
fun dpLabel(v: Float) = "${v.roundToInt()}"
fun degLabel(v: Float) = "${v.roundToInt()}°"

// MARK: layout

/**
 * A titled group of controls on its own card. Collapsible ones start [open] or folded, with the
 * fold remembered while the panel is on screen; [summary] shows the current value when folded.
 */
@Composable
fun StudioSection(
    title: String,
    collapsible: Boolean = false,
    open: Boolean = true,
    summary: String? = null,
    content: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(open || !collapsible) }
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp)
                .then(if (collapsible) Modifier.clickable { expanded = !expanded } else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (collapsible) {
                if (!expanded && summary != null) {
                    Text(
                        summary, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp).padding(end = 6.dp),
                    )
                }
                AppIcon(AppIcons.ExpandMore, size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.rotate(chevron))
            }
        }
        AnimatedVisibility(expanded, enter = expandVertically(), exit = shrinkVertically()) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { content() }
        }
    }
}

/** A small caption above a control group inside a section. */
@Composable
fun FieldLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
    )
}

/** A full-width tappable row with an icon, for one-off actions. */
@Composable
fun ActionRow(label: String, icon: ImageVector, tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(icon, size = 18.dp, tint = tint)
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = tint)
    }
}

// MARK: value controls

/**
 * Label, live value and a slider. Dragging is one undo step (closed on release); tapping the
 * value puts it back to [default] when one is given.
 */
@Composable
fun StudioSlider(
    label: String,
    editor: Editor<Float>,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String = ::dpLabel,
    default: Float? = null,
    steps: Int = 0,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                format(editor.value),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (default != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .then(if (default != null) Modifier.clickable { editor.set(default) } else Modifier)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Slider(
            value = editor.value.coerceIn(range.start, range.endInclusive),
            onValueChange = { v -> editor.edit { v } },
            onValueChangeFinished = editor.commit,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            ),
            modifier = Modifier.fillMaxWidth().height(36.dp),
        )
    }
}

/**
 * Pick one of [options] (value to label). Up to four become a segmented switch; more scroll
 * sideways as pills, so every option keeps a comfortable tap target.
 */
@Composable
fun OptionRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit, label: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) FieldLabel(label)
        if (options.size <= 4) {
            SegmentedPills(
                options = options.map { it.second },
                selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0),
                onSelect = { onSelect(options[it].first) },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (value, text) ->
                    val on = value == selected
                    Text(
                        text,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                            .clickable { onSelect(value) }
                            .defaultMinSize(minHeight = 36.dp)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** A color swatch row; tapping opens the color sheet. `Auto` (null) means "the theme decides". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorField(label: String, hexValue: String?, onChange: (String?) -> Unit, allowAuto: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    val color = hex(hexValue, Color.Unspecified)
    val auto = color == Color.Unspecified
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).clickable { open = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            if (auto) "Auto" else color.toHex().uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 10.dp),
        )
        Swatch(if (auto) null else color, size = 30)
    }
    if (open) {
        ColorSheet(label, if (auto) null else color, allowAuto, onDismiss = { open = false }) { c -> onChange(c?.toHex()) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorSheet(title: String, color: Color?, allowAuto: Boolean, onDismiss: () -> Unit, onChange: (Color?) -> Unit) {
    val designColors = LocalDesignPalette.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (allowAuto) {
                    val on = color == null
                    Text(
                        "Auto",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .clickable { onChange(null) }.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
            if (designColors.isNotEmpty()) {
                FieldLabel("In this design")
                SwatchRow(designColors, color) { onChange(it) }
            }
            FieldLabel("Suggested")
            SwatchRow(PALETTE, color) { onChange(it) }
            FieldLabel("Custom")
            ColorPicker(color = color ?: Color(0xFF7F5AF0), onColorChange = { onChange(it) })
            Text(
                "Done",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onDismiss).padding(horizontal = 22.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun SwatchRow(colors: List<Color>, current: Color?, onPick: (Color) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.forEach { c ->
            val on = current != null && c.toHex() == current.toHex()
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable { onPick(c) }
                    .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .padding(if (on) 4.dp else 2.dp).clip(CircleShape).background(c),
            )
        }
    }
}

@Composable
fun Swatch(color: Color?, size: Int = 30) {
    Box(
        Modifier.size(size.dp).clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape)
            .drawBehind {
                if (color == null) {
                    // "automatic": a diagonal slash.
                    drawLine(Color.Gray, Offset(0f, this.size.height), Offset(this.size.width, 0f), 2f)
                } else drawCircle(color)
            },
    )
}

// MARK: compound editors

val FILL_TYPES = listOf("none" to "None", "solid" to "Color", "linear" to "Gradient", "radial" to "Radial", "sweep" to "Sweep", "image" to "Photo", "pattern" to "Pattern")
val COLOR_FILL_TYPES = listOf("solid" to "Color", "linear" to "Gradient", "radial" to "Radial", "sweep" to "Sweep")

/** A short description of a fill, for folded section headers. */
fun Fill.summary(): String = when (type) {
    "none" -> "None"
    "solid" -> colors.firstOrNull()?.uppercase() ?: "Color"
    "linear" -> "Gradient"
    "radial" -> "Radial"
    "sweep" -> "Sweep"
    "image" -> if (imageUrl == null) "Photo (none yet)" else "Photo"
    "pattern" -> if (imageUrl == null) "Pattern (none yet)" else "Pattern"
    else -> type
}

/**
 * Everything about a [Fill]: its type, its colors (1–5 for gradients), angle, the uploaded photo
 * or pattern with its blur/tile/dim, and opacity. [onPickImage] opens the photo picker and
 * hands back the uploaded image's URL.
 */
@Composable
fun FillEditor(
    editor: Editor<Fill>,
    onPickImage: ((String) -> Unit) -> Unit,
    allowImage: Boolean = true,
    types: List<Pair<String, String>> = FILL_TYPES,
) {
    val fill = editor.value
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionRow(types.filter { allowImage || it.first !in setOf("image", "pattern") }, fill.type, { t -> editor.update { it.copy(type = t) } })
        when (fill.type) {
            "solid" -> ColorField("Color", fill.colors.firstOrNull(), { c -> c?.let { col -> editor.update { it.copy(colors = listOf(col) + it.colors.drop(1)) } } })
            "linear", "radial", "sweep" -> {
                fill.colors.forEachIndexed { i, c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            ColorField("Color ${i + 1}", c, { new -> new?.let { col -> editor.update { f -> f.copy(colors = f.colors.toMutableList().also { l -> if (i < l.size) l[i] = col }) } } })
                        }
                        if (fill.colors.size > 2) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).clickable { editor.update { f -> f.copy(colors = f.colors.toMutableList().also { if (i < it.size) it.removeAt(i) }) } },
                                contentAlignment = Alignment.Center,
                            ) { AppIcon(AppIcons.Close, size = 18.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
                if (fill.colors.size < 5) {
                    ActionRow("Add a color", AppIcons.Add) { editor.update { f -> f.copy(colors = f.colors + (f.colors.lastOrNull() ?: "#FFFFFF")) } }
                }
                if (fill.type == "linear") StudioSlider("Angle", editor.map({ it.angle }, { f, v -> f.copy(angle = v) }), 0f..360f, ::degLabel, default = 90f)
            }
            "image", "pattern" -> {
                ActionRow(
                    if (fill.imageUrl == null) "Choose a photo" else "Change the photo",
                    AppIcons.Image,
                    tint = MaterialTheme.colorScheme.primary,
                ) { onPickImage { url -> editor.update { it.copy(imageUrl = url) } } }
                if (fill.imageUrl != null) {
                    if (fill.type == "pattern") StudioSlider("Tile size", editor.map({ it.tile }, { f, v -> f.copy(tile = v) }), 16f..240f, default = 64f)
                    else StudioSlider("Blur", editor.map({ it.blur }, { f, v -> f.copy(blur = v) }), 0f..40f, default = 0f)
                    StudioSlider("Darken", editor.map({ it.dim }, { f, v -> f.copy(dim = v) }), 0f..0.9f, ::pct, default = 0f)
                    if (fill.dim > 0f) ColorField("Darken with", fill.tint, { c -> c?.let { col -> editor.update { it.copy(tint = col) } } })
                }
            }
        }
        if (fill.type != "none") StudioSlider("Opacity", editor.map({ it.opacity }, { f, v -> f.copy(opacity = v) }), 0f..1f, ::pct, default = 1f)
    }
}

val BORDER_STYLES = listOf(
    "none" to "None", "solid" to "Solid", "gradient" to "Gradient", "rainbow" to "Rainbow", "glow" to "Glow",
    "dashed" to "Dashed", "dotted" to "Dotted", "double" to "Double",
)

fun BorderSpec.summary(): String = if (style == "none") "None" else "${style.replaceFirstChar { it.uppercase() }} · ${width.roundToInt()}"

@Composable
fun BorderEditor(editor: Editor<BorderSpec>, onPickImage: ((String) -> Unit) -> Unit, gapLabel: String = "Gap to the picture") {
    val border = editor.value
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionRow(BORDER_STYLES, border.style, { style ->
            editor.update { b ->
                // A gradient border starts as a gradient.
                val fill = if (style == "gradient" && b.fill.type == "solid") b.fill.copy(type = "linear", colors = listOf(b.fill.colors.first(), "#8A8A8A")) else b.fill
                b.copy(style = style, fill = fill)
            }
        })
        if (border.style != "none") {
            StudioSlider("Thickness", editor.map({ it.width }, { b, v -> b.copy(width = v) }), 0.5f..24f, default = 4f)
            if (border.style != "rainbow") {
                FillEditor(
                    editor.map({ it.fill }, { b, v -> b.copy(fill = v) }), onPickImage, allowImage = false,
                    types = listOf("solid" to "Color", "linear" to "Gradient", "sweep" to "Sweep"),
                )
            }
            if (border.style == "glow") StudioSlider("Glow", editor.map({ it.glow }, { b, v -> b.copy(glow = v) }), 2f..48f, default = 12f)
            if (border.style == "rainbow" || border.fill.type == "sweep") {
                ToggleRow("Spin the colors", border.spin) { v -> editor.update { it.copy(spin = v) } }
            }
            StudioSlider(gapLabel, editor.map({ it.gap }, { b, v -> b.copy(gap = v) }), 0f..16f, default = 0f)
        }
    }
}

/** A grid of the shapes themselves to pick from, plus the shape's own settings. */
@Composable
fun ShapePicker(editor: Editor<ShapeSpec>, kinds: List<String> = SHAPE_KINDS) {
    val spec = editor.value
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            kinds.forEach { k ->
                val on = k == spec.kind
                Column(
                    Modifier.width(62.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { editor.update { it.copy(kind = k) } }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ShapeSwatch(k, false, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), Modifier.size(34.dp))
                    Text(
                        k.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                    )
                }
            }
        }
        if (spec.kind == "rounded") StudioSlider("Corners", editor.map({ it.corner }, { s, v -> s.copy(corner = v) }), 0f..0.5f, { "${(it * 200).roundToInt()}%" }, default = 0.18f)
        if (spec.kind == "star" || spec.kind == "flower") {
            StudioSlider(
                if (spec.kind == "star") "Points" else "Petals",
                editor.map({ it.points.toFloat() }, { s, v -> s.copy(points = v.roundToInt()) }),
                3f..16f, steps = 12, default = 5f,
            )
        }
    }
}

val FONTS = listOf("default" to "Clean", "title" to "Display", "serif" to "Serif", "mono" to "Mono", "cursive" to "Script")

/** Font, size, weight, spacing, case, alignment of one text piece. Color and effects are separate. */
@Composable
fun TypeEditor(editor: Editor<TextSpec>) {
    val spec = editor.value
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionRow(FONTS, spec.font, { f -> editor.update { it.copy(font = f) } }, label = "Font")
        StudioSlider("Size", editor.map({ it.size }, { s, v -> s.copy(size = v) }), 8f..72f, default = 16f)
        if (spec.font != "title") {
            StudioSlider("Weight", editor.map({ it.weight.toFloat() }, { s, v -> s.copy(weight = (v / 100).roundToInt() * 100) }), 100f..900f, { "${it.roundToInt()}" }, steps = 7, default = 400f)
        }
        StudioSlider("Letter spacing", editor.map({ it.letterSpacing }, { s, v -> s.copy(letterSpacing = v) }), -2f..12f, { ((it * 10).roundToInt() / 10f).toString() }, default = 0f)
        OptionRow(listOf("start" to "Left", "center" to "Center", "end" to "Right"), spec.align, { a -> editor.update { it.copy(align = a) } }, label = "Align")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { ChipToggle("Italic", spec.italic) { v -> editor.update { it.copy(italic = v) } } }
            Box(Modifier.weight(1f)) { ChipToggle("ALL CAPS", spec.upper) { v -> editor.update { it.copy(upper = v) } } }
        }
    }
}

/** Color, gradient letters, shadow and opacity of one text piece. */
@Composable
fun TextColorEditor(editor: Editor<TextSpec>, onPickImage: ((String) -> Unit) -> Unit) {
    val spec = editor.value
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleRow("Use the accent color", spec.useAccent) { v -> editor.update { it.copy(useAccent = v) } }
        if (!spec.useAccent) ColorField("Color", spec.color, { c -> editor.update { it.copy(color = c) } }, allowAuto = true)
        ToggleRow("Gradient letters", spec.gradient != null) { on ->
            editor.update { it.copy(gradient = if (on) Fill(type = "linear", colors = listOf("#FFC88E", "#EF7B6B"), angle = 0f) else null) }
        }
        if (spec.gradient != null) {
            FillEditor(
                editor.map({ it.gradient ?: Fill(type = "linear") }, { s, v -> s.copy(gradient = v) }), onPickImage, allowImage = false,
                types = listOf("linear" to "Gradient", "radial" to "Radial", "sweep" to "Sweep"),
            )
        }
        ToggleRow("Shadow", spec.shadowColor != null) { on -> editor.update { it.copy(shadowColor = if (on) "#000000" else null) } }
        if (spec.shadowColor != null) {
            ColorField("Shadow color", spec.shadowColor, { c -> editor.update { it.copy(shadowColor = c ?: "#000000") } })
            StudioSlider("Shadow softness", editor.map({ it.shadowBlur }, { s, v -> s.copy(shadowBlur = v) }), 0f..40f, default = 8f)
        }
        StudioSlider("Opacity", editor.map({ it.opacity }, { s, v -> s.copy(opacity = v) }), 0.1f..1f, ::pct, default = 1f)
    }
}

/** A toggle that reads as a chip: on = filled. */
@Composable
fun ChipToggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .clickable { onChange(!on) }.padding(vertical = 10.dp),
    )
}

/** A 48dp icon button with a caption under it, for toolbars. */
@Composable
fun ToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    val color = when {
        !enabled -> tint.copy(alpha = 0.3f)
        active -> MaterialTheme.colorScheme.primary
        else -> tint
    }
    Column(
        modifier.widthIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        AppIcon(icon, size = 22.dp, tint = color)
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, color = color, maxLines = 1)
    }
}

/** A round 44dp icon button (top bar, selection bar). */
@Composable
fun RoundIconButton(icon: ImageVector, onClick: () -> Unit, enabled: Boolean = true, tint: Color = MaterialTheme.colorScheme.onSurface, modifier: Modifier = Modifier, flipX: Boolean = false) {
    Box(
        modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(icon, size = 22.dp, tint = tint.copy(alpha = if (enabled) 1f else 0.3f), modifier = if (flipX) Modifier.rotate(180f) else Modifier)
    }
}

/** A thin preview strip of a fill, for the looks gallery and layer rows. */
@Composable
fun FillStrip(fill: Fill, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(4.dp)).drawBehind { fillBrush(fill, Size(size.width, size.height))?.let { drawRect(it) } })
}

@Composable
fun SpacerH(h: Int) = Spacer(Modifier.height(h.dp))
