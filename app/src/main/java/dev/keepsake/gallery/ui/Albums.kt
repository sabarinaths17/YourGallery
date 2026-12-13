package dev.keepsake.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.keepsake.gallery.AppState
import dev.keepsake.gallery.data.Media

private class Utility(val glyph: Glyph, val name: String, val items: () -> List<Media>, val isTrash: Boolean = false)

@Composable
fun AlbumsScreen(state: AppState, onOpen: (Collection) -> Unit) {
    val p = LocalPalette.current
    val media = state.media
    val albums = remember(media) {
        media.asReversed().groupBy { it.bucket }.toList().sortedByDescending { it.second.size }
    }
    val utilities = listOf(
        Utility(Glyph.Heart, "Favorites", { state.media.filter { it.id in state.favorites } }),
        Utility(Glyph.Play, "Videos", { state.media.filter { it.isVideo } }),
        Utility(Glyph.Library, "Screenshots", { state.media.filter { it.path.contains("screenshot", true) || it.bucket.contains("screenshot", true) } }),
        Utility(Glyph.Sticker, "Photos with People", { state.media.filter { (state.index[it.id]?.faces ?: 0) > 0 } }),
        Utility(Glyph.TextScan, "Photos with Text", { state.media.filter { (state.index[it.id]?.text?.length ?: 0) > 20 } }),
        Utility(Glyph.Trash, "Recently Deleted", { state.trash }, isTrash = true),
    )

    Column(Modifier.fillMaxSize()) {
        Header("Albums")
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.fillMaxSize().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(albums, key = { it.first }) { (name, list) ->
                Column(Modifier.tap { onOpen(Collection(name, { state.media.filter { it.bucket == name } })) }) {
                    Thumb(list.first(), Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)), 540)
                    Label(name, size = 15, maxLines = 1)
                    Label("${list.size}", size = 15, color = p.secondary)
                }
            }
            item(span = { GridItemSpan(2) }) {
                Column {
                    Label("Utilities", size = 22, weight = FontWeight.Bold)
                    utilities.forEach { u ->
                        Row(
                            Modifier.fillMaxWidth().tap { onOpen(Collection(u.name, u.items, u.isTrash)) }.padding(vertical = 13.dp),
                            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                        ) {
                            Icon(u.glyph)
                            Label(u.name, Modifier.weight(1f), 20, color = p.accent)
                            Label("${u.items().size}", color = p.secondary)
                            Icon(Glyph.Chevron, color = p.secondary, size = 14.dp)
                        }
                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(p.separator))
                    }
                }
            }
        }
    }
}

@Composable
fun CollectionScreen(collection: Collection, actions: MediaActions, onBack: () -> Unit, onOpen: (List<Media>, Int) -> Unit) {
    val items = collection.items()
    Column(Modifier.fillMaxSize()) {
        Header(collection.title, "${items.size} items", onBack) {
            if (collection.isTrash && items.isNotEmpty()) TextButton("Restore All") { actions.restore(items) }
        }
        PhotoGrid(items, { onOpen(items, it) }, Modifier.fillMaxSize())
    }
}
