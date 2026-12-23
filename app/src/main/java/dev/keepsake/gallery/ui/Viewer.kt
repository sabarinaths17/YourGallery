package dev.keepsake.gallery.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.text.format.Formatter
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.exifinterface.media.ExifInterface
import dev.keepsake.gallery.AppState
import dev.keepsake.gallery.data.Images
import dev.keepsake.gallery.data.Media
import dev.keepsake.gallery.ml.Lifted
import dev.keepsake.gallery.ml.Stickers
import dev.keepsake.gallery.ml.TextLine
import dev.keepsake.gallery.ml.Vision
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

private fun Context.copy(text: String) {
    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("text", text))
    toast("Copied")
}

@Composable
fun ViewerScreen(state: AppState, viewing: Viewing, actions: MediaActions, onClose: () -> Unit) {
    // Follow the library so deleted items drop out.
    val source = if (viewing.isTrash) state.trash else state.media
    val alive = remember(source) { source.mapTo(HashSet()) { it.id } }
    val items = remember(alive) { viewing.items.filter { it.id in alive } }
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val pager = rememberPagerState(viewing.start.coerceIn(0, items.lastIndex)) { items.size }
    val current = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var textMode by remember { mutableStateOf(false) }
    var lifted by remember { mutableStateOf<Bitmap?>(null) }
    var more by remember { mutableStateOf(false) }
    LaunchedEffect(current.id) { textMode = false; lifted = null; info = false; zoomed = false }
    BackHandler { if (lifted != null) lifted = null else if (info) info = false else onClose() }
    // How far the picture has been pulled down, in pixels, on its way to closing.
    var pull by remember { mutableFloatStateOf(0f) }
    fun faded(height: Float) = (1f - pull / (height * 0.4f)).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = faded(size.height)) }) {
        HorizontalPager(
            pager,
            Modifier.fillMaxSize()
                .swipeDownToClose(!zoomed && !info && lifted == null, { pull }, { pull = it }, onClose)
                .graphicsLayer {
                    translationY = pull
                    val shrink = 1f - 0.3f * (pull / size.height).coerceIn(0f, 1f)
                    scaleX = shrink
                    scaleY = shrink
                },
            key = { items[it].id }, userScrollEnabled = !zoomed, pageSpacing = 12.dp,
        ) { page ->
            val m = items[page]
            val active = page == pager.currentPage
            if (m.isVideo) VideoPage(m, active)
            else PhotoPage(m, active, textMode && active, { chrome = !chrome }, { zoomed = it }) { lifted = it }
        }
        AnimatedVisibility(chrome && pull == 0f, enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xB3000000)).statusBarsPadding().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Glyph.Back, Modifier.tap(onClose), Color.White)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label(DateFormat.getDateInstance(DateFormat.LONG).format(Date(current.taken)), size = 15, weight = FontWeight.SemiBold, color = Color.White)
                    Label(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(current.taken)), size = 12, color = Color.LightGray)
                }
                if (!current.isVideo) Icon(Glyph.TextScan, Modifier.tap { textMode = !textMode }, if (textMode) Color(0xFF0A84FF) else Color.White)
                if (!viewing.isTrash) Icon(Glyph.Trash, Modifier.padding(start = 18.dp).tap { actions.delete(listOf(current)) {} }, Color.White)
            }
        }
        AnimatedVisibility(chrome && pull == 0f, Modifier.align(Alignment.BottomCenter), fadeIn(), fadeOut()) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xB3000000)).navigationBarsPadding().padding(16.dp),
                Arrangement.SpaceBetween,
            ) {
                Icon(Glyph.Share, Modifier.bounce { actions.share(listOf(current)) }, Color.White)
                if (viewing.isTrash) {
                    TextButton("Restore", color = Color.White) { actions.restore(listOf(current)) {} }
                    TextButton("Delete Forever", color = Color(0xFFFF453A)) { actions.deleteForever(listOf(current)) {} }
                }
                else {
                    val favorite = current.id in state.favorites
                    Icon(Glyph.Heart, Modifier.bounce { state.toggleFavorite(current) }, Color.White, filled = favorite)
                    Icon(Glyph.Info, Modifier.bounce { info = !info }, Color.White)
                    Icon(Glyph.More, Modifier.bounce { more = true }, Color.White)
                    Icon(Glyph.Trash, Modifier.bounce { actions.delete(listOf(current)) {} }, Color.White)
                }
            }
        }
        AnimatedVisibility(info, Modifier.align(Alignment.BottomCenter), slideInVertically { it }, slideOutVertically { it }) {
            InfoPanel(current, state.index[current.id]?.text.orEmpty(), Modifier) { info = false }
        }
        if (more) {
            BackHandler { more = false }
            ActionSheet(current.name.ifEmpty { "Photo" }, buildList {
                add("Copy to Album…" to { actions.copyTo(listOf(current)) {} })
                add("Move to Album…" to { actions.moveTo(listOf(current)) {} })
                add("Open With…" to { actions.openWith(current) })
                if (!current.isVideo) add("Set As…" to { actions.setAs(current) })
            }) { more = false }
        }
        var lastLifted by remember { mutableStateOf<Bitmap?>(null) }
        lifted?.let { lastLifted = it }
        AnimatedVisibility(
            lifted != null,
            enter = fadeIn() + scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
        ) { lastLifted?.let { LiftedPanel(it) { lifted = null } } }
    }
}

