package app.musicrant.feature.profile.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.musicrant.data.profile.FavoriteCategory
import app.musicrant.data.profile.FavoriteItem
import app.musicrant.data.profile.FavoriteKind
import app.musicrant.ui.components.ArtworkImage
import app.musicrant.ui.components.contentIcon
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/** The categories a profile actually has favourites in, in display order. */
fun List<FavoriteCategory>.filled(): List<Pair<FavoriteKind, List<FavoriteItem>>> =
    FavoriteKind.entries.mapNotNull { kind ->
        firstOrNull { it.contentType == kind.contentType }?.items?.takeIf { it.isNotEmpty() }?.let { kind to it }
    }

/**
 * The favourites box at the top of a profile: one category at a time, picked from the
 * categories they've filled in, shown as a ranked row. On your own profile it also carries
 * edit and export; with nothing picked yet it's an invitation to start (yours only: the
 * caller doesn't show it on anyone else's empty profile).
 */
@Composable
fun FavoritesCard(
    favorites: List<FavoriteCategory>,
    isSelf: Boolean,
    onOpenObject: (String, Long) -> Unit,
    onEdit: () -> Unit,
    onExport: (FavoriteKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val categories = favorites.filled()
    if (categories.isEmpty()) {
        if (isSelf) EmptyFavorites(onEdit, modifier)
        return
    }
    var picked by rememberSaveable { mutableStateOf(categories.first().first.name) }
    val (kind, items) = categories.firstOrNull { it.first.name == picked } ?: categories.first()

    Column(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(AppIcons.Star, size = 14.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Favorites",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp).weight(1f),
            )
            if (isSelf) {
                AppIcon(
                    AppIcons.Download, size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(CircleShape).clickable { onExport(kind) }.padding(8.dp),
                )
                AppIcon(
                    AppIcons.Edit, size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onEdit).padding(8.dp),
                )
            } else {
                Spacer(Modifier.size(36.dp))
            }
        }
        KindChips(
            kinds = categories.map { it.first },
            selected = kind,
            onSelect = { picked = it.name },
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { "${kind.name}-${it.objectId}" }) { item ->
                FavoriteTile(kind, item) { onOpenObject(kind.contentType, item.objectId) }
            }
        }
    }
}

/** A scrolling row of category pills; the selected one is filled. */
@Composable
fun KindChips(
    kinds: List<FavoriteKind>,
    selected: FavoriteKind,
    onSelect: (FavoriteKind) -> Unit,
    modifier: Modifier = Modifier,
    label: (FavoriteKind) -> String = { it.label },
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        kinds.forEach { kind ->
            val on = kind == selected
            Text(
                label(kind),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                    .clickable { onSelect(kind) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/** The shape a favourite's picture takes: artists are round, like everywhere else in the app. */
fun FavoriteKind.artShape(corner: Int = 10): Shape = if (this == FavoriteKind.Artists) CircleShape else RoundedCornerShape(corner.dp)

@Composable
private fun FavoriteTile(kind: FavoriteKind, item: FavoriteItem, onClick: () -> Unit) {
    val obj = item.`object`
    Column(Modifier.width(if (kind.wide) 168.dp else 108.dp).clickable(onClick = onClick)) {
        Box {
            ArtworkImage(
                url = obj.image,
                icon = contentIcon(kind.contentType),
                person = kind == FavoriteKind.Artists,
                contentDescription = obj.title,
                modifier = Modifier.fillMaxWidth().aspectRatio(if (kind.wide) 16f / 9f else 1f).clip(kind.artShape()),
            )
            Box(
                Modifier.padding(6.dp).size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("${item.rank}", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            obj.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        val by = obj.artists.joinToString { it.name }
        if (by.isNotBlank()) {
            Text(
                by,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyFavorites(onEdit: () -> Unit, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onEdit).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) { AppIcon(AppIcons.Star, size = 20.dp, tint = MaterialTheme.colorScheme.primary) }
        Column(Modifier.weight(1f)) {
            Text("Add your favorites", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Your top 10 artists, albums, songs, videos, covers and events, on your profile.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AppIcon(AppIcons.ChevronRight, size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
