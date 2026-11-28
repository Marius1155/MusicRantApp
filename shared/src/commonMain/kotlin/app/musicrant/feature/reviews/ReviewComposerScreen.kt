package app.musicrant.feature.reviews

import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.review.CharLimits
import app.musicrant.ui.components.CharCounter
import app.musicrant.ui.components.ErrorBanner
import app.musicrant.ui.components.PrimaryButton
import app.musicrant.ui.components.StarInput
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.musicrant.data.review.ReviewResponse
import app.musicrant.data.review.SongRankingEntry
import app.musicrant.feature.messaging.dayLabel
import app.musicrant.ui.components.StarRow
import app.musicrant.ui.theme.StarGold
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import kotlin.math.roundToInt

@Composable
fun ReviewComposerScreen(
    title: String,
    viewModel: ReviewComposerViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    LaunchedEffect(ui.done) { if (ui.done) onDone() }
    val scroll = rememberScrollState()
    // The visible part of the scrolling form, in window coordinates: a dragged song near its
    // top or bottom edge scrolls the form.
    var viewport by remember { mutableStateOf<Rect?>(null) }
    val autoScroll = remember(scroll) { RankingAutoScroll(scroll) { viewport } }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) { Text("Cancel") }
                Text(
                    if (ui.isRereview) "Re-review" else "Review",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = viewModel::submit, enabled = ui.canSubmit) {
                    Text("Post", fontWeight = FontWeight.Bold)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .onGloballyPositioned { viewport = it.boundsInWindow() }
                    .verticalScroll(scroll)
                    .imePadding().padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                ui.existing?.review?.let { current ->
                    ExistingReviewNote(current, versions = ui.existing?.versionsCount ?: 1, blocked = ui.blocked)
                }

                ErrorBanner(ui.error)

                ComposerCard {
                    SectionLabel("Your rating")
                    StarInput(value = ui.stars, onValueChange = viewModel::setStars)
                }

                ComposerCard {
                    SectionLabel("Your thoughts")
                    OutlinedTextField(
                        value = ui.title,
                        onValueChange = { if (it.length <= CharLimits.TITLE) viewModel.setTitle(it) },
                        placeholder = { Text("Title (optional)") },
                        singleLine = true,
                        enabled = !ui.submitting,
                        textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = ui.text,
                        onValueChange = viewModel::setText,
                        placeholder = { Text("What did you think? (optional)") },
                        isError = ui.text.length > ui.textLimit,
                        enabled = !ui.submitting,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    )
                    CharCounter(ui.text.length, ui.textLimit, modifier = Modifier.align(Alignment.End))
                }

                if (ui.canRankSongs) ComposerCard { SongRankingSection(ui, viewModel, autoScroll) }
                if (ui.isDeafening) ComposerCard { CategoryRatingsSection(ui, viewModel) }

                PrimaryButton(
                    text = if (ui.isRereview) "Post new review" else "Post review",
                    onClick = viewModel::submit,
                    enabled = ui.canSubmit,
                    loading = ui.submitting,
                )
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun ComposerCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** What a new review does to the current one: replaces it as the current take, or can't (tier). */
@Composable
private fun ExistingReviewNote(current: ReviewResponse, versions: Int, blocked: Boolean) {
    val accent = if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppIcon(AppIcons.History, size = 16.dp, tint = accent)
                Text("Your current review", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = accent)
                Spacer(Modifier.weight(1f))
                current.stars?.let { StarRow(it, color = StarGold, size = 14.dp) }
            }
            Text(
                buildString {
                    append(dayLabel(current.dateCreated))
                    if (versions > 1) append(" · $versions versions")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (blocked) "You can only have one review of this. Delete your current one to write a new review. " +
                    "DEAFENING members can re-review and keep their earlier takes."
                else "Posting makes this your current review. The earlier one stays on your profile's history " +
                    "of this, and anyone opening your review can swipe back through your takes.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** The form's scroll state and visible bounds, for scrolling it while a song is dragged. */
private class RankingAutoScroll(val scroll: ScrollState, val viewport: () -> Rect?)

private val RANK_ROW_HEIGHT = 52.dp
private val RANK_ROW_GAP = 6.dp

@Composable
private fun SongRankingSection(ui: ComposerUiState, viewModel: ReviewComposerViewModel, autoScroll: RankingAutoScroll) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Song ranking", Modifier.weight(1f))
            when {
                ui.rankingLoading -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                ui.ranking == null -> OutlinedButton(onClick = viewModel::addRanking) { Text("Add") }
                else -> TextButton(onClick = viewModel::removeRanking) { Text("Remove") }
            }
        }
        ui.ranking?.let { ranking ->
            Text(
                "Drag the handle (or long-press a song) to move it, or nudge it with the arrows.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ReorderableRanking(ranking, onMove = viewModel::moveRanking, enabled = !ui.submitting, autoScroll = autoScroll)
        }
    }
}

/**
 * The ranking as a drag-and-drop list. Rows are a fixed height and placed absolutely, so each
 * one can animate from its old slot to its new one: a dragged row follows the finger and the
 * rows it passes slide out of its way; an arrow tap swaps two rows the same way.
 */
@Composable
private fun ReorderableRanking(
    ranking: List<SongRankingEntry>,
    onMove: (from: Int, to: Int) -> Unit,
    enabled: Boolean,
    autoScroll: RankingAutoScroll,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val stepPx = with(density) { (RANK_ROW_HEIGHT + RANK_ROW_GAP).toPx() }
    val rowPx = with(density) { RANK_ROW_HEIGHT.toPx() }
    val edgePx = with(density) { 72.dp.toPx() }
    val maxSpeedPx = with(density) { 14.dp.toPx() }  // per frame, at the very edge
    var draggingId by remember { mutableStateOf<Long?>(null) }
    // The dragged row's top within the list; follows the finger (and the auto-scroll).
    var dragY by remember { mutableFloatStateOf(0f) }
    var listTopInWindow by remember { mutableFloatStateOf(0f) }
    val latest by rememberUpdatedState(ranking)
    val move by rememberUpdatedState(onMove)

    fun dragBy(dy: Float) {
        val id = draggingId ?: return
        val maxY = (latest.size - 1) * stepPx
        dragY = (dragY + dy).coerceIn(0f, maxY)
        // Past the halfway mark of a neighbour's slot, take its place.
        val from = latest.indexOfFirst { it.songId == id }
        val to = (dragY / stepPx).roundToInt().coerceIn(0, latest.lastIndex)
        if (from >= 0 && to != from) {
            move(from, to)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // While a row is held near the top or bottom of the visible form, scroll the form, faster
    // the closer it is, and carry the row along so it stays under the finger.
    LaunchedEffect(draggingId) {
        if (draggingId == null) return@LaunchedEffect
        val scroll = autoScroll.scroll
        val startScroll = scroll.value
        val startTop = listTopInWindow
        while (isActive) {
            withFrameNanos { }
            val vp = autoScroll.viewport() ?: continue
            // Measured from the drag's start, so it's exact even before the next layout pass.
            val rowTop = startTop - (scroll.value - startScroll) + dragY
            val rowBottom = rowTop + rowPx
            val speed = when {
                rowTop < vp.top + edgePx -> -maxSpeedPx * ((vp.top + edgePx - rowTop) / edgePx).coerceIn(0f, 1f)
                rowBottom > vp.bottom - edgePx -> maxSpeedPx * ((rowBottom - (vp.bottom - edgePx)) / edgePx).coerceIn(0f, 1f)
                else -> 0f
            }
            if (speed != 0f) {
                val used = scroll.scrollBy(speed)
                if (used != 0f) dragBy(used)
            }
        }
    }

    Box(Modifier.fillMaxWidth().onGloballyPositioned { listTopInWindow = it.positionInWindow().y }.height(RANK_ROW_HEIGHT * ranking.size + RANK_ROW_GAP * (ranking.size - 1).coerceAtLeast(0))) {
        ranking.forEachIndexed { index, entry ->
            key(entry.songId) {
                val scope = rememberCoroutineScope()
                val y = remember { Animatable(index * stepPx) }
                val dragging = draggingId == entry.songId
                // Settle into the current slot whenever it changes (and after a drop).
                LaunchedEffect(index, dragging) {
                    if (!dragging) y.animateTo(index * stepPx, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
                }
                val lift by animateFloatAsState(if (dragging) 1f else 0f, label = "lift")

                fun startDrag() {
                    dragY = y.value
                    draggingId = entry.songId
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                fun endDrag() {
                    // Hand over at the drop point, then settle into the slot.
                    scope.launch { y.snapTo(dragY); draggingId = null }
                }

                val dragModifier = Modifier.pointerInput(entry.songId, enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { startDrag() },
                        onDragEnd = { endDrag() },
                        onDragCancel = { endDrag() },
                        onDrag = { change, amount -> change.consume(); dragBy(amount.y) },
                    )
                }
                val longPressModifier = Modifier.pointerInput(entry.songId, enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startDrag() },
                        onDragEnd = { endDrag() },
                        onDragCancel = { endDrag() },
                        onDrag = { change, amount -> change.consume(); dragBy(amount.y) },
                    )
                }

                RankRow(
                    position = index + 1,
                    title = entry.title,
                    lift = lift,
                    canUp = enabled && index > 0,
                    canDown = enabled && index < ranking.lastIndex,
                    onUp = { move(index, index - 1) },
                    onDown = { move(index, index + 1) },
                    handleModifier = dragModifier,
                    modifier = Modifier
                        .offset { IntOffset(0, (if (dragging) dragY else y.value).roundToInt()) }
                        .zIndex(if (dragging) 1f else 0f)
                        .then(longPressModifier),
                )
            }
        }
    }
}

@Composable
private fun RankRow(
    position: Int,
    title: String,
    lift: Float,
    canUp: Boolean,
    canDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    handleModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val top = position <= 3
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f + 0.4f * lift)),
        shadowElevation = (8 * lift).dp,
        modifier = modifier
            .fillMaxWidth()
            .height(RANK_ROW_HEIGHT)
            .graphicsLayer { scaleX = 1f + 0.02f * lift; scaleY = 1f + 0.02f * lift },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            DragHandle(handleModifier)
            Box(
                Modifier.size(28.dp).clip(CircleShape)
                    .background(if (top) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$position",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (top) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (top) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 10.dp),
            )
            IconButton(onClick = onUp, enabled = canUp, modifier = Modifier.size(36.dp)) { AppIcon(AppIcons.ArrowUp, size = 18.dp) }
            IconButton(onClick = onDown, enabled = canDown, modifier = Modifier.size(36.dp)) { AppIcon(AppIcons.ArrowDown, size = 18.dp) }
        }
    }
}

