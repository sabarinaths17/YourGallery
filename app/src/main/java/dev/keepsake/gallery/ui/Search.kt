package dev.keepsake.gallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.keepsake.gallery.AppState
import dev.keepsake.gallery.data.Media
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SearchScreen(state: AppState, actions: MediaActions, onOpen: (List<Media>, Int) -> Unit) {
    val p = LocalPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    val format = remember { SimpleDateFormat("d MMMM yyyy EEEE", Locale.getDefault()) }
    val results = remember(query, state.media, state.index) {
        val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) emptyList() else state.media.asReversed().filter { m ->
            val hay = "${m.name} ${m.bucket} ${format.format(Date(m.taken))} ${state.index[m.id]?.text.orEmpty()}".lowercase()
            words.all { it in hay }
        }
    }
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    BackHandler(selection != null) { selection = null }
    Column(Modifier.fillMaxSize()) {
        Header("Search", state.indexing?.let { (done, total) -> "Reading photos: $done of $total" } ?: "") {
            ViewButton { GridOptions.menu = GridKind.Photos }
        }
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.card).padding(10.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Icon(Glyph.Search, color = p.secondary, size = 18.dp)
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Label("Text in photos, album, month, year", color = p.secondary, maxLines = 1)
                BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(p.text, 17.sp), cursorBrush = SolidColor(p.accent))
            }
        }
        if (query.isNotBlank()) Label("${results.size} results", Modifier.padding(16.dp), 13, color = p.secondary)
        PhotoGrid(results, { onOpen(results, it) }, Modifier.weight(1f).fillMaxWidth(), selection = selection) { selection = it }
        selection?.let { ids ->
            Row(Modifier.fillMaxWidth(), Arrangement.Center) { TextButton("Cancel Selection") { selection = null } }
            SelectionBar(results.filter { it.id in ids }, false, actions) { selection = null }
        }
    }
}
