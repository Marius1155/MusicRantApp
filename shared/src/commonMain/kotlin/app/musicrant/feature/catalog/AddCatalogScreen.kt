package app.musicrant.feature.catalog

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.core.platform.openUrl
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.Colors12
import app.musicrant.data.catalog.colors
import app.musicrant.data.catalog.toCard
import app.musicrant.data.video.EVENT_TYPES
import app.musicrant.feature.detail.AccentLine
import app.musicrant.feature.detail.DetailHeaderBand
import app.musicrant.feature.detail.EntityTitle
import app.musicrant.feature.detail.FloatingArtwork
import app.musicrant.feature.detail.MetaLine
import app.musicrant.feature.detail.Palette
import app.musicrant.feature.detail.SectionHeader
import app.musicrant.feature.detail.animatedPalette
import app.musicrant.ui.components.CatalogArtwork
import app.musicrant.ui.components.IconText
import app.musicrant.ui.components.contentIcon
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.ResolvedColors
import app.musicrant.ui.theme.resolve
import kotlinx.coroutines.delay

/**
 * Adding a music video or performance from a YouTube link.
 *
 * The whole flow is built as a live rehearsal of the page you're about to create: the same colored
 * band and floating artwork the detail pages use, with the title, credits and meta line filling in
 * as you pick things. It even borrows its colors from the first song's cover (or the first
 * performer), so the entry starts wearing its own palette before it exists.
 */
@Composable
fun AddCatalogScreen(
    viewModel: AddCatalogViewModel,
    onBack: () -> Unit,
    onOpenCreated: (contentType: String, id: Long) -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val palette = previewPalette(ui)

    LaunchedEffect(ui.createdId) {
        ui.createdId?.let { id ->
            onOpenCreated(ui.createdType ?: "music_videos", id)
            viewModel.reset()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                title = when (ui.step) {
                    CatalogStep.CHOOSE -> "Add to the catalog"
                    CatalogStep.URL -> if (ui.isPerformance) "Add a Performance" else "Add a Music Video"
                    CatalogStep.MUSIC_VIDEO -> "Music Video details"
                    CatalogStep.PERFORMANCE -> "Performance details"
                },
                onBack = onBack,
            )
            StepRail(ui.step, palette)

            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                when (ui.step) {
                    CatalogStep.CHOOSE -> ChooseStep(palette, onPick = viewModel::choose)
                    CatalogStep.URL -> UrlStep(ui, palette, viewModel, onOpenCreated)
                    CatalogStep.MUSIC_VIDEO -> MusicVideoForm(ui, palette, viewModel)
                    CatalogStep.PERFORMANCE -> PerformanceForm(ui, palette, viewModel)
                }
                Spacer(Modifier.height(24.dp))
            }

            when (ui.step) {
                CatalogStep.URL -> BottomBar(
                    palette = palette,
                    label = if (ui.resolving) "Checking the link…" else "Continue",
                    enabled = ui.url.isNotBlank() && !ui.resolving,
                    hint = ui.resolveError,
                    hintIsError = true,
                    onClick = viewModel::resolve,
                )
                CatalogStep.MUSIC_VIDEO, CatalogStep.PERFORMANCE -> {
                    var confirm by remember { mutableStateOf(false) }
                    BottomBar(
                        palette = palette,
                        label = when {
                            ui.submitting -> "Adding…"
                            ui.isPerformance -> "Add Performance"
                            else -> "Add Music Video"
                        },
                        enabled = ui.canSubmit && !ui.submitting,
                        hint = ui.submitError ?: ui.hint,
                        hintIsError = ui.submitError != null,
                        onClick = { confirm = true },
                    )
                    ConfirmDialog(
                        show = confirm,
                        title = if (ui.isPerformance) "Add this Performance?" else "Add this Music Video?",
                        body = ui.previewTitle,
                        onConfirm = { confirm = false; viewModel.submit() },
                        onDismiss = { confirm = false },
                    )
                }
                CatalogStep.CHOOSE -> Unit
            }
        }
    }
}

// MARK: chrome

@Composable
private fun TopBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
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
        Spacer(Modifier.size(40.dp))
    }
}

