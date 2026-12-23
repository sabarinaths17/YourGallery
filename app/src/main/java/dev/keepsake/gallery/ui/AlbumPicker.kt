package dev.keepsake.gallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.keepsake.gallery.AppState
import dev.keepsake.gallery.data.Destination

/** A sheet listing the albums, plus a way to start a new one. */
@Composable
fun AlbumPicker(state: AppState, title: String, exclude: Set<String>, onPick: (Destination) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val albums = remember(state.media) {
        // One folder per album, taken from its first photo; the biggest albums first.
        state.media.groupBy { it.bucket }.filter { it.key !in exclude && it.value.first().path.isNotEmpty() }
            .map { (bucket, list) -> Triple(bucket, list.first().path, list.size) }.sortedByDescending { it.third }
    }
    BackHandler { if (naming) naming = false else onDismiss() }
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        Appear(fadeIn(), Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().background(Color(0x66000000)).tap(onDismiss)) }
        Appear(slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it }) {
            Column(Modifier.imePadding().navigationBarsPadding().padding(10.dp), Arrangement.spacedBy(8.dp)) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card).tap {}) {
                    Label(title, Modifier.align(Alignment.CenterHorizontally).padding(12.dp), 13, color = p.secondary)
                    if (naming) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(p.background).padding(12.dp)) {
                                if (name.isEmpty()) Label("Album name", color = p.secondary)
                                BasicTextField(
                                    name, { name = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true,
                                    textStyle = TextStyle(color = p.text, fontSize = 17.sp), cursorBrush = SolidColor(p.accent),
                                )
                            }
                            TextButton("Create", bold = true) {
                                val clean = name.trim().replace(Regex("[/\\\\:*?\"<>|]"), "")
                                if (clean.isNotEmpty()) onPick(Destination(null, clean))
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().tap { naming = true }.padding(vertical = 14.dp), Alignment.Center) {
                            Label("New Album…", size = 20, weight = FontWeight.SemiBold, color = p.accent)
                        }
                        LazyColumn(Modifier.heightIn(max = 360.dp)) {
                            items(albums, key = { it.first }) { (bucket, path, count) ->
                                Row(Modifier.fillMaxWidth().tap { onPick(Destination(path, bucket)) }.padding(horizontal = 20.dp, vertical = 12.dp)) {
                                    Label(bucket, Modifier.weight(1f), 19, color = p.accent, maxLines = 1)
                                    Label("$count", color = p.secondary)
                                }
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card).bounce(onDismiss).padding(16.dp), Alignment.Center) {
                    Label("Cancel", size = 20, weight = FontWeight.SemiBold, color = p.accent)
                }
            }
        }
    }
}