/** Three short bars: the grip a row is dragged by. */
@Composable
private fun DragHandle(modifier: Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier.size(width = 36.dp, height = RANK_ROW_HEIGHT), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(width = 16.dp, height = 12.dp)) {
            val stroke = 2.dp.toPx()
            for (i in 0..2) {
                val yy = stroke / 2 + i * (size.height - stroke) / 2
                drawLine(color, Offset(0f, yy), Offset(size.width, yy), stroke, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun CategoryRatingsSection(ui: ComposerUiState, viewModel: ReviewComposerViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Category ratings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box {
                OutlinedButton(onClick = viewModel::openTopicMenu, enabled = ui.availableTopics.isNotEmpty()) { Text("+ Add") }
                AppMenu(expanded = ui.topicMenuOpen, onDismiss = viewModel::closeTopicMenu) {
                    ui.availableTopics.forEach { topic ->
                        AppMenuItem(topic.label, icon = AppIcons.Star, onClick = { viewModel.addSubreview(topic) })
                    }
                }
            }
        }
        ui.subreviews.forEachIndexed { i, sr ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(sr.topic.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.removeSubreview(i) }) { AppIcon(AppIcons.Close) }
                }
                StarInput(value = sr.stars, onValueChange = { viewModel.setSubreviewStars(i, it) })
                OutlinedTextField(
                    value = sr.text,
                    onValueChange = { viewModel.setSubreviewText(i, it) },
                    label = { Text("Notes (optional)") },
                    isError = sr.text.length > CharLimits.SUBREVIEW,
                    enabled = !ui.submitting,
                    modifier = Modifier.fillMaxWidth(),
                )
                CharCounter(sr.text.length, CharLimits.SUBREVIEW, modifier = Modifier.align(Alignment.End))
                HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}