/** Three segments — type, link, details — filling with the accent as you advance. */
@Composable
private fun StepRail(step: CatalogStep, palette: Palette) {
    val index = when (step) {
        CatalogStep.CHOOSE -> 0
        CatalogStep.URL -> 1
        else -> 2
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { i ->
                val filled = i <= index
                val color by animateColorAsState(
                    if (filled) palette.box else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    tween(250),
                    label = "step$i",
                )
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(color))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            listOf("Type", "Link", "Details")[index],
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The pinned action bar: what's missing on the left, the one button that matters on the right. */
@Composable
private fun BottomBar(
    palette: Palette,
    label: String,
    enabled: Boolean,
    hint: String?,
    hintIsError: Boolean,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hintIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Button(
                onClick = onClick,
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.box,
                    contentColor = palette.onBox,
                ),
            ) {
                Text(label, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// MARK: step 1 — type

@Composable
private fun ChooseStep(palette: Palette, onPick: (performance: Boolean) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "What are you adding?",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        TypeTile(
            palette = palette,
            icon = AppIcons.Movie,
            label = "Music Video",
            description = "The official video for a song that's already in the catalog.",
            onClick = { onPick(false) },
        )
        TypeTile(
            palette = palette,
            icon = AppIcons.Mic,
            label = "Performance",
            description = "Artists playing live — a festival set, a TV spot, an award show.",
            onClick = { onPick(true) },
        )
        Text(
            "Both are imported from a YouTube link. We'll pull the title, date and thumbnail; you tell us what's in it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A colored tile with the type's glyph blown up and bleeding off the right edge. */
@Composable
private fun TypeTile(
    palette: Palette,
    icon: ImageVector,
    label: String,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.box)
            .clickable(onClick = onClick),
    ) {
        AppIcon(
            icon,
            tint = palette.onBox.copy(alpha = 0.16f),
            size = 128.dp,
            modifier = Modifier.align(Alignment.CenterEnd).offset(x = 28.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(icon, tint = palette.onBox, size = 26.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.onBox,
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onBox.copy(alpha = 0.8f),
                )
            }
            AppIcon(AppIcons.ChevronRight, tint = palette.onBox, size = 20.dp)
        }
    }
}

// MARK: step 2 — link

@Composable
private fun UrlStep(
    ui: AddCatalogUiState,
    palette: Palette,
    vm: AddCatalogViewModel,
    onOpenCreated: (String, Long) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val resolved = ui.resolved
    val existing = resolved?.takeIf { it.existingType != null }

    // Before a link resolves the stage is empty: the band with a dashed slot where the video goes.
    DetailHeaderBand(palette, height = { it.wideHeight }) { sizes ->
        if (resolved != null) {
            FloatingArtwork(
                imageUrl = resolved.thumbnailUrl,
                width = sizes.wideWidth,
                height = sizes.wideHeight,
                palette = palette,
                placeholderIcon = AppIcons.Movie,
            )
        } else {
            Box(
                Modifier.width(sizes.wideWidth).height(sizes.wideHeight)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.35f))
                    .dashedBorder(palette.onBox.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (ui.resolving) {
                    CircularProgressIndicator(color = palette.onBox, strokeWidth = 2.dp)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(AppIcons.Play, tint = palette.onBox.copy(alpha = 0.8f), size = 30.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Your video goes here",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.onBox.copy(alpha = 0.8f),
                        )
                    }
                }
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = ui.url,
            onValueChange = vm::onUrlChange,
            label = { Text("YouTube link") },
            placeholder = { Text("https://youtu.be/…") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            trailingIcon = {
                TextButton(onClick = {
                    clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let(vm::onUrlChange)
                }) {
                    Text("Paste", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Watch, share and Shorts links all work. We check it against the catalog first so nothing gets added twice.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (existing != null) {
            val ct = if (existing.existingType == "performance") "performance_videos" else "music_videos"
            val label = if (existing.existingType == "performance") "Performance" else "Music Video"
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(palette.box).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Already in the catalog",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.onBox,
                )
                Text(
                    "\"${existing.title}\" is here as a $label.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBox.copy(alpha = 0.85f),
                )
                Button(
                    onClick = { existing.existingId?.let { onOpenCreated(ct, it) } },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.onBox,
                        contentColor = palette.box,
                    ),
                ) {
                    Text("Open it", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// MARK: step 3 — details

@Composable
private fun MusicVideoForm(ui: AddCatalogUiState, palette: Palette, vm: AddCatalogViewModel) {
    var picker by remember { mutableStateOf(false) }

    PreviewHeader(ui, palette)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionHeader("Songs", null)
        PickedList(ui.songs.map { it.toCard() }, vm::removeSong)
        AddRow("Add song", palette) { picker = true }

        if (ui.titleEditable) {
            SectionHeader("Title", null)
            FieldColumn {
                OutlinedTextField(
                    value = ui.title,
                    onValueChange = vm::onTitleChange,
                    label = { Text("Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Hint("Several songs, so pick the title this video goes by.")
            }
        }

        SourceStrip(ui, palette)
    }

    if (picker) SearchPickerSheet(
        title = "Add a song",
        search = vm::searchSongs,
        card = { it.toCard() },
        accent = palette.accent,
        selectedIds = ui.songs.map { it.id }.toSet(),
        keepOpen = true,
        onPick = vm::addSong,
        onDismiss = { picker = false },
    )
}

@Composable
private fun PerformanceForm(ui: AddCatalogUiState, palette: Palette, vm: AddCatalogViewModel) {
    var songPicker by remember { mutableStateOf(false) }
    var artistPicker by remember { mutableStateOf(false) }
    var eventPicker by remember { mutableStateOf(false) }
    var seriesPicker by remember { mutableStateOf(false) }

    PreviewHeader(ui, palette)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionHeader("Performers", null)
        PickedList(ui.artists.map { it.toCard() }, vm::removeArtist)
        AddRow("Add performer", palette) { artistPicker = true }

        SectionHeader("Songs", null)
        PickedList(ui.songs.map { it.toCard() }, vm::removeSong)
        AddRow("Add song", palette) { songPicker = true }

        SectionHeader("Event", null)
        FieldColumn {
            Hint("Optional. Linking an event puts this performance alongside the others from the same night.")
            ModeRow(ui.eventMode, palette, onSet = vm::setEventMode, createLabel = "New event")
        }
        when (ui.eventMode) {
            LinkMode.SELECT -> {
                val event = ui.selectedEvent
                if (event == null) {
                    AddRow("Choose event", palette) { eventPicker = true }
                } else {
                    PickedList(listOf(event.toCard())) { vm.clearEvent() }
                }
            }
            LinkMode.CREATE -> {
                FieldColumn {
                    OutlinedTextField(
                        ui.eventName, vm::onEventNameChange,
                        label = { Text("Event name") }, singleLine = true,
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        ui.eventDate, vm::onEventDateChange,
                        label = { Text("Date") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true,
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        ui.eventLocation, vm::onEventLocationChange,
                        label = { Text("Location (optional)") }, singleLine = true,
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                    )
                    TypeDropdown(ui.eventType, palette, vm::onEventTypeChange)
                }

                SectionHeader("Series", null)
                FieldColumn {
                    Hint("Optional. A tour or an annual show the event belongs to.")
                    ModeRow(ui.seriesMode, palette, onSet = vm::setSeriesMode, createLabel = "New series")
                }
                when (ui.seriesMode) {
                    LinkMode.SELECT -> {
                        val series = ui.selectedSeries
                        if (series == null) {
                            AddRow("Choose series", palette) { seriesPicker = true }
                        } else {
                            PickedList(listOf(series.toCard())) { vm.clearSeries() }
                        }
                    }
                    LinkMode.CREATE -> FieldColumn {
                        OutlinedTextField(
                            ui.seriesName, vm::onSeriesNameChange,
                            label = { Text("Series name") }, singleLine = true,
                            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                        )
                        Hint("The series takes the same type as the event above.")
                    }
                    LinkMode.NONE -> Unit
                }
            }
            LinkMode.NONE -> Unit
        }

        SourceStrip(ui, palette)
    }

    if (songPicker) SearchPickerSheet(
        "Add a song", vm::searchSongs, { it.toCard() }, palette.accent,
        selectedIds = ui.songs.map { it.id }.toSet(), keepOpen = true,
        onPick = vm::addSong, onDismiss = { songPicker = false },
    )
    if (artistPicker) SearchPickerSheet(
        "Add a performer", vm::searchArtists, { it.toCard() }, palette.accent,
        selectedIds = ui.artists.map { it.id }.toSet(), keepOpen = true,
        onPick = vm::addArtist, onDismiss = { artistPicker = false },
    )
    if (eventPicker) SearchPickerSheet(
        "Choose an event", vm::searchEvents, { it.toCard() }, palette.accent,
        onPick = { vm.selectEvent(it); eventPicker = false }, onDismiss = { eventPicker = false },
    )
    if (seriesPicker) SearchPickerSheet(
        "Choose a series", vm::searchEventSeries, { it.toCard() }, palette.accent,
        onPick = { vm.selectSeries(it); seriesPicker = false }, onDismiss = { seriesPicker = false },
    )
}

/**
 * The heart of the revamp: the detail page this import will become, drawn with the real chrome and
 * updating live. Empty slots read as prompts rather than blanks.
 */
@Composable
private fun PreviewHeader(ui: AddCatalogUiState, palette: Palette) {
    val r = ui.resolved ?: return
    DetailHeaderBand(palette, height = { it.wideHeight }) { sizes ->
        FloatingArtwork(
            imageUrl = r.thumbnailUrl,
            width = sizes.wideWidth,
            height = sizes.wideHeight,
            palette = palette,
            placeholderIcon = AppIcons.Movie,
        )
    }
    val title = ui.previewTitle.ifBlank {
        if (ui.isPerformance) "Pick performers and songs" else "Pick the song"
    }
    EntityTitle(if (ui.isPerformance) AppIcons.Mic else AppIcons.Movie, title)

    val credits = if (ui.isPerformance) {
        joinNames(ui.artists.map { it.name })
    } else {
        joinNames(ui.songs.flatMap { s -> s.artists.map { it.name } }.filter { it.isNotBlank() }.distinct())
    }
    AccentLine(credits, palette)

    MetaLine(
        listOfNotNull(
            if (ui.isPerformance) "Performance" else "Music Video",
            formatDate(r.releaseDate).ifBlank { null },
            formatDuration(r.durationMs).ifBlank { null },
            ui.eventLabel,
        ),
    )
}

/** Provenance, kept small: what this entry is built from, tapping through to the original video. */
@Composable
private fun SourceStrip(ui: AddCatalogUiState, palette: Palette) {
    val r = ui.resolved ?: return
    Column(Modifier.fillMaxWidth()) {
        SectionHeader("Source YouTube Video", null)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                .clickable { openUrl(r.youtubeUrl) }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(AppIcons.Play, tint = palette.accent, size = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    r.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(r.channelName.takeIf { it.isNotBlank() }, r.viewCount?.let { "${compactCount(it)} views" })
                        .joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppIcon(AppIcons.ChevronRight, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 16.dp)
        }
    }
}

// MARK: pieces

@Composable
private fun FieldColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun Hint(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** What you've picked, as the same artwork rows the catalog uses, each with a remove button. */
@Composable
private fun PickedList(cards: List<CardData>, onRemove: (Long) -> Unit) {
    if (cards.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cards.forEachIndexed { index, card ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (cards.size > 1) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(16.dp),
                        textAlign = TextAlign.Center,
                    )
                }
                CatalogArtwork(card, modifier = Modifier.size(48.dp))
                Column(Modifier.weight(1f)) {
                    IconText(
                        icon = contentIcon(card.contentType),
                        text = card.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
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
                Box(
                    Modifier.clip(CircleShape).clickable { onRemove(card.id) }.padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(AppIcons.Close, size = 18.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The empty slot you tap to pick something — a dashed outline in the accent. */
@Composable
private fun AddRow(label: String, palette: Palette, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .dashedBorder(palette.accent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        AppIcon(AppIcons.Add, size = 18.dp, tint = palette.accent)
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = palette.accent,
        )
    }
}

@Composable
private fun ModeRow(mode: LinkMode, palette: Palette, onSet: (LinkMode) -> Unit, createLabel: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ModeChip("None", mode == LinkMode.NONE, palette) { onSet(LinkMode.NONE) }
        ModeChip("Existing", mode == LinkMode.SELECT, palette) { onSet(LinkMode.SELECT) }
        ModeChip(createLabel, mode == LinkMode.CREATE, palette) { onSet(LinkMode.CREATE) }
    }
}

@Composable
private fun ModeChip(text: String, selected: Boolean, palette: Palette, onClick: () -> Unit) {
    val bg by animateColorAsState(
        if (selected) palette.box else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
        tween(200),
        label = "chipBg",
    )
    val fg = if (selected) palette.onBox else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text,
        color = fg,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(bg).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun TypeDropdown(selected: String, palette: Palette, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = EVENT_TYPES.firstOrNull { it.first == selected }?.second ?: "Type"
    Box {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                .clickable { open = true }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Type", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = palette.accent)
            Spacer(Modifier.width(6.dp))
            AppIcon(AppIcons.ArrowDown, size = 16.dp, tint = palette.accent)
        }
        AppMenu(expanded = open, onDismiss = { open = false }) {
            EVENT_TYPES.forEach { (value, name) ->
                AppMenuItem(
                    name,
                    icon = AppIcons.Calendar,
                    trailing = if (value == selected) ({ AppIcon(AppIcons.Check, size = 16.dp, tint = MaterialTheme.colorScheme.primary) }) else null,
                    onClick = { onSelect(value); open = false },
                )
            }
        }
    }
}

@Composable
private fun ConfirmDialog(
    show: Boolean,
    title: String,
    body: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!show) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("It'll be added to the catalog as:", style = MaterialTheme.typography.bodySmall)
                Text(body, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Search sheet for songs, artists, events and series. Results are artwork rows so you see what
 * you're picking; [keepOpen] keeps multi-pick lists open, ticking off what's already in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SearchPickerSheet(
    title: String,
    search: suspend (String) -> List<T>,
    card: (T) -> CardData,
    accent: Color,
    selectedIds: Set<Long> = emptySet(),
    keepOpen: Boolean = false,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<T>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        if (query.isBlank()) { results = emptyList(); loading = false; return@LaunchedEffect }
        loading = true
        delay(300)
        results = runCatching { search(query) }.getOrDefault(emptyList())
        loading = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (keepOpen) {
                    TextButton(onClick = onDismiss) {
                        Text("Done", color = accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search the catalog") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            when {
                loading -> Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator(strokeWidth = 2.dp, color = accent) }
                query.isBlank() -> Hint("Start typing to find what to link.")
                results.isEmpty() -> Hint("Nothing found for \"$query\".")
            }
            LazyColumn {
                items(results) { item ->
                    val c = card(item)
                    val picked = c.id in selectedIds
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { onPick(item); if (!keepOpen) onDismiss() }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CatalogArtwork(c, modifier = Modifier.size(48.dp))
                        Column(Modifier.weight(1f)) {
                            IconText(
                                icon = contentIcon(c.contentType),
                                text = c.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                c.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (picked) AppIcon(AppIcons.Check, size = 20.dp, tint = accent)
                    }
                }
            }
        }
    }
}

// MARK: color + drawing helpers

/**
 * The palette the whole flow wears: the first picked song's cover (or the first performer) so the
 * entry previews in its own colors, falling back to the app's live accent until something's picked.
 */
@Composable
private fun previewPalette(ui: AddCatalogUiState): Palette {
    val dark = LocalIsDark.current
    val songColors: Colors12? = ui.songs.firstNotNullOfOrNull { it.cover }?.colors()
    val artistColors: Colors12? = ui.artists.firstOrNull()?.colors()
    val source = if (ui.isPerformance) artistColors ?: songColors else songColors ?: artistColors
    val fallback = ResolvedColors(
        primary = MaterialTheme.colorScheme.primary,
        onPrimary = MaterialTheme.colorScheme.onPrimary,
        primaryStar = MaterialTheme.colorScheme.onPrimary,
        secondary = MaterialTheme.colorScheme.primary,
        secondaryStar = MaterialTheme.colorScheme.primary,
    )
    return animatedPalette(source?.resolve(dark) ?: fallback)
}

/** A dashed rounded outline — the "nothing here yet, tap me" affordance. */
private fun Modifier.dashedBorder(color: Color, shape: RoundedCornerShape) = drawBehind {
    val radius = shape.topStart.toPx(Size(size.width, size.height), this)
    drawRoundRect(
        color = color,
        cornerRadius = CornerRadius(radius, radius),
        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))),
    )
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "2024-01-05" -> "5 Jan 2024"; anything unexpected is passed through. */
private fun formatDate(iso: String): String {
    val parts = iso.split("-")
    if (parts.size != 3) return iso
    val month = parts[1].toIntOrNull()?.let { MONTHS.getOrNull(it - 1) } ?: return iso
    val day = parts[2].toIntOrNull() ?: return iso
    return "$day $month ${parts[0]}"
}

private fun formatDuration(millis: Int): String {
    if (millis <= 0) return ""
    val total = millis / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
    else "$m:${s.toString().padStart(2, '0')}"
}

/** 1234567 -> "1.2M". One decimal only below 10 of a unit, like YouTube shows it. */
private fun compactCount(n: Long): String {
    fun scaled(unit: Long, suffix: String): String {
        val whole = n / unit
        val tenth = (n % unit) * 10 / unit
        return if (whole < 10 && tenth > 0) "$whole.$tenth$suffix" else "$whole$suffix"
    }
    return when {
        n >= 1_000_000_000 -> scaled(1_000_000_000, "B")
        n >= 1_000_000 -> scaled(1_000_000, "M")
        n >= 1_000 -> scaled(1_000, "K")
        else -> n.toString()
    }
}
