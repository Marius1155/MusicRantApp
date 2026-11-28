package app.musicrant.feature.profile.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.musicrant.core.platform.FullscreenDialog
import app.musicrant.core.platform.encodeJpeg
import app.musicrant.core.platform.saveToGallery
import app.musicrant.data.profile.FavoriteCategory
import app.musicrant.data.profile.FavoriteItem
import app.musicrant.data.profile.FavoriteKind
import app.musicrant.ui.components.ArtworkImage
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.components.contentIcon
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.blackHanSans
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// The brand gradient (the launch screen's colors) and the ink drawn on it.
private val BrandTeal = Color(0xFF58ACC1)
private val BrandLilac = Color(0xFFDCA5EE)
private val BrandMint = Color(0xFF89D8B0)
private val PosterInk = Color(0xFF14181F)
private val PosterPaper = Color(0xFFF4F2EE)

/** The image is always this many pixels wide, whatever phone made it. */
private const val POSTER_WIDTH_PX = 1080
private val POSTER_WIDTH = 360.dp
private val POSTER_DENSITY = Density(POSTER_WIDTH_PX / 360f, fontScale = 1f)

/**
 * Export one category of your favourites as an image: pick the category and whether the ranks
 * show, see exactly what will be saved, and save it to the photo library.
 */
@Composable
fun FavoritesExportDialog(
    username: String,
    favorites: List<FavoriteCategory>,
    initial: FavoriteKind,
    onDismiss: () -> Unit,
) {
    val categories = remember(favorites) { favorites.filled() }
    if (categories.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    var kindName by remember { mutableStateOf(initial.name) }
    val (kind, items) = categories.firstOrNull { it.first.name == kindName } ?: categories.first()
    var ranked by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()

    FullscreenDialog(onDismissRequest = onDismiss) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { AppIcon(AppIcons.Close) }
                    Text("Share your favorites", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                KindChips(categories.map { it.first }, kind, onSelect = { kindName = it.name; status = null })
                SegmentedPills(
                    options = listOf("Ranked", "Unranked"),
                    selectedIndex = if (ranked) 0 else 1,
                    onSelect = { ranked = it == 0; status = null },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
                Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp), Alignment.TopCenter) {
                    PosterPreview(layer) { FavoritesPoster(username, kind, items, ranked) }
                }
                status?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                Button(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            status = runCatching {
                                val bytes = encodeJpeg(layer.toImageBitmap())
                                if (saveToGallery(bytes, isVideo = false)) "Saved to your photos."
                                else "Couldn't save it. Check the app's photo access in Settings."
                            }.getOrElse { "Couldn't make the image. Try again." }
                            saving = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                ) { Text(if (saving) "Saving…" else "Save image") }
            }
        }
    }
}

/**
 * Lays [poster] out at its real size (1080px wide, the same on every phone), keeps a recording
 * of it in [layer] to save from, and shows it shrunk to the width there is.
 */
@Composable
private fun PosterPreview(layer: GraphicsLayer, poster: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val factor = (constraints.maxWidth.toFloat() / POSTER_WIDTH_PX).coerceAtMost(1f)
        CompositionLocalProvider(LocalDensity provides POSTER_DENSITY) {
            Box(
                Modifier
                    .layout { measurable, _ ->
                        val p = measurable.measure(Constraints.fixedWidth(POSTER_WIDTH_PX))
                        layout((p.width * factor).roundToInt(), (p.height * factor).roundToInt()) {
                            p.placeWithLayer(0, 0) {
                                scaleX = factor
                                scaleY = factor
                                transformOrigin = TransformOrigin(0f, 0f)
                            }
                        }
                    }
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    },
            ) { poster() }
        }
    }
}

/**
 * The image itself: "@name's favorite albums" with their number one beside it, the other nine
 * in a three-wide grid underneath, on the brand gradient, signed with the wordmark.
 */
@Composable
private fun FavoritesPoster(username: String, kind: FavoriteKind, items: List<FavoriteItem>, ranked: Boolean) {
    val gap = 10.dp
    val tile = (POSTER_WIDTH - 20.dp * 2 - gap * 2) / 3
    Column(
        Modifier.width(POSTER_WIDTH)
            .background(Brush.linearGradient(listOf(BrandTeal, BrandLilac, BrandMint), start = Offset.Zero, end = Offset.Infinite))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(end = gap, top = 4.dp)) {
                Text(
                    "@$username's",
                    color = PosterInk.copy(alpha = 0.75f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "favorite\n${kind.noun}",
                    color = PosterInk, fontFamily = blackHanSans(), fontWeight = FontWeight.Normal,
                    fontSize = 27.sp, lineHeight = 31.sp,
                )
            }
            items.firstOrNull()?.let { PosterTile(kind, it, ranked, tile) }
        }
        items.drop(1).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { PosterTile(kind, it, ranked, tile) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("MusicRANT", color = PosterInk, fontFamily = blackHanSans(), fontWeight = FontWeight.Normal, fontSize = 18.sp)
            Spacer(Modifier.weight(1f))
            Text("musicrant.app", color = PosterInk.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PosterTile(kind: FavoriteKind, item: FavoriteItem, ranked: Boolean, size: androidx.compose.ui.unit.Dp) {
    val obj = item.`object`
    Column(Modifier.width(size)) {
        Box {
            // Square for every category (video stills are cropped) so the grid stays even.
            ArtworkImage(
                url = obj.image,
                icon = contentIcon(kind.contentType),
                person = kind == FavoriteKind.Artists,
                modifier = Modifier.size(size).clip(kind.artShape(8)),
            )
            if (ranked) {
                Box(
                    Modifier.padding(5.dp).size(21.dp).clip(CircleShape).background(PosterInk),
                    contentAlignment = Alignment.Center,
                ) { Text("${item.rank}", color = PosterPaper, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Text(
            obj.title,
            color = PosterInk, fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 5.dp),
        )
        Text(
            obj.artists.joinToString { it.name },
            color = PosterInk.copy(alpha = 0.7f), fontSize = 9.sp, lineHeight = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
