package app.musicrant.feature.profile.design

import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import app.musicrant.data.profile.PublicProfile
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.core.platform.PlatformBackHandler
import app.musicrant.data.profile.AvatarStyle
import app.musicrant.data.profile.BannerStyle
import app.musicrant.data.profile.BioStyle
import app.musicrant.data.profile.ButtonsStyle
import app.musicrant.data.profile.DesignElement
import app.musicrant.data.profile.DesignPresets
import app.musicrant.data.profile.Effects
import app.musicrant.data.profile.ElementLayout
import app.musicrant.data.profile.Fill
import app.musicrant.data.profile.PageStyle
import app.musicrant.data.profile.ProfileDesign
import app.musicrant.data.profile.StatsStyle
import app.musicrant.data.profile.Sticker
import app.musicrant.data.profile.TabsStyle
import app.musicrant.data.profile.TextSpec
import app.musicrant.feature.main.LocalSwipeBackSuppressed
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import app.musicrant.ui.components.CropSpec
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.components.rememberCroppedPhotoPicker
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** The dock's tool pages. */
private enum class Panel(val label: String, val icon: ImageVector) {
    Looks("Looks", AppIcons.Sparkle),
    Page("Page", AppIcons.Wallpaper),
    Banner("Banner", AppIcons.Panorama),
    Picture("Picture", AppIcons.AccountCircle),
    Text("Text", AppIcons.TextFields),
    Blocks("Blocks", AppIcons.BarChart),
    Stickers("Stickers", AppIcons.Emoji),
    Effects("Effects", AppIcons.AutoFix),
    Layers("Layers", AppIcons.Layers),
}

private val STICKER_KINDS = listOf(
    "star" to "Star", "heart" to "Heart", "sparkle" to "Sparkle", "bolt" to "Bolt", "flame" to "Flame", "crown" to "Crown",
    "moon" to "Moon", "burst" to "Burst", "note" to "Note", "disc" to "Disc", "flower" to "Flower", "hexagon" to "Hexagon",
    "diamond" to "Diamond", "circle" to "Dot",
)

private val TEXT_PIECES = listOf("name" to "Name", "handle" to "@handle", "meta" to "Details", "bio" to "Bio")
private val BLOCK_PIECES = listOf("stats" to "Stats", "buttons" to "Buttons", "tabs" to "Tabs")

private val RAIL_HEIGHT = 64.dp

/**
 * Profile Studio (DEAFENING): build mode for your profile. The whole screen is your profile,
 * live. Tap a piece to select it, then drag to move it, pinch to resize, twist to turn it; the
 * selection bar above the dock has the rest (layer order, hide, straighten, duplicate…).
 *
 * The dock at the bottom is a rail of tool pages; tapping one slides its page up over the preview
 * (drag its handle for more or less room, tap the page's rail button again to tuck it away).
 * Undo and redo at the top, a full-screen preview, and Save.
 */
