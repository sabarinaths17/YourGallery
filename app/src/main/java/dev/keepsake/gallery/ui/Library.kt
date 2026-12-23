package dev.keepsake.gallery.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.keepsake.gallery.AppState
import dev.keepsake.gallery.data.Media
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(state: AppState, actions: MediaActions, onOpenBin: () -> Unit, onOpen: (List<Media>, Int) -> Unit) {
    var mode by remember { mutableStateOf(2) }
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    var filter by remember { mutableStateOf(0) }
    val media = remember(state.media, filter) {
        if (filter == 0) state.media else state.media.filter { it.isVideo == (filter == 2) }
    }
    // Each filter has its own grid, so nothing of the previous one is carried over.
    val grid = remember(filter) { LazyGridState(media.lastIndex.coerceAtLeast(0)) }
    val scope = rememberCoroutineScope()
    BackHandler(selection != null) { selection = null }

    // Newest at the bottom, like the iPhone library: jump there on load and when the filter changes.
    LaunchedEffect(grid, media.isNotEmpty()) {
        if (media.isNotEmpty()) grid.scrollToItem(media.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        Header("Library", "${media.size} items") {
            if (selection == null) {
                BinButton(onOpenBin)
                ViewButton { mode = 2; GridOptions.menu = GridKind.Photos }
            }
            TextButton(if (selection == null) "Select" else "Cancel") { selection = if (selection == null) emptySet() else null }
        }
        Segmented(listOf("All", "Images", "Videos"), filter, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)) {
            filter = it
            selection = null
        }
        Box(Modifier.weight(1f)) {
            Crossfade(mode, animationSpec = tween(220), label = "mode") { shownMode ->
                if (shownMode == 2) {
                    key(filter) {
                        PhotoGrid(media, { onOpen(media, it) }, Modifier.fillMaxSize(), grid, selection) { selection = it }
                    }
                } else {
                    val format = remember(shownMode) { SimpleDateFormat(if (shownMode == 0) "yyyy" else "MMMM yyyy", Locale.getDefault()) }
                    val groups = remember(media, shownMode) {
                        media.asReversed().groupBy { format.format(Date(it.taken)) }.toList()
                    }
                    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(groups, key = { it.first }) { (title, list) ->
                            Box(
                                Modifier.padding(horizontal = 14.dp).fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(16.dp))
                                    .tap {
                                        val at = media.indexOfFirst { it.id == list.last().id }
                                        mode = 2
                                        scope.launch { grid.scrollToItem(at.coerceAtLeast(0)) }
                                    }
                            ) {
                                Thumb(list[list.size / 2], Modifier.fillMaxSize(), 1080)
                                Label(title, Modifier.padding(14.dp), 24, FontWeight.Bold, Color.White)
                            }
                        }
                    }
                }
            }
            if (selection == null) Segmented(listOf("Years", "Months", "All"), mode, Modifier.align(Alignment.BottomCenter).padding(10.dp)) { mode = it }
        }
        selection?.let { ids ->
            SelectionBar(media.filter { it.id in ids }, false, actions) { selection = null }
        }
    }
}
