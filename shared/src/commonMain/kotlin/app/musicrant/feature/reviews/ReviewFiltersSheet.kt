package app.musicrant.feature.reviews

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import app.musicrant.data.review.ReviewFilters
import app.musicrant.data.review.SubReviewTopics
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/** "3.5" / "4" — half stars keep their decimal, whole ones drop it. */
internal fun starLabel(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else v.toString()

/** "3.5–5★", "up to 2★", "4★ and up" — a star range as a chip reads it. */
internal fun rangeLabel(lo: Float, hi: Float): String = when {
    lo == hi -> "${starLabel(lo)}★"
    lo <= ReviewFilters.MIN -> "up to ${starLabel(hi)}★"
    hi >= ReviewFilters.MAX -> "${starLabel(lo)}★ and up"
    else -> "${starLabel(lo)}–${starLabel(hi)}★"
}

/**
 * The row under the sort pills: a Filters button (with how many are on) followed by one
 * removable chip per active filter, so what's narrowing the list is always visible.
 */
@Composable
internal fun ActiveFiltersRow(
    filters: ReviewFilters,
    contentType: String,
    onOpen: () -> Unit,
    onChange: (ReviewFilters) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val count = filters.activeCount
        Row(
            Modifier.clip(RoundedCornerShape(50))
                .background(if (count > 0) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                .clickable(onClick = onOpen)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppIcon(AppIcons.Tune, size = 16.dp, tint = if (count > 0) accent else MaterialTheme.colorScheme.onSurface)
            Text(
                "Filters",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (count > 0) accent else MaterialTheme.colorScheme.onSurface,
            )
            if (count > 0) {
                Text(
                    "$count",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.clip(CircleShape).background(accent).padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
        if (filters.starsActive) {
            RemovableChip(rangeLabel(filters.minStars, filters.maxStars)) {
                onChange(filters.copy(minStars = ReviewFilters.MIN, maxStars = ReviewFilters.MAX))
            }
        }
        filters.topics.forEach { topic ->
            val label = SubReviewTopics.label(contentType, topic) +
                if (filters.topicStarsActive) " · ${rangeLabel(filters.topicMinStars, filters.topicMaxStars)}" else ""
            RemovableChip(label) { onChange(filters.copy(topics = filters.topics - topic)) }
        }
        if (filters.followingOnly) RemovableChip("People I follow") { onChange(filters.copy(followingOnly = false)) }
        if (filters.writtenOnly) RemovableChip("Written only") { onChange(filters.copy(writtenOnly = false)) }
    }
}

@Composable
private fun RemovableChip(label: String, onRemove: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.14f))
            .clickable(onClick = onRemove).padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = accent, maxLines = 1)
        AppIcon(AppIcons.Close, size = 14.dp, tint = accent)
    }
}

/**
 * Every filter in one sheet. Changes are drafted here and only applied on "Show reviews", so
 * dragging a slider doesn't fire a request per step.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReviewFiltersSheet(
    initial: ReviewFilters,
    contentType: String,
    onApply: (ReviewFilters) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    val topics = SubReviewTopics.forType(contentType)
    val accent = MaterialTheme.colorScheme.primary

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filter reviews", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { draft = ReviewFilters() }, enabled = draft != ReviewFilters()) {
                    Text("Reset")
                }
            }

            StarRangeSection(
                title = "Rating",
                lo = draft.minStars,
                hi = draft.maxStars,
                onChange = { lo, hi -> draft = draft.copy(minStars = lo, maxStars = hi) },
            )

            if (topics.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel("Categories rated", "Reviews that rated all of the ones you pick.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        topics.forEach { t ->
                            val on = t.key in draft.topics
                            Row(
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(if (on) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                    .clickable {
                                        draft = draft.copy(topics = if (on) draft.topics - t.key else draft.topics + t.key)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (on) AppIcon(AppIcons.Check, size = 14.dp, tint = MaterialTheme.colorScheme.onPrimary)
                                Text(
                                    t.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                if (draft.topics.isNotEmpty()) {
                    StarRangeSection(
                        title = if (draft.topics.size == 1) {
                            "How they rated ${SubReviewTopics.label(contentType, draft.topics.first())}"
                        } else {
                            "How they rated those categories"
                        },
                        lo = draft.topicMinStars,
                        hi = draft.topicMaxStars,
                        onChange = { lo, hi -> draft = draft.copy(topicMinStars = lo, topicMaxStars = hi) },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ToggleRow("Only people I follow", draft.followingOnly) { draft = draft.copy(followingOnly = it) }
                ToggleRow("Only written reviews", draft.writtenOnly) { draft = draft.copy(writtenOnly = it) }
            }

            Button(
                onClick = { onApply(draft) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Show reviews", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun SectionLabel(title: String, hint: String? = null, trailing: String? = null) {
    Row(verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** A 0.5–5 half-star range slider with the current range spelled out beside the title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StarRangeSection(title: String, lo: Float, hi: Float, onChange: (Float, Float) -> Unit) {
    val full = lo <= ReviewFilters.MIN && hi >= ReviewFilters.MAX
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SectionLabel(title, trailing = if (full) "Any" else rangeLabel(lo, hi))
        RangeSlider(
            value = lo..hi,
            onValueChange = { r ->
                // snap to half stars; steps alone leave float noise like 3.4999
                onChange((r.start * 2).roundToHalf(), (r.endInclusive * 2).roundToHalf())
            },
            valueRange = ReviewFilters.MIN..ReviewFilters.MAX,
            steps = 8,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
        Row(Modifier.fillMaxWidth()) {
            listOf("½", "1", "2", "3", "4", "5").forEachIndexed { i, l ->
                if (i > 0) Spacer(Modifier.weight(if (i == 1) 0.5f else 1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(l, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AppIcon(AppIcons.Star, size = 10.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun Float.roundToHalf(): Float = kotlin.math.round(this) / 2f

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
}
