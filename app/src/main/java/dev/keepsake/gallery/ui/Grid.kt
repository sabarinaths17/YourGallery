package dev.keepsake.gallery.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.graphics.graphicsLayer
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.keepsake.gallery.data.Images
import dev.keepsake.gallery.data.Media
import kotlin.math.abs

@Composable
fun Thumb(media: Media, modifier: Modifier = Modifier, px: Int = 320, scale: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    // Keyed by photo, so a reused tile never keeps showing the previous picture.
    val bitmap = key(media.id, media.modified) {
        produceState<Bitmap?>(Images.cached(media, px), px) {
            value = Images.thumbnail(context, media, px) ?: value
        }.value
    }
    // Only pictures that had to be loaded fade in; cached ones show at once, so scrolling stays steady.
    val cached = remember(media.id, px) { Images.cached(media, px) != null }
    val shown by animateFloatAsState(if (bitmap == null) 0f else 1f, tween(if (cached) 0 else 180), label = "thumb")
    Box(modifier.background(LocalPalette.current.card)) {
        bitmap?.let { Image(it.asImageBitmap(), media.name, Modifier.fillMaxSize(), contentScale = scale, alpha = if (cached) 1f else shown) }
        if (media.isVideo) Label(
            "%d:%02d".format(media.duration / 60000, media.duration / 1000 % 60),
            Modifier.align(Alignment.BottomEnd).padding(4.dp), 12, color = Color.White,
        )
        // Only binned items carry the time they were binned; show how long ago.
        if (media.expires > 0) {
            val days = ((System.currentTimeMillis() - media.expires) / 86_400_000).coerceAtLeast(0)
            Label(if (days == 0L) "Today" else "${days}d", Modifier.align(Alignment.BottomStart).padding(4.dp), 12, FontWeight.Bold, Color.White)
        }
    }
}

private fun LazyGridState.indexAt(at: Offset): Int? = layoutInfo.visibleItemsInfo.firstOrNull {
    at.x >= it.offset.x && at.x < it.offset.x + it.size.width && at.y >= it.offset.y && at.y < it.offset.y + it.size.height
}?.index

/**
 * Square photo grid. Pinch changes the column count. Press and hold starts selecting, and dragging
 * from there (or swiping sideways while selecting) takes in every photo passed over.
 */