@Composable
fun ProfileStudioScreen(viewModel: ProfileStudioViewModel, onClose: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var panel by remember { mutableStateOf(Panel.Looks) }
    var panelOpen by remember { mutableStateOf(true) }
    var preview by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var dockHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    LaunchedEffect(ui.done) { if (ui.done) onClose() }
    // Dragging a piece near the left edge must not double as the swipe-back gesture.
    val swipeBack = LocalSwipeBackSuppressed.current
    DisposableEffect(Unit) {
        swipeBack.value = true
        onDispose { swipeBack.value = false }
    }
    PlatformBackHandler(enabled = preview || ui.selected != null || ui.dirty) {
        when {
            preview -> preview = false
            ui.selected != null -> viewModel.select(null)
            else -> confirmLeave = true
        }
    }

    // Where a picked image goes once it's uploaded (a fill's photo, a pattern...).
    var imageTarget by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val pickImage = rememberCroppedPhotoPicker(CropSpec.Photo) { bytes ->
        val target = imageTarget
        if (target != null) viewModel.uploadImage(bytes, target)
    }
    val onPickImage: ((String) -> Unit) -> Unit = { target -> imageTarget = target; pickImage(false) }

    // Selecting a piece on the canvas opens its page.
    LaunchedEffect(ui.selected) {
        val sel = ui.selected ?: return@LaunchedEffect
        panelFor(sel)?.let { panel = it; panelOpen = true }
    }
    // Toasts clear themselves.
    LaunchedEffect(ui.toast) { if (ui.toast != null) { delay(1800); viewModel.clearToast() } }
    LaunchedEffect(ui.error) { if (ui.error != null) { delay(5000); viewModel.clearError() } }
    // Entering the preview replays the entrance, like opening the profile would.
    LaunchedEffect(preview) { if (preview) viewModel.replayEntrance() }

    val root = Editor(ui.design, viewModel::update, viewModel::edit, viewModel::commit)
    val palette = remember(ui.design) { ui.design.usedColors() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        CompositionLocalProvider(LocalDesignPalette provides palette) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val screenH = maxHeight
                Column(Modifier.fillMaxSize()) {
                    AnimatedVisibility(!preview) {
                        StudioTopBar(
                            ui = ui,
                            onClose = { if (ui.dirty) confirmLeave = true else onClose() },
                            onUndo = viewModel::undo,
                            onRedo = viewModel::redo,
                            onPreview = { viewModel.select(null); preview = true },
                            onSave = { viewModel.save() },
                            onSaveKeep = { viewModel.save(andClose = false) },
                            onReplay = viewModel::replayEntrance,
                            onMyColors = viewModel::startFromMyColors,
                            onResetLayout = viewModel::resetLayout,
                            onClearStickers = viewModel::clearStickers,
                            onRemove = { confirmRemove = true },
                        )
                    }

                    val profile = ui.profile
                    if (ui.loading || profile == null) {
                        Box(Modifier.fillMaxSize(), Alignment.Center) {
                            if (ui.loading) CircularProgressIndicator()
                            else Text(ui.error ?: "Couldn't load your profile.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        return@Column
                    }

                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        // Live preview: the real header, in build mode (or exactly as others see it).
                        DesignedPageBackground(ui.design.page, Modifier.matchParentSize())
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            if (preview) Spacer(Modifier.statusBarsPadding())
                            DesignedProfileHeader(
                                design = ui.design,
                                profile = profile,
                                fallbackAccent = MaterialTheme.colorScheme.primary,
                                actions = DesignActions(),
                                edit = if (preview) null else DesignEditHooks(
                                    selected = ui.selected,
                                    onSelect = viewModel::select,
                                    onTransform = viewModel::transform,
                                    onTransformEnd = viewModel::transformEnd,
                                    replay = ui.replay,
                                    transforming = ui.transforming,
                                ),
                            )
                            if (!preview) HeightHandle(ui.design.canvasHeight, root.map({ it.canvasHeight }, { d, v -> d.copy(canvasHeight = v) }))
                            PreviewBelow(ui.design)
                            Spacer(Modifier.height(with(density) { dockHeightPx.toDp() } + 24.dp))
                        }

                        // Status over the preview, never shifting the layout.
                        Column(Modifier.align(Alignment.TopCenter).padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (ui.uploading) {
                                Pill {
                                    CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                                    Text("Uploading image…", color = Color.White, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            ui.toast?.let { Pill { AppIcon(AppIcons.Check, size = 14.dp, tint = Color.White); Text(it, color = Color.White, style = MaterialTheme.typography.labelMedium) } }
                            ui.error?.let { message ->
                                Pill(Modifier.clickable { viewModel.clearError() }, color = Color(0xFFB3261E)) {
                                    Text(message, color = Color.White, style = MaterialTheme.typography.labelMedium)
                                    AppIcon(AppIcons.Close, size = 14.dp, tint = Color.White)
                                }
                            }
                        }

                        if (preview) {
                            Row(
                                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp)
                                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.78f))
                                    .clickable { preview = false }.padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppIcon(AppIcons.Edit, size = 16.dp, tint = Color.White)
                                Text("Back to editing", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // The dock, over the preview.
                if (!preview && ui.profile != null && !ui.loading) {
                    StudioDock(
                        ui = ui,
                        vm = viewModel,
                        root = root,
                        panel = panel,
                        open = panelOpen,
                        screenHeight = screenH,
                        onPanel = { p ->
                            if (p == panel) panelOpen = !panelOpen else { panel = p; panelOpen = true }
                        },
                        onOpenChange = { panelOpen = it },
                        onPickImage = onPickImage,
                        onRemoveDesign = { confirmRemove = true },
                        modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { dockHeightPx = it.height },
                    )
                }
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave without saving?") },
            text = { Text("Your changes to this design will be lost.") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; viewModel.discardDraft(); onClose() }) { Text("Discard", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Keep editing") } },
        )
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Go back to the standard profile?") },
            text = { Text("Your design will be deleted from your account.") },
            confirmButton = { TextButton(onClick = { confirmRemove = false; viewModel.removeDesign() }) { Text("Remove design", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

private fun panelFor(selected: String): Panel? = when {
    selected.stickerId() != null -> Panel.Stickers
    selected == DesignElement.Banner.id -> Panel.Banner
    selected == DesignElement.Avatar.id -> Panel.Picture
    TEXT_PIECES.any { it.first == selected } -> Panel.Text
    selected == DesignElement.Stats.id || selected == DesignElement.Buttons.id -> Panel.Blocks
    else -> null
}

/** Every distinct color the design uses, for the color sheet's "in this design" row. */
private fun ProfileDesign.usedColors(): List<Color> {
    val out = ArrayList<String>()
    fun add(c: String?) { if (c != null) out += c }
    fun add(f: Fill?) { if (f != null && f.type in setOf("solid", "linear", "radial", "sweep")) f.colors.forEach { add(it) } }
    add(accent); add(ink)
    add(page.background); add(page.postCardColor)
    add(banner.fill); add(banner.border.fill)
    add(avatar.border.fill); add(avatar.halo)
    listOf(name, handle, meta, bio.text).forEach { add(it.color); add(it.gradient) }
    add(bio.card)
    add(stats.fill); add(stats.ink); add(buttons.fill); add(buttons.ink); add(tabs.fill); add(tabs.ink)
    stickers.forEach { add(it.fill) }
    return out.mapNotNull { hex(it).takeIf { c -> c != Color.Unspecified } }.distinctBy { it.toArgb() }.take(14)
}

// MARK: chrome

@Composable
private fun StudioTopBar(
    ui: StudioState,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onSaveKeep: () -> Unit,
    onReplay: () -> Unit,
    onMyColors: () -> Unit,
    onResetLayout: () -> Unit,
    onClearStickers: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(AppIcons.Close, onClick = onClose)
        Column(Modifier.weight(1f).padding(start = 2.dp)) {
            Text("Studio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                if (ui.dirty) "Unsaved" else "Saved",
                style = MaterialTheme.typography.labelSmall,
                color = if (ui.dirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        RoundIconButton(AppIcons.Undo, enabled = ui.canUndo, onClick = onUndo)
        RoundIconButton(AppIcons.Redo, enabled = ui.canRedo, onClick = onRedo)
        RoundIconButton(AppIcons.Visibility, onClick = onPreview)
        Box {
            RoundIconButton(AppIcons.MoreVert, onClick = { menu = true })
            AppMenu(expanded = menu, onDismiss = { menu = false }) {
                AppMenuItem("Save and keep editing", AppIcons.Check, enabled = ui.canSave, onClick = { menu = false; onSaveKeep() })
                AppMenuItem("Replay the entrance", AppIcons.Play, onClick = { menu = false; onReplay() })
                AppMenuItem("Start from my profile colors", AppIcons.Palette, onClick = { menu = false; onMyColors() })
                AppMenuItem("Put every piece back in place", AppIcons.History, onClick = { menu = false; onResetLayout() })
                AppMenuItem("Remove all stickers", AppIcons.Emoji, enabled = ui.design.stickers.isNotEmpty(), onClick = { menu = false; onClearStickers() })
                AppMenuItem("Back to the standard profile", AppIcons.Delete, destructive = true, onClick = { menu = false; onRemove() })
            }
        }
        Spacer(Modifier.width(4.dp))
        // Fixed width, so swapping the label for the spinner doesn't resize it.
        Box(
            Modifier.width(78.dp).height(38.dp).clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = if (ui.canSave) 1f else 0.35f))
                .clickable(enabled = ui.canSave, onClick = onSave),
            contentAlignment = Alignment.Center,
        ) {
            if (ui.saving) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            else Text("Save", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.width(6.dp))
    }
}

@Composable
private fun Pill(modifier: Modifier = Modifier, color: Color = Color.Black.copy(alpha = 0.78f), content: @Composable () -> Unit) {
    Row(
        modifier.padding(4.dp).clip(RoundedCornerShape(50)).background(color).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/** The bar under the header: drag it to make the header taller or shorter. */
@Composable
private fun HeightHandle(height: Float, editor: Editor<Float>) {
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(height)
    val ed by rememberUpdatedState(editor)
    Box(
        Modifier.fillMaxWidth().height(36.dp).pointerInput(Unit) {
            var h = 0f
            detectVerticalDragGestures(
                onDragStart = { h = current; dragging = true },
                onDragEnd = { dragging = false; ed.commit() },
                onDragCancel = { dragging = false; ed.commit() },
            ) { change, dy ->
                change.consume()
                h = (h + with(density) { dy.toDp().value }).coerceIn(260f, 1400f)
                val v = h
                ed.edit { v }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(64.dp).height(5.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (dragging) 0.7f else 0.35f)))
            if (dragging) {
                Text("${height.roundToInt()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
private fun PreviewBelow(d: ProfileDesign) {
    val tabColor = hex(d.tabs.fill.colors.firstOrNull(), MaterialTheme.colorScheme.primary)
    SegmentedPills(
        options = listOf("Posts", "Replies", "Bookmarks"),
        selectedIndex = 0,
        onSelect = {},
        accent = tabColor,
        onAccent = hex(d.tabs.ink, Color.White),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
    val cards = d.page.postCards && d.page.background.type != "none"
    val card = hex(d.page.postCardColor, MaterialTheme.colorScheme.surface).copy(alpha = d.page.postCardOpacity)
    val line = hex(d.ink, MaterialTheme.colorScheme.onSurface)
    repeat(2) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)
                .clip(RoundedCornerShape(if (cards) d.page.postCardCorner.dp else 0.dp))
                .background(if (cards) card else Color.Transparent)
                .padding(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(line.copy(alpha = 0.18f)))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.width(120.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(line.copy(alpha = 0.22f)))
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(line.copy(alpha = 0.14f)))
                    Box(Modifier.width(200.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(line.copy(alpha = 0.14f)))
                }
            }
        }
    }
}

// MARK: dock

/**
 * The selection bar (when a piece is selected), the open tool page, and the rail. The page's
 * height is remembered as the user drags its handle, and snaps to tucked / half / tall.
 */
@Composable
private fun StudioDock(
    ui: StudioState,
    vm: ProfileStudioViewModel,
    root: Editor<ProfileDesign>,
    panel: Panel,
    open: Boolean,
    screenHeight: Dp,
    onPanel: (Panel) -> Unit,
    onOpenChange: (Boolean) -> Unit,
    onPickImage: ((String) -> Unit) -> Unit,
    onRemoveDesign: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val half = minOf(330.dp, screenHeight * 0.4f)
    val tall = screenHeight * 0.66f
    val scope = rememberCoroutineScope()
    val heightDp = remember { Animatable(half.value) }
    var wasOpen by remember { mutableStateOf(open) }
    var lastOpenHeight by remember { mutableStateOf(half.value) }
    val isOpen by rememberUpdatedState(open)
    val setOpen by rememberUpdatedState(onOpenChange)
    LaunchedEffect(open) {
        if (open != wasOpen) {
            wasOpen = open
            heightDp.animateTo(if (open) lastOpenHeight else 0f, tween(260))
        }
    }

    Column(modifier.fillMaxWidth().imePadding()) {
        // Selection bar: floats above the dock surface.
        AnimatedVisibility(
            ui.selected != null,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
        ) {
            val sel = ui.selected ?: ""
            SelectionBar(sel, ui.design, vm)
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            shadowElevation = 12.dp,
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                // The drag handle (only when there's a page to size).
                Box(
                    Modifier.fillMaxWidth().height(22.dp).pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                val h = heightDp.value
                                val target = listOf(0f, half.value, tall.value).minByOrNull { abs(it - h) } ?: half.value
                                scope.launch { heightDp.animateTo(target, tween(220)) }
                                if (target > 0f) { lastOpenHeight = target; if (!isOpen) setOpen(true) }
                                else if (isOpen) setOpen(false)
                                wasOpen = target > 0f
                            },
                        ) { change, dy ->
                            change.consume()
                            val next = (heightDp.value - with(density) { dy.toDp().value }).coerceIn(0f, tall.value)
                            scope.launch { heightDp.snapTo(next) }
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.width(40.dp).height(5.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)))
                }
                // The page: keyed so every page opens scrolled to its top.
                Box(Modifier.fillMaxWidth().height(heightDp.value.dp)) {
                    key(panel) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            when (panel) {
                                Panel.Looks -> LooksPanel(ui.design, vm, onRemoveDesign)
                                Panel.Page -> PagePanel(root, onPickImage)
                                Panel.Banner -> BannerPanel(root, vm, onPickImage)
                                Panel.Picture -> PicturePanel(root, vm, onPickImage)
                                Panel.Text -> TextPanel(root, ui.selected, vm, onPickImage)
                                Panel.Blocks -> BlocksPanel(root, ui.selected, vm, onPickImage)
                                Panel.Stickers -> StickersPanel(root, ui.selected, vm, onPickImage)
                                Panel.Effects -> EffectsPanel(root, vm)
                                Panel.Layers -> LayersPanel(root, ui.selected, vm)
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Rail(panel, open, onPanel)
            }
        }
    }
}

@Composable
private fun Rail(panel: Panel, open: Boolean, onSelect: (Panel) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(RAIL_HEIGHT).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Panel.entries.forEach { p ->
            ToolButton(p.icon, p.label, onClick = { onSelect(p) }, active = p == panel && open, modifier = Modifier.width(68.dp))
        }
    }
}

/** The selected piece's name and its quick tools. One row; scrolls if the phone is narrow. */
@Composable
private fun SelectionBar(selected: String, d: ProfileDesign, vm: ProfileStudioViewModel) {
    val sticker = selected.stickerId()
    val layout = if (sticker == null) d.layout[selected] else null
    val order = vm.layerOrder(d)
    val index = order.indexOf(selected)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.inverseSurface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = MaterialTheme.colorScheme.inverseOnSurface
        Text(
            vm.labelFor(selected),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(74.dp).padding(start = 6.dp),
        )
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            if (layout != null) {
                ToolButton(if (layout.visible) AppIcons.Visibility else AppIcons.VisibilityOff, if (layout.visible) "Hide" else "Show", { vm.toggleVisible(selected) }, tint = ink)
            } else if (sticker != null) {
                ToolButton(AppIcons.Copy, "Duplicate", { vm.duplicateSticker(sticker) }, tint = ink)
            }
            ToolButton(AppIcons.ArrowUpward, "Forward", { vm.reorder(selected, +1) }, enabled = index in 0 until order.lastIndex, tint = ink)
            ToolButton(AppIcons.ArrowDownward, "Back", { vm.reorder(selected, -1) }, enabled = index > 0, tint = ink)
            ToolButton(AppIcons.CenterFocus, "Center", { vm.centerHorizontally(selected) }, tint = ink)
            ToolButton(AppIcons.RotateLeft, "Straighten", { vm.straighten(selected) }, tint = ink)
            if (layout != null) ToolButton(AppIcons.History, "Reset", { vm.resetPlacement(selected) }, tint = ink)
            ToolButton(AppIcons.Delete, if (sticker != null) "Delete" else "Hide", { vm.removeSelected() }, tint = Color(0xFFFF6B6B))
        }
        RoundIconButton(AppIcons.Close, onClick = { vm.select(null) }, tint = ink, modifier = Modifier.size(40.dp))
    }
}

// MARK: shared sections

/** Where a piece sits and how it shows: position, size, width, opacity, turn, reset. */
@Composable
private fun PlacementSection(id: String, root: Editor<ProfileDesign>, vm: ProfileStudioViewModel, open: Boolean = false) {
    val d = root.value
    val l = d.layout[id] ?: return
    val e = root.map({ it.layout[id] ?: ElementLayout() }, { dd, v -> dd.copy(layout = dd.layout + (id to v)) })
    val classic = DesignPresets.classicLayout[id]
    StudioSection("Placement", collapsible = true, open = open, summary = if (l.visible) "${pct(l.scale)} · ${l.rotation.roundToInt()}°" else "Hidden") {
        ToggleRow("Show on my profile", l.visible) { v -> e.update { it.copy(visible = v) } }
        StudioSlider("Across", e.map({ it.x }, { ll, v -> ll.copy(x = v) }), 0f..1f, ::pct, default = 0.5f)
        StudioSlider("Down", e.map({ it.y }, { ll, v -> ll.copy(y = v) }), 0f..d.canvasHeight, ::dpLabel, default = classic?.y)
        StudioSlider("Size", e.map({ it.scale }, { ll, v -> ll.copy(scale = v) }), 0.2f..4f, ::pct, default = 1f)
        if (l.width != null) StudioSlider(if (id in setOf("name", "handle", "meta")) "Max width" else "Width", e.map({ it.width ?: 1f }, { ll, v -> ll.copy(width = v) }), 0.2f..1.2f, ::pct, default = classic?.width)
        StudioSlider("Opacity", e.map({ it.opacity }, { ll, v -> ll.copy(opacity = v) }), 0.1f..1f, ::pct, default = 1f)
        StudioSlider("Turn", e.map({ it.rotation.coerceIn(-180f, 180f) }, { ll, v -> ll.copy(rotation = v) }), -180f..180f, ::degLabel, default = 0f)
        ActionRow("Put it back where it started", AppIcons.History) { vm.resetPlacement(id) }
    }
}

// MARK: panels

@Composable
private fun LooksPanel(d: ProfileDesign, vm: ProfileStudioViewModel, onRemove: () -> Unit) {
    // The look currently applied (stickers aside), to mark it.
    val current = remember(d) {
        val bare = d.copy(stickers = emptyList())
        DesignPresets.all.indexOfFirst { it.second.copy(stickers = emptyList()) == bare }
    }
    val profile = vm.ui.collectAsStateWithLifecycle().value.profile
    StudioSection("Start from a look") {
        Text(
            "Pick one, then make it yours with the other tools. Stickers you added stay.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Lazy: each card is a real (miniature) header, so only the ones on screen are drawn.
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(DesignPresets.all, key = { _, look -> look.first }) { i, (name, preset) ->
                PresetCard(name, preset, profile, selected = i == current) { vm.applyPreset(preset) }
            }
        }
        ActionRow("Start from my profile colors", AppIcons.Palette, onClick = vm::startFromMyColors)
    }
    StudioSection("Tips") {
        TipRow(AppIcons.Edit, "Tap any piece of your profile to select it. Drag to move, pinch to resize, twist to turn.")
        TipRow(AppIcons.Layers, "The bar that appears above the dock orders, hides and straightens the selected piece.")
        TipRow(AppIcons.Visibility, "The eye at the top shows the profile exactly as visitors will see it.")
    }
    ActionRow("Go back to the standard profile", AppIcons.Delete, tint = MaterialTheme.colorScheme.error, onClick = onRemove)
}

@Composable
private fun TipRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppIcon(icon, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The width a look is laid out at before being shrunk into its card (a typical phone). */
private val PRESET_DESIGN_WIDTH = 390.dp
private val PRESET_CARD_WIDTH = 124.dp
private val PRESET_CARD_HEIGHT = 172.dp

/**
 * A look as it will really be: the member's own header drawn with it, shrunk to a card. Still
 * (no entrance, no motion), and nothing in it reacts to touch except picking the look.
 */
@Composable
private fun PresetCard(name: String, preset: ProfileDesign, profile: PublicProfile?, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val still = remember(preset) {
        preset.copy(
            effects = preset.effects.copy(entrance = "none", particles = "none", shimmer = false),
            avatar = preset.avatar.copy(motion = "none"),
            stickers = preset.stickers.map { it.copy(motion = "none") },
        )
    }
    val factor = PRESET_CARD_WIDTH / PRESET_DESIGN_WIDTH
    // The miniature is composed at a proportionally smaller density, so 390dp inside it is
    // the card's own width in pixels. Laying it out at phone size and shrinking the result
    // with a layer meant every card rasterised a full-size header, loaded the picture and
    // banner at full size, and was re-scaled on each frame the row scrolled.
    val real = LocalDensity.current
    val small = remember(real, factor) { Density(real.density * factor, real.fontScale) }
    Column(Modifier.width(PRESET_CARD_WIDTH), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(PRESET_CARD_HEIGHT).clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            if (still.page.background.type != "none") FillLayer(still.page.background, RectangleShape, Modifier.matchParentSize())
            if (profile != null) {
                val accent = MaterialTheme.colorScheme.primary
                CompositionLocalProvider(LocalDensity provides small) {
                    Box(
                        // Its own height, not the card's: the card clips what runs past it.
                        Modifier.layout { measurable, constraints ->
                            val p = measurable.measure(
                                Constraints.fixed(constraints.maxWidth, still.canvasHeight.dp.roundToPx())
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) { p.place(0, 0) }
                        }
                        // Drawn once into a texture; scrolling the row then only moves it.
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
                    ) {
                        DesignedProfileHeader(
                            design = still,
                            profile = profile,
                            fallbackAccent = accent,
                            actions = DesignActions(),
                        )
                    }
                }
            }
            // Over the miniature, so its buttons and picture don't take the tap.
            Box(Modifier.matchParentSize().clickable(onClick = onClick))
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) { AppIcon(AppIcons.Check, size = 13.dp, tint = MaterialTheme.colorScheme.onPrimary) }
            }
        }
        Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(vertical = 6.dp))
    }
}

@Composable
private fun PagePanel(root: Editor<ProfileDesign>, onPickImage: ((String) -> Unit) -> Unit) {
    val d = root.value
    val page = root.map({ it.page }, { dd, v -> dd.copy(page = v) })
    StudioSection("Background of the whole page") {
        FillEditor(page.map({ it.background }, { p, v -> p.copy(background = v) }), onPickImage)
        if (d.page.background.type != "none") {
            OptionRow(listOf("none" to "Still", "drift" to "Drift", "aurora" to "Aurora", "pulse" to "Pulse"), d.page.motion,
                { m -> page.update { it.copy(motion = m) } }, label = "Motion")
        }
    }
    StudioSection("Colors") {
        ColorField("Text color", d.ink, { c -> root.update { it.copy(ink = c) } }, allowAuto = true)
        ColorField("Accent", d.accent, { c -> root.update { it.copy(accent = c) } }, allowAuto = true)
        Text(
            "The accent colors handles, active tabs and highlights. Auto uses the app's own.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    StudioSection("Posts on your page", collapsible = true, open = d.page.background.type != "none", summary = if (d.page.postCards) "On cards" else "Plain") {
        ToggleRow("Put posts on cards", d.page.postCards) { v -> page.update { it.copy(postCards = v) } }
        if (d.page.postCards) {
            ColorField("Card color", d.page.postCardColor, { c -> page.update { it.copy(postCardColor = c) } }, allowAuto = true)
            StudioSlider("Card opacity", page.map({ it.postCardOpacity }, { p, v -> p.copy(postCardOpacity = v) }), 0.2f..1f, ::pct, default = 0.92f)
            StudioSlider("Card corners", page.map({ it.postCardCorner }, { p, v -> p.copy(postCardCorner = v) }), 0f..32f, default = 18f)
        }
    }
}

@Composable
private fun BannerPanel(root: Editor<ProfileDesign>, vm: ProfileStudioViewModel, onPickImage: ((String) -> Unit) -> Unit) {
    val b = root.value.banner
    val e: Editor<BannerStyle> = root.map({ it.banner }, { d, v -> d.copy(banner = v) })
    StudioSection("Banner") {
        ToggleRow("Show my banner photo", b.usePhoto) { v -> e.update { it.copy(usePhoto = v) } }
        StudioSlider("Height", e.map({ it.height }, { s, v -> s.copy(height = v) }), 250f..600f, default = 250f)
        StudioSlider("Blur", e.map({ it.blur }, { s, v -> s.copy(blur = v) }), 0f..40f, default = 0f)
        StudioSlider("Darken", e.map({ it.dim }, { s, v -> s.copy(dim = v) }), 0f..0.9f, ::pct, default = 0f)
    }
    StudioSection("Behind or instead of the photo", collapsible = true, open = true, summary = b.fill.summary()) {
        FillEditor(e.map({ it.fill }, { s, v -> s.copy(fill = v) }), onPickImage)
    }
    StudioSection("Shape", collapsible = true, summary = b.shape.kind.replaceFirstChar { it.uppercase() }) {
        ShapePicker(e.map({ it.shape }, { s, v -> s.copy(shape = v) }))
    }
    StudioSection("Fade into the page", collapsible = true, summary = if (b.fadeBottom > 0f || b.fadeTop > 0f || b.fadeLeft > 0f || b.fadeRight > 0f) "On" else "Off") {
        StudioSlider("Top", e.map({ it.fadeTop }, { s, v -> s.copy(fadeTop = v) }), 0f..0.9f, ::pct, default = 0f)
        StudioSlider("Bottom", e.map({ it.fadeBottom }, { s, v -> s.copy(fadeBottom = v) }), 0f..0.9f, ::pct, default = 0.45f)
        StudioSlider("Left", e.map({ it.fadeLeft }, { s, v -> s.copy(fadeLeft = v) }), 0f..0.9f, ::pct, default = 0f)
        StudioSlider("Right", e.map({ it.fadeRight }, { s, v -> s.copy(fadeRight = v) }), 0f..0.9f, ::pct, default = 0f)
    }
    StudioSection("Border", collapsible = true, summary = b.border.summary()) {
        BorderEditor(e.map({ it.border }, { s, v -> s.copy(border = v) }), onPickImage, gapLabel = "Gap to the banner")
    }
    PlacementSection(DesignElement.Banner.id, root, vm)
}

@Composable
private fun PicturePanel(root: Editor<ProfileDesign>, vm: ProfileStudioViewModel, onPickImage: ((String) -> Unit) -> Unit) {
    val a = root.value.avatar
    val e: Editor<AvatarStyle> = root.map({ it.avatar }, { d, v -> d.copy(avatar = v) })
    StudioSection("Picture") {
        StudioSlider("Size", e.map({ it.size }, { s, v -> s.copy(size = v) }), 48f..320f, default = 150f)
        OptionRow(listOf("none" to "Still", "float" to "Float", "pulse" to "Pulse", "wobble" to "Wobble", "bounce" to "Bounce", "spin" to "Spin ring"),
            a.motion, { m -> e.update { it.copy(motion = m) } }, label = "Motion")
    }
    StudioSection("Shape", collapsible = true, open = true, summary = a.shape.kind.replaceFirstChar { it.uppercase() }) {
        ShapePicker(e.map({ it.shape }, { s, v -> s.copy(shape = v) }))
    }
    StudioSection("Border", collapsible = true, open = true, summary = a.border.summary()) {
        BorderEditor(e.map({ it.border }, { s, v -> s.copy(border = v) }), onPickImage)
    }
    StudioSection("Halo", collapsible = true, summary = a.halo.summary()) {
        Text("A second ring outside the border.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FillEditor(e.map({ it.halo }, { s, v -> s.copy(halo = v) }), onPickImage, allowImage = false)
        if (a.halo.type != "none") StudioSlider("Halo width", e.map({ it.haloWidth }, { s, v -> s.copy(haloWidth = v) }), 2f..48f, default = 10f)
    }
    StudioSection("Shadow", collapsible = true, summary = if (a.shadow > 0f) "${a.shadow.roundToInt()}" else "None") {
        StudioSlider("Shadow size", e.map({ it.shadow }, { s, v -> s.copy(shadow = v) }), 0f..48f, default = 18f)
        if (a.shadow > 0f) ColorField("Shadow color", a.shadowColor, { c -> c?.let { col -> e.update { it.copy(shadowColor = col) } } })
    }
    PlacementSection(DesignElement.Avatar.id, root, vm)
}

@Composable
private fun TextPanel(root: Editor<ProfileDesign>, selected: String?, vm: ProfileStudioViewModel, onPickImage: ((String) -> Unit) -> Unit) {
    var which by remember { mutableStateOf(selected?.takeIf { s -> TEXT_PIECES.any { it.first == s } } ?: "name") }
    LaunchedEffect(selected) { if (TEXT_PIECES.any { it.first == selected }) which = selected!! }
    // Picking one here selects it on the preview too.
    OptionRow(TEXT_PIECES, which, { which = it; vm.select(it) })
    val e: Editor<TextSpec> = when (which) {
        "name" -> root.map({ it.name }, { d, v -> d.copy(name = v) })
        "handle" -> root.map({ it.handle }, { d, v -> d.copy(handle = v) })
        "meta" -> root.map({ it.meta }, { d, v -> d.copy(meta = v) })
        else -> root.map({ it.bio.text }, { d, v -> d.copy(bio = d.bio.copy(text = v)) })
    }
    key(which) {
        StudioSection("Type") { TypeEditor(e) }
        StudioSection("Color and effects", collapsible = true, open = true) { TextColorEditor(e, onPickImage) }
        if (which == "bio") {
            val bio: Editor<BioStyle> = root.map({ it.bio }, { d, v -> d.copy(bio = v) })
            val b = bio.value
            StudioSection("Card behind the bio", collapsible = true, summary = b.card.summary()) {
                FillEditor(bio.map({ it.card }, { s, v -> s.copy(card = v) }), onPickImage)
                if (b.card.type != "none") {
                    StudioSlider("Corners", bio.map({ it.cardCorner }, { s, v -> s.copy(cardCorner = v) }), 0f..40f, default = 18f)
                    StudioSlider("Padding", bio.map({ it.padding }, { s, v -> s.copy(padding = v) }), 0f..32f, default = 12f)
                }
                FieldLabel("Card border")
                BorderEditor(bio.map({ it.cardBorder }, { s, v -> s.copy(cardBorder = v) }), onPickImage, gapLabel = "Gap to the card")
            }
        }
        PlacementSection(which, root, vm)
    }
}

@Composable
private fun BlocksPanel(root: Editor<ProfileDesign>, selected: String?, vm: ProfileStudioViewModel, onPickImage: ((String) -> Unit) -> Unit) {
    var which by remember { mutableStateOf(selected?.takeIf { s -> BLOCK_PIECES.any { it.first == s } } ?: "stats") }
    LaunchedEffect(selected) { if (selected == "stats" || selected == "buttons") which = selected }
    OptionRow(BLOCK_PIECES, which, { which = it; if (it != "tabs") vm.select(it) })
    key(which) {
        when (which) {
            "stats" -> {
                val e: Editor<StatsStyle> = root.map({ it.stats }, { d, v -> d.copy(stats = v) })
                val s = e.value
                StudioSection("Style") {
                    OptionRow(listOf("bar" to "Bar", "chips" to "Chips", "stacked" to "List", "minimal" to "Minimal"), s.style, { v -> e.update { it.copy(style = v) } })
                    ColorField("Numbers", s.ink, { c -> c?.let { col -> e.update { it.copy(ink = col) } } })
                    if (s.style != "minimal") StudioSlider("Corners", e.map({ it.corner }, { st, v -> st.copy(corner = v) }), 0f..40f, default = 14f)
                }
                if (s.style != "minimal") {
                    StudioSection("Fill", collapsible = true, open = true, summary = s.fill.summary()) {
                        FillEditor(e.map({ it.fill }, { st, v -> st.copy(fill = v) }), onPickImage)
                    }
                }
                StudioSection("Border", collapsible = true, summary = s.border.summary()) {
                    BorderEditor(e.map({ it.border }, { st, v -> st.copy(border = v) }), onPickImage, gapLabel = "Gap")
                }
                StudioSection("Show", collapsible = true, summary = listOf(s.showPosts, s.showReviews, s.showFollowers, s.showFollowing).count { it }.let { "$it of 4" }) {
                    ToggleRow("Posts", s.showPosts) { v -> e.update { it.copy(showPosts = v) } }
                    ToggleRow("Reviews", s.showReviews) { v -> e.update { it.copy(showReviews = v) } }
                    ToggleRow("Followers", s.showFollowers) { v -> e.update { it.copy(showFollowers = v) } }
                    ToggleRow("Following", s.showFollowing) { v -> e.update { it.copy(showFollowing = v) } }
                }
                PlacementSection(DesignElement.Stats.id, root, vm)
            }
            "buttons" -> {
                val e: Editor<ButtonsStyle> = root.map({ it.buttons }, { d, v -> d.copy(buttons = v) })
                val b = e.value
                StudioSection("Style") {
                    OptionRow(listOf("pill" to "Pill", "rounded" to "Rounded", "square" to "Square", "outline" to "Outline"), b.style, { v -> e.update { it.copy(style = v) } })
                    if (b.style != "outline") ColorField("Label", b.ink, { c -> c?.let { col -> e.update { it.copy(ink = col) } } })
                }
                StudioSection(if (b.style == "outline") "Outline color" else "Fill", collapsible = true, open = true, summary = b.fill.summary()) {
                    FillEditor(e.map({ it.fill }, { st, v -> st.copy(fill = v) }), onPickImage, allowImage = false)
                }
                if (b.style != "outline") {
                    StudioSection("Border", collapsible = true, summary = b.border.summary()) {
                        BorderEditor(e.map({ it.border }, { st, v -> st.copy(border = v) }), onPickImage, gapLabel = "Gap")
                    }
                }
                PlacementSection(DesignElement.Buttons.id, root, vm)
            }
            else -> {
                val e: Editor<TabsStyle> = root.map({ it.tabs }, { d, v -> d.copy(tabs = v) })
                StudioSection("Posts / Replies tabs") {
                    ColorField("Selected tab", e.value.fill.colors.firstOrNull(), { c -> c?.let { col -> e.update { it.copy(fill = it.fill.copy(type = "solid", colors = listOf(col))) } } })
                    ColorField("Selected tab text", e.value.ink, { c -> c?.let { col -> e.update { it.copy(ink = col) } } })
                    Text("See them under the header in the preview.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StickersPanel(root: Editor<ProfileDesign>, selected: String?, vm: ProfileStudioViewModel, onPickImage: ((String) -> Unit) -> Unit) {
    val d = root.value
    val id = selected?.stickerId()
    val s = d.stickers.firstOrNull { it.id == id }
    // The selected sticker's settings come first: that's what you came here for.
    if (s != null) {
        val e: Editor<Sticker> = root.map({ dd -> dd.stickers.firstOrNull { it.id == s.id } ?: s }, { dd, v -> dd.copy(stickers = dd.stickers.map { if (it.id == s.id) v else it }) })
        key(s.id) {
            StudioSection("This sticker") {
                if (s.kind == "text" || s.kind == "emoji") {
                    var text by remember { mutableStateOf(s.text) }
                    OutlinedTextField(
                        text, { text = it.take(24) }, singleLine = true, label = { Text(if (s.kind == "text") "Word" else "Emoji") },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                        trailingIcon = {
                            if (text != s.text) TextButton(onClick = { e.update { it.copy(text = text.trim()) } }) { Text("Apply") }
                        },
                    )
                }
                StudioSlider("Size", e.map({ it.size }, { st, v -> st.copy(size = v) }), 12f..400f, default = 48f)
                StudioSlider("Turn", e.map({ it.rotation.coerceIn(-180f, 180f) }, { st, v -> st.copy(rotation = v) }), -180f..180f, ::degLabel, default = 0f)
                StudioSlider("Opacity", e.map({ it.opacity }, { st, v -> st.copy(opacity = v) }), 0.1f..1f, ::pct, default = 1f)
                OptionRow(listOf("none" to "Still", "spin" to "Spin", "float" to "Float", "pulse" to "Pulse", "twinkle" to "Twinkle"), s.motion,
                    { m -> e.update { it.copy(motion = m) } }, label = "Motion")
            }
            if (s.kind != "emoji") {
                StudioSection("Color", collapsible = true, open = true, summary = s.fill.summary()) {
                    FillEditor(e.map({ it.fill }, { st, v -> st.copy(fill = v) }), onPickImage, allowImage = false, types = COLOR_FILL_TYPES)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { ActionRow("Duplicate", AppIcons.Copy) { vm.duplicateSticker(s.id) } }
                Box(Modifier.weight(1f)) { ActionRow("Delete", AppIcons.Delete, tint = MaterialTheme.colorScheme.error) { vm.removeSticker(s.id) } }
            }
        }
    }
    StudioSection(if (s == null) "Add a sticker" else "Add another") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            STICKER_KINDS.forEach { (kind, label) ->
                Column(
                    Modifier.width(62.dp).clip(RoundedCornerShape(12.dp)).clickable { vm.addSticker(kind) }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ShapeSwatch(
                        when (kind) { "note", "disc" -> "circle"; else -> kind },
                        false, hex(d.accent, MaterialTheme.colorScheme.primary), Modifier.size(34.dp),
                    )
                    Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
        var emoji by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                emoji, { emoji = it.take(24) }, placeholder = { Text("An emoji or a word") }, singleLine = true,
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
            )
            Text(
                "Add",
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                color = if (emoji.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (emoji.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                    .clickable(enabled = emoji.isNotBlank()) {
                        // Anything that isn't plain letters counts as an emoji sticker.
                        val isWord = emoji.all { it.isLetterOrDigit() || it == ' ' }
                        vm.addSticker(if (isWord) "text" else "emoji", emoji.trim())
                        emoji = ""
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }
        if (s == null && d.stickers.isNotEmpty()) {
            Text("Tap a sticker on your profile to edit it, or find it under Layers.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EffectsPanel(root: Editor<ProfileDesign>, vm: ProfileStudioViewModel) {
    val e: Editor<Effects> = root.map({ it.effects }, { d, v -> d.copy(effects = v) })
    val fx = e.value
    StudioSection("When your profile opens") {
        OptionRow(listOf("none" to "Instant", "fade" to "Fade", "rise" to "Rise", "stagger" to "One by one", "pop" to "Pop", "slide" to "Slide"),
            fx.entrance, { v -> e.update { it.copy(entrance = v) }; vm.replayEntrance() })
        ActionRow("Play it again", AppIcons.Play, onClick = vm::replayEntrance)
    }
    StudioSection("Particles") {
        OptionRow(listOf("none" to "None", "sparkles" to "Sparkles", "notes" to "Notes", "hearts" to "Hearts", "stars" to "Stars",
            "bubbles" to "Bubbles", "confetti" to "Confetti", "snow" to "Snow"), fx.particles, { v -> e.update { it.copy(particles = v) } })
        if (fx.particles != "none") {
            if (fx.particles != "confetti") ColorField("Color", fx.particleColor, { c -> c?.let { col -> e.update { it.copy(particleColor = col) } } })
            StudioSlider("How many", e.map({ it.particleDensity }, { f, v -> f.copy(particleDensity = v) }), 0f..1f, ::pct, default = 0.4f)
        }
    }
    StudioSection("Finish") {
        ToggleRow("Shimmer", fx.shimmer) { v -> e.update { it.copy(shimmer = v) } }
        StudioSlider("Film grain", e.map({ it.grain }, { f, v -> f.copy(grain = v) }), 0f..1f, ::pct, default = 0f)
        StudioSlider("Vignette", e.map({ it.vignette }, { f, v -> f.copy(vignette = v) }), 0f..1f, ::pct, default = 0f)
    }
}

/** Every piece and sticker, top of the stack first: select, show/hide, move up or down. */
@Composable
private fun LayersPanel(root: Editor<ProfileDesign>, selected: String?, vm: ProfileStudioViewModel) {
    val d = root.value
    StudioSection("Header") {
        StudioSlider("Height", root.map({ it.canvasHeight }, { dd, v -> dd.copy(canvasHeight = v) }), 260f..1400f, default = 560f)
        Text("Or drag the bar under the header in the preview.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ActionRow("Put every piece back in place", AppIcons.History, onClick = vm::resetLayout)
    }
    val order = remember(d) { vm.layerOrder(d).reversed() }
    StudioSection("Layers, top to bottom") {
        order.forEachIndexed { i, id ->
            val sticker = id.stickerId()
            val layout = if (sticker == null) d.layout[id] else null
            val on = id == selected
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { vm.select(id) }.padding(start = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LayerGlyph(id, d)
                Text(
                    vm.labelFor(id),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (layout?.visible == false) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 10.dp),
                )
                RoundIconButton(AppIcons.ArrowUpward, onClick = { vm.reorder(id, +1) }, enabled = i > 0, modifier = Modifier.size(40.dp))
                RoundIconButton(AppIcons.ArrowDownward, onClick = { vm.reorder(id, -1) }, enabled = i < order.lastIndex, modifier = Modifier.size(40.dp))
                if (layout != null) {
                    Switch(checked = layout.visible, onCheckedChange = { v -> vm.updateLayout(id) { it.copy(visible = v) } }, modifier = Modifier.padding(start = 4.dp))
                } else if (sticker != null) {
                    RoundIconButton(AppIcons.Delete, onClick = { vm.removeSticker(sticker) }, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(40.dp))
                }
            }
        }
    }
}

/** A tiny hint of what a layer is: its fill, or the sticker's shape. */
@Composable
private fun LayerGlyph(id: String, d: ProfileDesign) {
    val sid = id.stickerId()
    val accent = hex(d.accent, MaterialTheme.colorScheme.primary)
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        if (sid != null) {
            val s = d.stickers.firstOrNull { it.id == sid }
            when (s?.kind) {
                null -> Unit
                "emoji" -> Text(s.text.ifBlank { "✨" }, style = MaterialTheme.typography.titleMedium)
                "text" -> AppIcon(AppIcons.TextFields, size = 20.dp, tint = hex(s.fill.colors.firstOrNull(), accent))
                else -> ShapeSwatch(when (s.kind) { "note", "disc" -> "circle"; else -> s.kind }, false, hex(s.fill.colors.firstOrNull(), accent), Modifier.size(22.dp))
            }
        } else {
            val icon = when (id) {
                DesignElement.Banner.id -> AppIcons.Panorama
                DesignElement.Avatar.id -> AppIcons.AccountCircle
                DesignElement.Buttons.id -> AppIcons.Tune
                DesignElement.Stats.id -> AppIcons.BarChart
                else -> AppIcons.TextFields
            }
            AppIcon(icon, size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