/**
 * Drags the picture down with the finger. Letting go far enough, or with a downward flick, closes it;
 * otherwise it springs back. Sideways swipes stay with the pager, and pinch or zoomed panning stay with the photo.
 */
@Composable
private fun Modifier.swipeDownToClose(enabled: Boolean, pull: () -> Float, onPull: (Float) -> Unit, onClose: () -> Unit): Modifier {
    val active by rememberUpdatedState(enabled)
    val close by rememberUpdatedState(onClose)
    val scope = rememberCoroutineScope()
    var springBack by remember { mutableStateOf<Job?>(null) }
    return pointerInput(Unit) {
        val far = 120.dp.toPx()
        val flick = 900.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!active) return@awaitEachGesture
            springBack?.cancel()
            val speed = VelocityTracker()
            speed.addPosition(down.uptimeMillis, down.position)
            // Consuming the move also stops a slow swipe from counting as a press and hold.
            val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                if (over > 0 && currentEvent.changes.count { it.pressed } == 1) {
                    change.consume()
                    onPull(over)
                }
            }
            if (start == null) {
                if (pull() > 0f) springBack = scope.launch { animate(pull(), 0f) { v, _ -> onPull(v) } }
                return@awaitEachGesture
            }
            val released = verticalDrag(start.id) { change ->
                speed.addPosition(change.uptimeMillis, change.position)
                onPull((pull() + change.positionChange().y).coerceAtLeast(0f))
                change.consume()
            }
            val velocity = speed.calculateVelocity().y
            if (released && (pull() > far && velocity > -flick || velocity > flick && pull() > 0f)) close()
            else springBack = scope.launch { animate(pull(), 0f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { v, _ -> onPull(v) } }
        }
    }
}

@Composable
private fun LiftedPanel(cut: Bitmap, onClose: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().background(Color(0xD9000000)).tap(onClose).padding(32.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Image(cut.asImageBitmap(), "Lifted subject", Modifier.weight(1f, fill = false).fillMaxWidth(), contentScale = ContentScale.Fit)
        Row(Modifier.padding(top = 24.dp), Arrangement.spacedBy(10.dp)) {
            Pill("Add Sticker") { Stickers.save(context, cut); context.toast("Added to Stickers"); onClose() }
            Pill("Share") { Stickers.share(context, Stickers.temp(context, cut)) }
            Pill("Save to Photos") { context.toast(if (Stickers.export(context, cut)) "Saved" else "Couldn't save"); onClose() }
        }
    }
}

@Composable
private fun InfoPanel(m: Media, text: String, modifier: Modifier, onClose: () -> Unit) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val camera by produceState("", m.id) {
        if (!m.isVideo) value = runCatching {
            context.contentResolver.openInputStream(m.uri)!!.use { stream ->
                val e = ExifInterface(stream)
                listOfNotNull(
                    e.getAttribute(ExifInterface.TAG_MODEL),
                    e.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" },
                    e.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { "ISO $it" },
                ).joinToString("  ")
            }
        }.getOrDefault("")
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).background(p.card)
            .tap(onClose).navigationBarsPadding().padding(20.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Label(m.name, weight = FontWeight.SemiBold)
        Label("${m.width} × ${m.height}  ·  ${Formatter.formatFileSize(context, m.size)}", size = 15, color = p.secondary)
        if (camera.isNotEmpty()) Label(camera, size = 15, color = p.secondary)
        Label(m.path, size = 15, color = p.secondary)
        if (text.isNotEmpty()) Label(text, size = 15, maxLines = 6)
    }
}

