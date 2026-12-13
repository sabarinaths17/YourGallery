package dev.keepsake.gallery.ui

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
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
import dev.keepsake.gallery.data.Media

/** A titled set of photos, optionally the system trash. */
class Collection(val title: String, val items: () -> List<Media>, val isTrash: Boolean = false)

class Viewing(val items: List<Media>, val start: Int, val isTrash: Boolean = false)

/** Actions that need the system's confirmation dialog. */
class MediaActions(
    val delete: (List<Media>) -> Unit,
    val restore: (List<Media>) -> Unit,
    val share: (List<Media>) -> Unit,
)

@Composable
fun App(state: AppState) = KeepsakeTheme {
    val context = LocalContext.current as MainActivity
    val p = LocalPalette.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        state.granted = context.hasAccess(); state.refresh()
    }
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) state.refresh()
    }
    var tab by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<Collection?>(null) }
    var viewing by remember { mutableStateOf<Viewing?>(null) }
    var pendingDelete by remember { mutableStateOf<List<Media>?>(null) }

    val actions = remember {
        MediaActions(
            delete = { list ->
                if (list.isEmpty()) Unit
                else if (Build.VERSION.SDK_INT >= 30) {
                    val request = MediaStore.createTrashRequest(context.contentResolver, list.map { it.uri }, true)
                    confirm.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } else pendingDelete = list
            },
            restore = { list ->
                if (Build.VERSION.SDK_INT >= 30 && list.isNotEmpty()) {
                    val request = MediaStore.createTrashRequest(context.contentResolver, list.map { it.uri }, false)
                    confirm.launch(IntentSenderRequest.Builder(request.intentSender).build())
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
                    context.startActivity(Intent.createChooser(send, "Share"))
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
                val current = open
                when {
                    current != null -> CollectionScreen(current, actions, { open = null }) { list, i -> viewing = Viewing(list, i, current.isTrash) }
                    tab == 0 -> LibraryScreen(state, actions) { list, i -> viewing = Viewing(list, i) }
                    tab == 1 -> AlbumsScreen(state) { open = it }
                    tab == 2 -> StickersScreen()
                    else -> SearchScreen(state) { list, i -> viewing = Viewing(list, i) }
                }
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(p.separator))
            Row(Modifier.fillMaxWidth().background(p.bar).navigationBarsPadding().padding(top = 6.dp, bottom = 4.dp)) {
                listOf(Glyph.Library to "Library", Glyph.Albums to "Albums", Glyph.Sticker to "Stickers", Glyph.Search to "Search")
                    .forEachIndexed { i, (glyph, name) ->
                        val color = if (tab == i) p.accent else p.secondary
                        Column(Modifier.weight(1f).tap { tab = i; open = null }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(glyph, color = color)
                            Label(name, size = 10, weight = FontWeight.Medium, color = color)
                        }
                    }
            }
        }
        BackHandler(open != null) { open = null }
        viewing?.let { v -> ViewerScreen(state, v, actions) { viewing = null } }
        pendingDelete?.let { list ->
            ActionSheet("Permanently delete ${list.size} item(s)? This cannot be undone.", listOf("Delete" to {
                list.forEach { runCatching { context.contentResolver.delete(it.uri, null, null) } }
                state.refresh()
            })) { pendingDelete = null }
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
