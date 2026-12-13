package dev.keepsake.gallery.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.keepsake.gallery.data.Images
import dev.keepsake.gallery.data.Media

@Composable
fun Thumb(media: Media, modifier: Modifier = Modifier, px: Int = 320) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(Images.cached(media, px), media.id, media.modified, px) {
        if (value == null) value = Images.thumbnail(context, media, px)
    }
    Box(modifier.background(LocalPalette.current.card)) {
        bitmap?.let { Image(it.asImageBitmap(), media.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (media.isVideo) Label(
            "%d:%02d".format(media.duration / 60000, media.duration / 1000 % 60),
            Modifier.align(Alignment.BottomEnd).padding(4.dp), 12, color = Color.White,
        )
    }
}

/** Square photo grid. Pinch to change the number of columns. */
@Composable
fun PhotoGrid(
    items: List<Media>,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    selection: Set<Long>? = null,
    onSelect: (Media) -> Unit = {},
    padding: PaddingValues = PaddingValues(0.dp),
) {
    var columns by remember { mutableStateOf(3) }
    LazyVerticalGrid(
        GridCells.Fixed(columns),
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var zoom = 1f
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 2) {
                        zoom *= event.calculateZoom()
                        event.changes.forEach { it.consume() }
                        if (zoom > 1.25f) { columns = if (columns > 5) 5 else if (columns > 3) 3 else 1; zoom = 1f }
                        if (zoom < 0.8f) { columns = if (columns < 3) 3 else if (columns < 5) 5 else 9; zoom = 1f }
                    }
                } while (event.changes.any { it.pressed })
            }
        },
        state = state,
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalArrangement = Arrangement.spacedBy(1.5.dp),
    ) {
        items(items.size, key = { items[it].id }) { i ->
            val m = items[i]
            Box(
                Modifier.aspectRatio(1f).combinedClickable(
                    onClick = { if (selection != null) onSelect(m) else onOpen(i) },
                    onLongClick = { onSelect(m) },
                )
            ) {
                Thumb(m, Modifier.fillMaxSize(), if (columns == 1) 1080 else 320)
                if (selection != null && m.id in selection) {
                    Box(Modifier.fillMaxSize().background(Color(0x40FFFFFF)))
                    Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).size(22.dp).clip(CircleShape).background(LocalPalette.current.accent), Alignment.Center) {
                        Icon(Glyph.Check, color = Color.White, size = 16.dp)
                    }
                }
            }
        }
    }
}
