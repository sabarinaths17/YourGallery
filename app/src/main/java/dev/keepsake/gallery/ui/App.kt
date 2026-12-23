package dev.keepsake.gallery.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.key
import androidx.compose.ui.unit.IntOffset
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Bundle
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.keepsake.gallery.AppState
import dev.keepsake.gallery.MainActivity
import dev.keepsake.gallery.data.Copier
import dev.keepsake.gallery.data.Media

/** A titled set of photos, optionally the system trash. */
class Collection(val title: String, val items: () -> List<Media>, val isTrash: Boolean = false)

class Viewing(val items: List<Media>, val start: Int, val isTrash: Boolean = false)

/** Actions that need the system's confirmation dialog. */
class MediaActions(
    /** Asks whether to move to the bin (kept until it is emptied) or delete for good. */
    val delete: (List<Media>, () -> Unit) -> Unit,
    val moveToBin: (List<Media>, () -> Unit) -> Unit,
    val restore: (List<Media>, () -> Unit) -> Unit,
    val deleteForever: (List<Media>, () -> Unit) -> Unit,
    val share: (List<Media>) -> Unit,
    val copyTo: (List<Media>, () -> Unit) -> Unit,
    val moveTo: (List<Media>, () -> Unit) -> Unit,
    val openWith: (Media) -> Unit,
    val setAs: (Media) -> Unit,
)

// Android refuses very large requests in one go.
private const val BATCH = 2000

