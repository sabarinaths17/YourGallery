package dev.keepsake.gallery.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dev.keepsake.gallery.AppState
import dev.keepsake.gallery.data.Media

private class Utility(val glyph: Glyph, val name: String, val items: () -> List<Media>, val isTrash: Boolean = false)

@Composable
fun AlbumsScreen(state: AppState, onOpen: (Collection) -> Unit) {
    val p = LocalPalette.current
    val media = state.media
    // All images and all videos come first, then one album per folder.
    val albums = remember(media) {
        val everything = listOf<Pair<String, (Media) -> Boolean>>("All Images" to { !it.isVideo }, "All Videos" to { it.isVideo })
        val folders = media.asReversed().groupBy { it.bucket }.toList().sortedByDescending { it.second.size }
            .map { (name, _) -> name to { m: Media -> m.bucket == name } }
        (everything + folders).map { (name, matches) -> Triple(name, matches, media.filter(matches)) }
    }
    val utilities = listOf(
        Utility(Glyph.Heart, "Favorites", { state.media.filter { it.id in state.favorites } }),
        Utility(Glyph.Library, "Screenshots", { state.media.filter { it.path.contains("screenshot", true) || it.bucket.contains("screenshot", true) } }),
        Utility(Glyph.Sticker, "Photos with People", { state.media.filter { (state.index[it.id]?.faces ?: 0) > 0 } }),
        Utility(Glyph.TextScan, "Photos with Text", { state.media.filter { (state.index[it.id]?.text?.length ?: 0) > 20 } }),
        Utility(Glyph.Trash, "Recently Deleted", { state.trash }, isTrash = true),
    )

    Column(Modifier.fillMaxSize()) {
        Header("Albums") {
            BinButton { onOpen(Collection("Recently Deleted", { state.trash }, true)) }
            ViewButton { GridOptions.menu = GridKind.Albums }
        }
        LazyVerticalGrid(
            GridCells.Fixed(GridOptions.albumColumns), Modifier.fillMaxSize().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(albums, key = { i, album -> "$i:${album.first}" }) { _, (name, matches, list) ->
                Column(Modifier.tap { onOpen(Collection(name, { state.media.filter(matches) })) }) {
                    val cover = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                    if (list.isEmpty()) Box(cover.background(p.card)) else Thumb(list.last(), cover, 540)
                    Label(name, size = 15, maxLines = 1)
                    Label("${list.size}", size = 15, color = p.secondary)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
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
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    BackHandler(selection != null) { selection = null }
    Column(Modifier.fillMaxSize()) {
        val note = if (collection.isTrash) "  ·  kept until you empty the bin" else ""
        Header(collection.title, "${items.size} ${if (items.size == 1) "item" else "items"}$note", onBack) {
            if (selection != null) TextButton("Select All") { selection = items.mapTo(HashSet()) { it.id } }
            else if (collection.isTrash && items.isNotEmpty()) {
                TextButton("Empty Bin", color = Color(0xFFFF3B30)) { actions.deleteForever(items) {} }
            }
            if (items.isNotEmpty() && selection == null) ViewButton { GridOptions.menu = GridKind.Photos }
            if (items.isNotEmpty()) TextButton(if (selection == null) "Select" else "Cancel") {
                selection = if (selection == null) emptySet() else null
            }
        }
        // Albums open at the newest, at the bottom; the bin at what was binned last, at the top.
        val grid = rememberLazyGridState(if (collection.isTrash) 0 else items.lastIndex.coerceAtLeast(0))
        PhotoGrid(items, { onOpen(items, it) }, Modifier.weight(1f).fillMaxWidth(), grid, selection) { selection = it }
        selection?.let { ids ->
            SelectionBar(items.filter { it.id in ids }, collection.isTrash, actions) { selection = null }
        }
    }
}
