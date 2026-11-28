package app.musicrant.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.ui.components.ColorPicker
import app.musicrant.ui.theme.textOn
import app.musicrant.ui.theme.toHex

private val SLOT_LABELS = mapOf(
    SlotKey.PRIMARY_LIGHT to "Primary · Light mode",
    SlotKey.PRIMARY_DARK to "Primary · Dark mode",
    SlotKey.SECONDARY_LIGHT to "Secondary · Light mode",
    SlotKey.SECONDARY_DARK to "Secondary · Dark mode",
)

@Composable
fun ColorThemeScreen(
    viewModel: ColorThemeViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf<SlotKey?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("‹ Cancel") }
            Text("Theme colors", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Button(onClick = { viewModel.save(onSaved) }, enabled = !ui.saving && !ui.loading) {
                Text(if (ui.saving) "Saving…" else "Save")
            }
        }

        if (ui.loading) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Pick your four background colors. We suggest matching text and star colors for each; tap a color to fine-tune it or override the companions.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Live preview of both modes.
            Text("Preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            ui.slots[SlotKey.PRIMARY_LIGHT]?.let { p ->
                ui.slots[SlotKey.SECONDARY_LIGHT]?.let { s -> PreviewRow("Light", p, s, Color.White) }
            }
            ui.slots[SlotKey.PRIMARY_DARK]?.let { p ->
                ui.slots[SlotKey.SECONDARY_DARK]?.let { s -> PreviewRow("Dark", p, s, Color(0xFF121212)) }
            }

            HorizontalDivider()

            SlotKey.entries.forEach { key ->
                ui.slots[key]?.let { slot ->
                    SlotEditor(
                        label = SLOT_LABELS.getValue(key),
                        slot = slot,
                        swatches = ui.pictureSwatches,
                        expanded = expanded == key,
                        onToggle = { expanded = if (expanded == key) null else key },
                        onBackground = { viewModel.setBackground(key, it) },
                        onTextOverride = { viewModel.setTextOverride(key, it) },
                        onStarOverride = { viewModel.setStarOverride(key, it) },
                    )
                }
            }

            HorizontalDivider()
            OutlinedButton(onClick = viewModel::resetToPicture, modifier = Modifier.fillMaxWidth()) {
                Text("Reset to profile-picture colors")
            }
            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PreviewRow(modeLabel: String, primary: ColorSlot, secondary: ColorSlot, surface: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(surface).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modeLabel, style = MaterialTheme.typography.labelSmall,
            color = if (surface.luminanceIsDark()) Color.White else Color.Black,
            modifier = Modifier.width(40.dp),
        )
        PreviewChip(primary, Modifier.weight(1f))
        PreviewChip(secondary, Modifier.weight(1f))
    }
}

@Composable
private fun PreviewChip(slot: ColorSlot, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).background(slot.bg).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("Aa Review", color = slot.text, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        Text("★ ★ ★ ★ ☆  4.5", color = slot.star, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun SlotEditor(
    label: String,
    slot: ColorSlot,
    swatches: List<Color>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onBackground: (Color) -> Unit,
    onTextOverride: (Color?) -> Unit,
    onStarOverride: (Color?) -> Unit,
) {
    var companion by remember { mutableStateOf(CompanionEdit.NONE) }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(slot.bg)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
            )
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    if (slot.textOverride != null || slot.starOverride != null) "Custom text/star" else "Auto text/star",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(if (expanded) "▲" else "▼", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (expanded) {
            Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Background", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ColorPicker(color = slot.bg, onColorChange = onBackground, swatches = swatches)

                // Companion preview + override controls.
                PreviewChip(slot, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { companion = if (companion == CompanionEdit.TEXT) CompanionEdit.NONE else CompanionEdit.TEXT }) {
                        Text(if (slot.textOverride != null) "Text (custom)" else "Text")
                    }
                    TextButton(onClick = { companion = if (companion == CompanionEdit.STAR) CompanionEdit.NONE else CompanionEdit.STAR }) {
                        Text(if (slot.starOverride != null) "Star (custom)" else "Star")
                    }
                }
                when (companion) {
                    CompanionEdit.TEXT -> {
                        ColorPicker(color = slot.text, onColorChange = onTextOverride)
                        if (slot.textOverride != null) {
                            TextButton(onClick = { onTextOverride(null) }) { Text("Use suggested text (${textOn(slot.bg).toHex()})") }
                        }
                    }
                    CompanionEdit.STAR -> {
                        ColorPicker(color = slot.star, onColorChange = onStarOverride)
                        if (slot.starOverride != null) {
                            TextButton(onClick = { onStarOverride(null) }) { Text("Use suggested star") }
                        }
                    }
                    CompanionEdit.NONE -> {}
                }
            }
        }
        HorizontalDivider()
    }
}

private enum class CompanionEdit { NONE, TEXT, STAR }

private fun Color.luminanceIsDark(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f
