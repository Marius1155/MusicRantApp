package app.musicrant.feature.detail

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.musicrant.ui.components.StarRow
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/**
 * The old app's RatingsChartView: ten bars (0.5★..5★) whose overall height tracks how much the
 * ratings agree — a landslide draws a tall chart, an even split a squat one. Touching a bar dims
 * the others and reveals its count above and its star value below.
 */
@Composable
fun RatingsChart(
    counts: List<Int>,
    barColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 120.dp,
    minBarHeight: Dp = 3.dp,
) {
    val total = counts.sum()
    val maxCount = counts.maxOrNull() ?: 0
    var selected by remember { mutableStateOf<Int?>(null) }

    // Height by dominance of the tallest bar, exactly like the Swift version.
    val targetHeight = if (total > 0) {
        (maxHeight * (maxCount.toFloat() / total)).coerceAtLeast(minBarHeight + 10.dp)
    } else {
        minBarHeight
    }
    val chartHeight by animateDpAsState(
        targetHeight,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "chartHeight",
    )

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Upper label: the selected bar's count, centered over it.
        Row(Modifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(10) { i ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (selected == i) {
                        Text(
                            abbreviatedCount(counts.getOrElse(i) { 0 }),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                        )
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().height(chartHeight)) {
            val barSlot = maxWidth / 10
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight)
                    .pointerInput(counts) {
                        val slotPx = size.width / 10f
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitPointerEvent()
                                val change = down.changes.firstOrNull()
                                if (change != null && change.pressed) {
                                    selected = (change.position.x / slotPx).toInt().coerceIn(0, 9)
                                } else if (change != null) {
                                    selected = null
                                }
                            }
                        }
                    },
                verticalAlignment = Alignment.Bottom,
            ) {
                repeat(10) { i ->
                    val count = counts.getOrElse(i) { 0 }
                    val ratio = if (maxCount > 0) count.toFloat() / maxCount else 0f
                    val barHeight = (chartHeight * ratio).coerceAtLeast(minBarHeight)
                    val dimmed = selected != null && selected != i
                    Box(
                        modifier = Modifier
                            .width(barSlot)
                            .padding(horizontal = 2.dp)
                            .height(barHeight)
                            .alpha(if (dimmed) 0.3f else 1f)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(barColor),
                    )
                }
            }
        }

        // Lower label: the selected bar's star value, or the 0.5 / 5.0 end posts.
        Row(Modifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(10) { i ->
                val show = when (selected) {
                    null -> i == 0 || i == 9
                    else -> selected == i
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (show) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                formatStars((i + 1) * 0.5),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected == i) FontWeight.Bold else FontWeight.Normal,
                                color = textColor,
                                textAlign = TextAlign.Center,
                            )
                            AppIcon(AppIcons.Star, tint = barColor, size = 11.dp)
                        }
                    }
                }
            }
        }
    }
}

/** Kept next to the chart so callers can show "★ 4.5" with the same star tint. */
@Composable
fun StarAverageRow(average: Double, starColor: Color, textColor: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StarRow(average, color = starColor)
        Text(
            formatStars(average),
            color = textColor,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}