@Composable
private fun VideoPage(m: Media, active: Boolean) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        if (!active) Thumb(m, Modifier.fillMaxWidth().height(260.dp), 720)
        else AndroidView({ context ->
            VideoView(context).apply {
                val controls = MediaController(context)
                controls.setAnchorView(this)
                setMediaController(controls)
                setVideoURI(m.uri)
                setOnPreparedListener { start() }
            }
        }, Modifier.fillMaxWidth(), onRelease = { it.stopPlayback() })
    }
}

/** Zoomable photo. Press and hold a subject to lift it out. */
@Composable
private fun PhotoPage(
    m: Media, active: Boolean, textMode: Boolean, onTap: () -> Unit, onZoom: (Boolean) -> Unit, onLift: (Bitmap) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val bitmap by produceState(Images.cached(m, 320), m.id, m.modified) {
        value = Images.decode(context, m.uri, 2560) ?: value
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(active) { if (!active) { scale = 1f; pan = Offset.Zero } }
    val lines by produceState(emptyList<TextLine>(), textMode, bitmap) {
        val b = bitmap
        if (!textMode || b == null) {
            value = emptyList()
        } else {
            value = runCatching { Vision.readText(b) }.getOrDefault(emptyList())
            if (value.isEmpty()) context.toast("No text found")
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val image = bitmap ?: return@BoxWithConstraints
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val fit = minOf(w / image.width, h / image.height)
        val origin = Offset((w - image.width * fit) / 2, (h - image.height * fit) / 2)

        fun lift(screen: Offset) {
            if (busy) return
            busy = true
            val centre = Offset(w / 2, h / 2)
            val local = (screen - centre - pan) / scale + centre
            val x = ((local.x - origin.x) / fit).roundToInt()
            val y = ((local.y - origin.y) / fit).roundToInt()
            scope.launch {
                val problem = Vision.prepareCutout(context.applicationContext)
                if (problem != null) {
                    context.toast(problem)
                    busy = false
                    return@launch
                }
                runCatching { Vision.subjects(image) }
                    .onSuccess { found ->
                        val hit: Lifted? = found.firstOrNull { s ->
                            val sx = x - s.left
                            val sy = y - s.top
                            sx in 0 until s.bitmap.width && sy in 0 until s.bitmap.height && s.bitmap.getPixel(sx, sy) ushr 24 > 40
                        }
                        if (hit != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLift(hit.bitmap)
                        } else context.toast(if (found.isEmpty()) "No subject found" else "Press directly on a person or object")
                    }
                    .onFailure {
                        android.util.Log.e("Keepsake", "Lift failed", it)
                        context.toast("Couldn't lift: ${it.message}")
                    }
                busy = false
            }
        }

        Image(
            image.asImageBitmap(), m.name,
            Modifier.fillMaxSize()
                .pointerInput(m.id, image) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = {
                            val from = scale
                            val to = if (scale > 1f) 1f else 2.5f
                            val start = pan
                            onZoom(to > 1f)
                            scope.launch {
                                animate(0f, 1f, animationSpec = tween(260, easing = FastOutSlowInEasing)) { t, _ ->
                                    scale = from + (to - from) * t
                                    pan = start * (1f - t)
                                }
                            }
                        },
                        onLongPress = { lift(it) },
                    )
                }
                .pointerInput(m.id) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            // One finger at normal size is left to the pager.
                            if (fingers >= 2 || scale > 1f) {
                                scale = (scale * event.calculateZoom()).coerceIn(1f, 6f)
                                val limit = Offset(size.width * (scale - 1) / 2, size.height * (scale - 1) / 2)
                                val moved = event.calculatePan()
                                val next = pan + moved
                                pan = Offset(next.x.coerceIn(-limit.x, limit.x), next.y.coerceIn(-limit.y, limit.y))
                                onZoom(scale > 1f)
                                if (fingers >= 2 || moved != Offset.Zero) event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .graphicsLayer {
                    scaleX = scale; scaleY = scale; translationX = pan.x; translationY = pan.y
                },
            contentScale = ContentScale.Fit,
        )
        if (textMode && scale == 1f) {
            val density = LocalDensity.current
            lines.forEach { line ->
                Box(
                    Modifier.offset { IntOffset((origin.x + line.box.left * fit).roundToInt(), (origin.y + line.box.top * fit).roundToInt()) }
                        .size(with(density) { (line.box.width() * fit).toDp() }, with(density) { (line.box.height() * fit).toDp() })
                        .background(Color(0x55FFD60A)).tap { context.copy(line.text) }
                )
            }
            if (lines.isNotEmpty()) Pill("Copy All", Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 100.dp)) {
                context.copy(lines.joinToString("\n") { it.text })
            }
        }
        if (busy) Pill("Looking…", Modifier.align(Alignment.Center)) {}
    }
}
