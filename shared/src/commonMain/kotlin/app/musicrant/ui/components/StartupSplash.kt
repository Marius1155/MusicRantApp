package app.musicrant.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.musicrant.ui.theme.blackHanSans
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt

/** The brand colors, as the website hero and the email header use them. */
private val BrandTeal = Color(0xFF58ACC1)
private val BrandLilac = Color(0xFFDCA5EE)
private val BrandMint = Color(0xFF89D8B0)

/**
 * Whether the startup animation already ran in this process. It lives as long as the process,
 * so coming back from the background (or Android recreating the activity) goes straight into the
 * app; only a real cold start — the app was closed or the OS killed it — plays it again.
 */
object StartupSplashGate {
    var played: Boolean = false
}

/**
 * The launch animation, drawn over the app while it loads underneath: a blurred conic gradient
 * in the three brand colors that slowly spins and breathes, "RANT" arriving in the middle, then
 * "Music" unfolding out of its left edge to make "MusicRANT". It then fades up and away.
 */
@Composable
fun StartupSplash(onFinished: () -> Unit) {
    val rantIn = remember { Animatable(0f) }
    val musicIn = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        StartupSplashGate.played = true
        rantIn.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
        delay(120)
        musicIn.animateTo(1f, tween(650, easing = CubicBezierEasing(0.2f, 0.9f, 0.1f, 1f)))
        delay(520)
        exit.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        onFinished()
    }

    val spin = rememberInfiniteTransition(label = "splash")
    val angle by spin.animateFloat(
        0f, 360f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "angle",
    )
    val glow by spin.animateFloat(
        0.06f, 0.16f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow",
    )

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                alpha = 1f - exit.value
                val s = 1f + 0.08f * exit.value
                scaleX = s
                scaleY = s
            }
            .background(BrandTeal)
            // Swallow touches so nothing underneath reacts during the animation.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        contentAlignment = Alignment.Center,
    ) {
        // The spinning conic gradient: a full turn every 1.8s so the motion reads in the couple
        // of seconds it's on screen. Drawn as a circle bigger than the screen's diagonal so its
        // corners never show while it turns, then heavily blurred so the colors melt together.
        Canvas(Modifier.fillMaxSize().blur(140.dp)) {
            val r = hypot(size.width, size.height) * 0.75f
            rotate(angle) {
                drawCircle(
                    brush = Brush.sweepGradient(listOf(BrandTeal, BrandLilac, BrandMint, BrandTeal), center),
                    radius = r,
                    center = center,
                )
            }
        }
        // A faint breathing light behind the word (the gradient "glowing").
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = glow), Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.55f,
                ),
                radius = size.minDimension * 0.55f,
                center = center,
            )
        }

        // Matte off-white (not a bright glowing white), lifted off the colors by a soft dark
        // drop shadow.
        val style = TextStyle(
            // The wordmark font itself (bundled), at its one weight.
            fontFamily = blackHanSans(),
            fontWeight = FontWeight.Normal,
            // Fits "MusicRANT" with room to spare on narrow phones.
            fontSize = 48.sp,
            color = Color(0xFFF4F2EE),
            shadow = Shadow(Color.Black.copy(alpha = 0.32f), Offset(0f, 6f), blurRadius = 18f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer {
                alpha = rantIn.value
                val s = 0.82f + 0.18f * rantIn.value
                scaleX = s
                scaleY = s
            },
        ) {
            // "Music" takes up width as it's revealed, so the Row stays centered and "RANT"
            // glides right to make room while "Music" slides out from behind it.
            val reveal = musicIn.value
            Text(
                "Music",
                style = style,
                maxLines = 1,
                modifier = Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
                        val w = (p.width * reveal).roundToInt()
                        layout(w, p.height) {
                            p.placeWithLayer(w - p.width, 0) { alpha = reveal }
                        }
                    },
            )
            Text("RANT", style = style, maxLines = 1)
        }
    }
}