@Composable
fun App(state: AppState) = KeepsakeTheme {
    val context = LocalContext.current as MainActivity
    val p = LocalPalette.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        state.granted = context.hasAccess(); state.refresh()
    }
    var afterConfirm by remember { mutableStateOf<(() -> Unit)?>(null) }
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            state.refresh()
            afterConfirm?.invoke()
        }
        afterConfirm = null
    }
    var tab by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<Collection?>(null) }
    var viewing by remember { mutableStateOf<Viewing?>(null) }
    var pendingDelete by remember { mutableStateOf<Pair<List<Media>, () -> Unit>?>(null) }
    var pendingAlbum by remember { mutableStateOf<Triple<List<Media>, Boolean, () -> Unit>?>(null) }

    val scope = rememberCoroutineScope()
    val actions = remember {
        fun ask(list: List<Media>, done: () -> Unit, request: (List<android.net.Uri>) -> android.app.PendingIntent) {
            if (list.size > BATCH) Toast.makeText(context, "Doing the first $BATCH; repeat for the rest.", Toast.LENGTH_LONG).show()
            afterConfirm = done
            confirm.launch(IntentSenderRequest.Builder(request(list.take(BATCH).map { it.uri }).intentSender).build())
        }
        // Deleting for good needs Android's say-so for photos other apps own: ask for write access
        // once (one dialog for the whole batch), then delete ourselves.
        fun erase(list: List<Media>, done: () -> Unit, stage: Int = 0) {
            scope.launch {
                // With "All files access" Android lets us delete any photo directly, with no dialog.
                val failed = withContext(Dispatchers.IO) {
                    val all = Build.VERSION.SDK_INT >= 30 && android.os.Environment.isExternalStorageManager()
                    list.filter { m ->
                        val gone = runCatching { context.contentResolver.delete(m.uri, null, null) > 0 }.getOrDefault(false)
                        !gone && !(all && runCatching { java.io.File(m.path).delete().also { if (it) context.contentResolver.delete(m.uri, null, null) } }.getOrDefault(false))
                    }
                }
                state.refresh()
                if (failed.isEmpty()) done()
                else if (Build.VERSION.SDK_INT >= 30 && stage == 0) {
                    ask(failed, { erase(failed, done, 1) }) { MediaStore.createWriteRequest(context.contentResolver, it) }
                } else if (Build.VERSION.SDK_INT >= 30) ask(failed, done) { MediaStore.createDeleteRequest(context.contentResolver, it) }
                else Toast.makeText(context, "${failed.size} could not be deleted.", Toast.LENGTH_LONG).show()
            }
        }
        MediaActions(
            delete = { list, done -> if (list.isNotEmpty()) pendingDelete = list to done },
            moveToBin = { list, done -> if (list.isNotEmpty()) { state.moveToBin(list); done() } },
            restore = { list, done -> if (list.isNotEmpty()) { state.restore(list); done() } },
            deleteForever = { list, done ->
                if (list.isNotEmpty()) {
                    val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
                    if (Build.VERSION.SDK_INT >= 30 && !android.os.Environment.isExternalStorageManager() && !prefs.getBoolean("offeredAllFiles", false)) {
                        // Once: offer the setting that removes Android's extra delete prompts.
                        prefs.edit().putBoolean("offeredAllFiles", true).apply()
                        Toast.makeText(context, "Turn on \"Allow access to manage all files\" to delete without extra prompts, then delete again. Press back to keep the prompts.", Toast.LENGTH_LONG).show()
                        runCatching {
                            context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:${context.packageName}")))
                        }
                    } else erase(list, done)
                }
            },
            copyTo = { list, done -> if (list.isNotEmpty()) pendingAlbum = Triple(list, false, done) },
            moveTo = { list, done -> if (list.isNotEmpty()) pendingAlbum = Triple(list, true, done) },
            openWith = { m ->
                runCatching {
                    context.startActivity(Intent.createChooser(
                        Intent(Intent.ACTION_VIEW).setDataAndType(m.uri, if (m.isVideo) "video/*" else "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Open with"))
                }
            },
            setAs = { m ->
                runCatching {
                    context.startActivity(Intent.createChooser(
                        Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(m.uri, "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Set as"))
                }
            },
            share = { list ->
                if (list.isNotEmpty()) {
                    val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
                        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(list.map { it.uri }))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (list.size == 1) {
                        send.action = Intent.ACTION_SEND
                        send.type = if (list[0].isVideo) "video/*" else "image/*"
                        send.putExtra(Intent.EXTRA_STREAM, list[0].uri)
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, "Share")) }
                        .onFailure { Toast.makeText(context, "Too many to share at once. Select fewer.", Toast.LENGTH_LONG).show() }
                }
            },
        )
    }

    Box(Modifier.fillMaxSize().background(p.background)) {
        if (!state.granted) {
            Column(Modifier.align(Alignment.Center).padding(32.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Label("YourGallery", size = 34, weight = FontWeight.Bold)
                Label("Allow access to your photos and videos. Everything stays on this phone.", color = p.secondary)
                TextButton("Allow Access", bold = true) { ask.launch(context.mediaPermissions()) }
            }
            return@Box
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    tab to open,
                    transitionSpec = {
                        val slide = tween<IntOffset>(320, easing = FastOutSlowInEasing)
                        val before = initialState
                        val after = targetState
                        when {
                            // Opening an album pushes in from the right; going back pops it out again.
                            before.first == after.first && after.second != null ->
                                slideInHorizontally(slide) { it } togetherWith slideOutHorizontally(slide) { -it / 4 }
                            before.first == after.first ->
                                slideInHorizontally(slide) { -it / 4 } togetherWith slideOutHorizontally(slide) { it }
                            else -> fadeIn(tween(220)) togetherWith fadeOut(tween(120))
                        }
                    },
                    label = "screen",
                ) { (shownTab, current) ->
                    Box(Modifier.fillMaxSize().background(p.background)) {
                        when {
                            current != null -> CollectionScreen(current, actions, { open = null }) { list, i -> viewing = Viewing(list, i, current.isTrash) }
                            shownTab == 0 -> LibraryScreen(state, actions, { open = Collection("Recently Deleted", { state.trash }, true) }) { list, i -> viewing = Viewing(list, i) }
                            shownTab == 1 -> AlbumsScreen(state) { open = it }
                            shownTab == 2 -> StickersScreen()
                            else -> SearchScreen(state, actions) { list, i -> viewing = Viewing(list, i) }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(p.separator))
            Row(Modifier.fillMaxWidth().background(p.bar).navigationBarsPadding().padding(top = 6.dp, bottom = 4.dp)) {
                listOf(Glyph.Library to "Library", Glyph.Albums to "Albums", Glyph.Sticker to "Stickers", Glyph.Search to "Search")
                    .forEachIndexed { i, (glyph, name) ->
                        val color by animateColorAsState(if (tab == i) p.accent else p.secondary, label = "tab")
                        Column(Modifier.weight(1f).bounce { tab = i; open = null }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(glyph, color = color)
                            Label(name, size = 10, weight = FontWeight.Medium, color = color)
                        }
                    }
            }
        }
        BackHandler(open != null) { open = null }
        // Remember the last photo set so the viewer can animate away after it is closed.
        var lastViewing by remember { mutableStateOf<Viewing?>(null) }
        viewing?.let { lastViewing = it }
        AnimatedVisibility(
            viewing != null,
            enter = fadeIn(tween(200)) + scaleIn(spring(stiffness = Spring.StiffnessMediumLow), initialScale = 0.85f),
            exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.9f),
        ) {
            lastViewing?.let { v -> key(v) { ViewerScreen(state, v, actions) { viewing = null } } }
        }
        GridOptions.menu?.let { kind ->
            var rows = GridOptions.sizesFor(kind).map { (count, name) ->
                val label = if (count == 1) name else "$name  ·  $count across"
                (if (count == GridOptions.columnsFor(kind)) "✓  $label" else label) to { GridOptions.setColumns(context, count, kind) }
            }
            if (kind == GridKind.Photos) {
                rows = rows + ((if (GridOptions.fullPhoto) "Square tiles" else "Show whole photo") to { GridOptions.toggleFullPhoto(context) })
            }
            BackHandler { GridOptions.menu = null }
            ActionSheet("Grid view", rows) { GridOptions.menu = null }
        }
        pendingDelete?.let { (list, done) ->
            val what = if (list.size == 1) "this item" else "${list.size} items"
            BackHandler { pendingDelete = null }
            ActionSheet(
                "Delete $what? The bin keeps items until you empty it.",
                listOf("Move to Bin" to { actions.moveToBin(list, done) }, "Delete Permanently" to { actions.deleteForever(list, done) }),
            ) { pendingDelete = null }
        }
        pendingAlbum?.let { (list, move, done) ->
            AlbumPicker(state, if (move) "Move to album" else "Copy to album", list.mapTo(HashSet()) { it.bucket }.takeIf { move } ?: emptySet(), { dest ->
                pendingAlbum = null
                scope.launch {
                    val copied = Copier.copy(context, list, dest)
                    state.refresh()
                    val noun = if (copied.size == 1) "1 item" else "${copied.size} items"
                    if (copied.size < list.size) Toast.makeText(context, "${list.size - copied.size} could not be copied.", Toast.LENGTH_LONG).show()
                    else Toast.makeText(context, "Copied $noun to ${dest.name}", Toast.LENGTH_SHORT).show()
                    if (move && copied.isNotEmpty()) actions.deleteForever(copied, done) else if (copied.isNotEmpty()) done()
                }
            }) { pendingAlbum = null }
        }
    }
}

@Composable
fun Header(title: String, subtitle: String = "", back: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().background(p.background).statusBarsPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            if (back != null) Row(Modifier.tap(back), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyph.Back, size = 22.dp); Label("Back", color = p.accent)
            }
            Box(Modifier.weight(1f))
            trailing()
        }
        Label(title, size = 34, weight = FontWeight.Bold, maxLines = 1)
        if (subtitle.isNotEmpty()) Label(subtitle, size = 13, color = p.secondary)
        Box(Modifier.height(8.dp))
    }
}
