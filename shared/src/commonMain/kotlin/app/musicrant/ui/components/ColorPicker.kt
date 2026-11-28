package app.musicrant.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.musicrant.ui.theme.hexToColorOrNull
import app.musicrant.ui.theme.hsvToColor
import app.musicrant.ui.theme.toHex
import app.musicrant.ui.theme.toHsv

private val HUE_STOPS = listOf(
    Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red,
)

/**
 * A compact HSV color picker: a saturation/value square, a hue slider, a hex field, and optional
 * suggested swatches. Reports every change through [onColorChange].
 */
@Composable
fun ColorPicker(
    color: Color,
    onColorChange: (Color) -> Unit,
    modifier: Modifier = Modifier,
    swatches: List<Color> = emptyList(),
) {
    var hue by remember { mutableStateOf(color.toHsv().first) }
    var sat by remember { mutableStateOf(color.toHsv().second) }
    var value by remember { mutableStateOf(color.toHsv().third) }
    var hexText by remember { mutableStateOf(color.toHex()) }

    // Re-sync from the outside when the color changes externally (reset / swatch picked
    // elsewhere), but don't fight the user's own drag (which already produced this color).
    LaunchedEffect(color) {
        if (color.toHex() != hsvToColor(hue, sat, value).toHex()) {
            val (h, s, v) = color.toHsv()
            hue = h; sat = s; value = v
            hexText = color.toHex()
        }
    }

    fun emit() {
        val c = hsvToColor(hue, sat, value)
        hexText = c.toHex()
        onColorChange(c)
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Saturation (x) / value (y) square, thumb drawn in-canvas.
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(10.dp))
                .pointerInput(Unit) {
                    detectTapGestures { o -> setSv(o, size.width, size.height, { sat = it }, { value = it }); emit() }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ -> setSv(change.position, size.width, size.height, { sat = it }, { value = it }); emit() }
                },
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, hsvToColor(hue, 1f, 1f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val cx = sat * size.width
            val cy = (1f - value) * size.height
            drawCircle(Color.White, radius = 8f, center = Offset(cx, cy), style = Stroke(width = 3f))
            drawCircle(Color.Black, radius = 11f, center = Offset(cx, cy), style = Stroke(width = 1f))
        }

        // Hue slider, thumb drawn in-canvas.
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures { o -> if (size.width > 0) { hue = (o.x / size.width).coerceIn(0f, 1f) * 360f; emit() } }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ -> if (size.width > 0) { hue = (change.position.x / size.width).coerceIn(0f, 1f) * 360f; emit() } }
                },
        ) {
            drawRect(Brush.horizontalGradient(HUE_STOPS))
            val x = (hue / 360f) * size.width
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4f)
            drawLine(Color.Black, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                    .background(hsvToColor(hue, sat, value))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
            )
            OutlinedTextField(
                value = hexText,
                onValueChange = { raw ->
                    hexText = raw
                    hexToColorOrNull(raw)?.let {
                        val (h, s, v) = it.toHsv()
                        hue = h; sat = s; value = v
                        onColorChange(it)
                    }
                },
                label = { Text("Hex") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }

        if (swatches.isNotEmpty()) {
            Text("Suggested", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                swatches.forEach { sw ->
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(sw)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .pointerInput(sw) {
                                detectTapGestures {
                                    val (h, s, v) = sw.toHsv()
                                    hue = h; sat = s; value = v
                                    onColorChange(sw)
                                }
                            },
                    )
                }
            }
        }
    }
}

private inline fun setSv(o: Offset, w: Int, h: Int, setSat: (Float) -> Unit, setVal: (Float) -> Unit) {
    if (w > 0 && h > 0) {
        setSat((o.x / w).coerceIn(0f, 1f))
        setVal(1f - (o.y / h).coerceIn(0f, 1f))
    }
}
