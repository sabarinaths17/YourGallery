package dev.keepsake.gallery.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.keepsake.gallery.ml.Effect
import dev.keepsake.gallery.ml.Placement
import dev.keepsake.gallery.ml.Stickers
import dev.keepsake.gallery.ml.Template
import dev.keepsake.gallery.ml.WhatsApp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun StickersScreen() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }
    fun say(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    val whatsApp = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val error = result.data?.getStringExtra("validation_error")
        if (error != null) {
            android.util.Log.e("Keepsake", "WhatsApp rejected the pack: $error")
            say("WhatsApp rejected the pack: $error")
        }
    }
    val files = remember(version) { Stickers.list(context) }
    var open by remember { mutableStateOf<File?>(null) }
    BackHandler(open != null) { open = null; version++ }

    // Keep the WhatsApp pack in step with added, deleted and restyled stickers.
    LaunchedEffect(version) {
        withContext(Dispatchers.Default) { runCatching { WhatsApp.refresh(context) } }
    }

    val selected = open
    if (selected != null) {
        StickerEditor(selected) { open = null; version++ }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Header("Stickers", "${files.size} saved") {
            ViewButton { GridOptions.menu = GridKind.Stickers }
            if (files.isNotEmpty()) TextButton(if (preparing) "Preparing…" else "Add to WhatsApp") {
                val target = WhatsApp.installed(context)
                when {
                    preparing -> Unit
                    target == null -> say("WhatsApp isn't installed")
                    files.size < WhatsApp.MINIMUM -> say("WhatsApp needs at least ${WhatsApp.MINIMUM} stickers. Make ${WhatsApp.MINIMUM - files.size} more.")
                    else -> {
                        preparing = true
                        scope.launch {
                            val built = runCatching { withContext(Dispatchers.Default) { WhatsApp.build(context) } }
                            preparing = false
                            built.mapCatching { whatsApp.launch(WhatsApp.addIntent(context, target)) }
                                .onFailure { say("Couldn't add to WhatsApp: ${it.message}") }
                        }
                    }
                }
            }
        }
        if (files.isEmpty()) Label(
            "Open a photo, then press and hold a person or object to lift it into a sticker.",
            Modifier.padding(32.dp), color = LocalPalette.current.secondary,
        )
        LazyVerticalGrid(
            GridCells.Fixed(GridOptions.stickerColumns), Modifier.fillMaxSize().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(files, key = { it.name }) { file ->
                val bitmap = remember(file) { Stickers.load(file) }
                Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(LocalPalette.current.card).tap { open = file }.padding(8.dp)) {
                    bitmap?.let { Image(it.asImageBitmap(), "Sticker", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                }
            }
        }
    }
}

@Composable
private fun StickerEditor(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val cut = remember(file) { Stickers.load(file) } ?: return
    var effect by remember { mutableStateOf(Stickers.effectOf(context, file)) }
    var template by remember { mutableStateOf<Template?>(null) }
    var text by remember { mutableStateOf("") }
    var place by remember { mutableStateOf(Placement()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val styled = remember(cut, effect) { Stickers.render(cut, effect) }

    fun output(): Bitmap {
        val t = template ?: return styled
        return Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888).also {
            t.draw(android.graphics.Canvas(it), 1080f, 1350f, styled, place, text)
        }
    }
    fun say(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Header(if (template == null) "Sticker" else "Template", back = onClose) {
                TextButton("Delete", color = Color(0xFFFF3B30)) { confirmDelete = true }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), Alignment.Center) {
                val t = template
                if (t == null) Image(styled.asImageBitmap(), "Sticker", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else Canvas(
                    Modifier.aspectRatio(0.8f).clipToBounds().pointerInput(t) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            place = Placement(place.x + pan.x / size.width, place.y + pan.y / size.height, (place.scale * zoom).coerceIn(0.3f, 3f))
                        }
                    }
                ) {
                    drawIntoCanvas { t.draw(it.nativeCanvas, size.width, size.height, styled, place, text) }
                }
            }
            if (template != null) BasicTextField(
                text, { text = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(10.dp)).background(p.card).padding(10.dp),
                singleLine = true, textStyle = TextStyle(p.text, 17.sp, textAlign = TextAlign.Center), cursorBrush = SolidColor(p.accent),
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                Effect.entries.forEach { e ->
                    TextButton(e.label, bold = e == effect, color = if (e == effect) p.accent else p.secondary) { effect = e; Stickers.setEffect(context, file, e) }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                TextButton("No template", bold = template == null, color = if (template == null) p.accent else p.secondary) { template = null }
                Template.entries.forEach { t ->
                    TextButton(t.label, bold = t == template, color = if (t == template) p.accent else p.secondary) {
                        template = t; text = t.caption; place = Placement()
                    }
                }
            }
            Row(Modifier.padding(12.dp), Arrangement.spacedBy(20.dp)) {
                TextButton("Share", bold = true) { Stickers.share(context, Stickers.temp(context, output())) }
                TextButton("Instagram Story", bold = true) { if (!Stickers.instagramStory(context, output())) say("Couldn't open Instagram") }
                TextButton("Save to Photos", bold = true) { say(if (Stickers.export(context, output())) "Saved" else "Couldn't save") }
            }
        }
        if (confirmDelete) ActionSheet("Delete this sticker? This cannot be undone.", listOf("Delete Sticker" to { file.delete(); onClose() })) { confirmDelete = false }
    }
}