@Composable
fun PhotoGrid(
    items: List<Media>,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    selection: Set<Long>? = null,
    onSelection: (Set<Long>) -> Unit = {},
) {
    val columns = GridOptions.columns
    val context = LocalContext.current
    val currentItems by rememberUpdatedState(items)
    val currentSelection by rememberUpdatedState(selection)
    val report by rememberUpdatedState(onSelection)
    val haptics = LocalHapticFeedback.current

    var anchor by remember { mutableStateOf<Int?>(null) }
    var before by remember { mutableStateOf(emptySet<Long>()) }
    var removing by remember { mutableStateOf(false) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var autoScroll by remember { mutableFloatStateOf(0f) }

    /** Selects (or clears) everything between where the drag started and the finger. */
    fun extend() {
        val from = anchor ?: return
        val to = state.indexAt(pointer) ?: return
        val list = currentItems
        if (list.isEmpty()) return
        val range = (minOf(from, to)..maxOf(from, to)).mapNotNull { list.getOrNull(it)?.id }.toSet()
        report(if (removing) before - range else before + range)
    }

    // Keep scrolling while the finger rests near the top or bottom edge.
    LaunchedEffect(autoScroll != 0f) {
        while (autoScroll != 0f) {
            state.scrollBy(autoScroll)
            extend()
            withFrameNanos { }
        }
    }

    LazyVerticalGrid(
        GridCells.Fixed(columns),
        modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var zoom = 1f
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } >= 2) {
                            zoom *= event.calculateZoom()
                            event.changes.forEach { it.consume() }
                            if (zoom > 1.25f) { GridOptions.step(context, larger = true); zoom = 1f }
                            if (zoom < 0.8f) { GridOptions.step(context, larger = false); zoom = 1f }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) {
                val edge = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val start = state.indexAt(down.position) ?: return@awaitEachGesture
                    // True: a sideways swipe while selecting. False: something else. Null: held still.
                    val swipe: Boolean? = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var result: Boolean? = null
                        while (result == null) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed || event.changes.count { it.pressed } > 1) {
                                result = false
                            } else {
                                val moved = change.position - down.position
                                if (moved.getDistance() > viewConfiguration.touchSlop) {
                                    result = currentSelection != null && abs(moved.x) > abs(moved.y)
                                }
                            }
                        }
                        result
                    }
                    if (swipe == false) return@awaitEachGesture

                    val id = currentItems.getOrNull(start)?.id ?: return@awaitEachGesture
                    if (swipe == null) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    before = currentSelection.orEmpty()
                    removing = id in before
                    anchor = start
                    pointer = down.position
                    extend()
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            // Consuming here stops the grid from scrolling and the photo from opening.
                            event.changes.forEach { it.consume() }
                            if (change == null || !change.pressed || event.changes.count { it.pressed } > 1) break
                            pointer = change.position
                            autoScroll = when {
                                pointer.y < edge -> -(edge - pointer.y) / 4f
                                pointer.y > size.height - edge -> (pointer.y - (size.height - edge)) / 4f
                                else -> 0f
                            }
                            extend()
                        }
                    } finally {
                        autoScroll = 0f
                        anchor = null
                    }
                }
            },
        state = state,
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalArrangement = Arrangement.spacedBy(1.5.dp),
    ) {
        items(items.size, key = { items[it].id }) { i ->
            val m = items[i]
            val chosen = selection != null && m.id in selection
            val shrink by animateFloatAsState(if (chosen) 0.9f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "chosen")
            Box(
                // Tiles glide into place but never fade: fading ones could be left stranded over the grid.
                Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null).aspectRatio(1f).graphicsLayer { scaleX = shrink; scaleY = shrink }.tap {
                    val chosen = currentSelection
                    if (chosen == null) onOpen(i) else report(if (m.id in chosen) chosen - m.id else chosen + m.id)
                }
            ) {
                val px = when { columns == 1 -> 1080; columns >= 7 -> 160; else -> 320 }
                Thumb(m, Modifier.fillMaxSize(), px, if (GridOptions.fullPhoto) ContentScale.Fit else ContentScale.Crop)
                if (chosen) Box(Modifier.fillMaxSize().background(Color(0x40FFFFFF)))
                AnimatedVisibility(chosen, Modifier.align(Alignment.BottomEnd), scaleIn() + fadeIn(), scaleOut() + fadeOut()) {
                    Box(Modifier.padding(5.dp).size(22.dp).clip(CircleShape).background(LocalPalette.current.accent), Alignment.Center) {
                        Icon(Glyph.Check, color = Color.White, size = 16.dp)
                    }
                }
            }
        }
    }
}

/** The bar under a grid while selecting. */
@Composable
fun SelectionBar(chosen: List<Media>, isTrash: Boolean, actions: MediaActions, onDone: () -> Unit) {
    val p = LocalPalette.current
    Appear(slideInVertically { it } + fadeIn()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (isTrash) TextButton("Restore") { actions.restore(chosen, onDone) }
        else {
            var more by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Icon(Glyph.Share, Modifier.tap { actions.share(chosen) })
                Icon(Glyph.More, Modifier.tap { if (chosen.isNotEmpty()) more = true })
            }
            if (more) ActionSheet("${chosen.size} selected", listOf(
                "Copy to Album…" to { actions.copyTo(chosen, onDone) },
                "Move to Album…" to { actions.moveTo(chosen, onDone) },
            )) { more = false }
        }
        Label(if (chosen.isEmpty()) "Select Items" else "${chosen.size} Selected", weight = FontWeight.SemiBold, color = p.text)
        if (isTrash) TextButton("Delete", color = Color(0xFFFF3B30)) { actions.deleteForever(chosen, onDone) }
        else Icon(Glyph.Trash, Modifier.tap { actions.delete(chosen, onDone) })
    }
    }
}
