package dev.keepsake.gallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import java.util.Calendar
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
    var type by rememberSaveable { mutableStateOf(0) }
    var onlyFav by rememberSaveable { mutableStateOf(false) }
    var onlyText by rememberSaveable { mutableStateOf(false) }
    var onlyPeople by rememberSaveable { mutableStateOf(false) }
    var year by rememberSaveable { mutableStateOf(0) }
    var album by rememberSaveable { mutableStateOf("") }
    val years = remember(state.media) {
        val cal = Calendar.getInstance()
        state.media.map { cal.timeInMillis = it.taken; cal.get(Calendar.YEAR) }.distinct().sortedDescending()
    }
    val albums = remember(state.media) { state.media.map { it.bucket }.filter { it.isNotBlank() }.distinct().sorted() }
    val filtering = type != 0 || onlyFav || onlyText || onlyPeople || year != 0 || album.isNotEmpty()
    val results = remember(query, type, onlyFav, onlyText, onlyPeople, year, album, state.media, state.index, state.favorites) {
        val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        val cal = Calendar.getInstance()
        if (words.isEmpty() && !filtering) emptyList() else state.media.asReversed().filter { m ->
            if (type == 1 && m.isVideo) return@filter false
            if (type == 2 && !m.isVideo) return@filter false
            if (onlyFav && m.id !in state.favorites) return@filter false
            if (onlyText && state.index[m.id]?.text.isNullOrBlank()) return@filter false
            if (onlyPeople && (state.index[m.id]?.faces ?: 0) <= 0) return@filter false
            if (album.isNotEmpty() && m.bucket != album) return@filter false
            if (year != 0) { cal.timeInMillis = m.taken; if (cal.get(Calendar.YEAR) != year) return@filter false }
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
                if (query.isEmpty()) Label("Search text, album, month, year", color = p.secondary, maxLines = 1)
                BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(p.text, 17.sp), cursorBrush = SolidColor(p.accent))
            }
        }
        Segmented(listOf("All", "Photos", "Videos"), type, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { type = it }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            FilterChip("Favourites", onlyFav) { onlyFav = !onlyFav }
            FilterChip("Has text", onlyText) { onlyText = !onlyText }
            FilterChip("People", onlyPeople) { onlyPeople = !onlyPeople }
            years.forEach { y -> FilterChip("$y", year == y) { year = if (year == y) 0 else y } }
        }
        if (albums.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp), Arrangement.spacedBy(8.dp)) {
            albums.forEach { a -> FilterChip(a, album == a) { album = if (album == a) "" else a } }
        }
        if (query.isNotBlank() || filtering) Label("${results.size} results", Modifier.padding(16.dp), 13, color = p.secondary)
        PhotoGrid(results, { onOpen(results, it) }, Modifier.weight(1f).fillMaxWidth(), selection = selection) { selection = it }
        selection?.let { ids ->
            Row(Modifier.fillMaxWidth(), Arrangement.Center) { TextButton("Cancel Selection") { selection = null } }
            SelectionBar(results.filter { it.id in ids }, false, actions) { selection = null }
        }
    }
}

@Composable
private fun FilterChip(text: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) p.accent else p.card).tap(onClick).padding(horizontal = 14.dp, vertical = 7.dp)) {
        Label(text, size = 14, weight = FontWeight.SemiBold, color = if (on) Color.White else p.text, maxLines = 1)
    }
}
