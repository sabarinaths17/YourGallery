package dev.keepsake.gallery.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class Palette(
    val background: Color, val card: Color, val text: Color, val secondary: Color,
    val accent: Color, val bar: Color, val separator: Color, val dark: Boolean,
)

private val Light = Palette(Color.White, Color(0xFFF2F2F7), Color.Black, Color(0xFF8A8A8E), Color(0xFF007AFF), Color(0xF2F9F9F9), Color(0x33000000), false)
private val Dark = Palette(Color.Black, Color(0xFF1C1C1E), Color.White, Color(0xFF8E8E93), Color(0xFF0A84FF), Color(0xF21C1C1E), Color(0x40FFFFFF), true)

val LocalPalette = staticCompositionLocalOf { Light }

@Composable
fun KeepsakeTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPalette provides if (isSystemInDarkTheme()) Dark else Light, content = content)
}

@Composable
fun Label(
    text: String, modifier: Modifier = Modifier, size: Int = 17, weight: FontWeight = FontWeight.Normal,
    color: Color = LocalPalette.current.text, maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text, modifier, TextStyle(color = color, fontSize = size.sp, fontWeight = weight, letterSpacing = (-0.3).sp),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

/** Tap without the Material ripple, the way iOS controls behave. */
@Composable
fun Modifier.tap(onClick: () -> Unit): Modifier =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)

@Composable
fun TextButton(text: String, modifier: Modifier = Modifier, bold: Boolean = false, color: Color = LocalPalette.current.accent, onClick: () -> Unit) {
    Label(text, modifier.bounce(onClick).padding(8.dp), 17, if (bold) FontWeight.SemiBold else FontWeight.Normal, color)
}

/** The grid icon in a header that opens the layout choices. */
@Composable
fun ViewButton(onClick: () -> Unit) {
    Icon(Glyph.Grid, Modifier.bounce(onClick).semantics { contentDescription = "View options" }.padding(8.dp), size = 22.dp)
}

/** The heart in a header corner that opens Favorites. */
@Composable
fun FavoritesButton(onClick: () -> Unit) {
    Icon(Glyph.Heart, Modifier.bounce(onClick).semantics { contentDescription = "Favorites" }.padding(8.dp), size = 22.dp)
}

/** The trash can in a header corner that opens the bin. */
@Composable
fun BinButton(onClick: () -> Unit) {
    Icon(Glyph.Trash, Modifier.bounce(onClick).semantics { contentDescription = "Recently deleted" }.padding(8.dp), size = 22.dp)
}

/** The small rounded button that floats over photos. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(50)).background(Color(0x99333336)).bounce(onClick).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Label(text, size = 15, weight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(modifier.clip(RoundedCornerShape(50)).background(p.bar).border(0.5.dp, p.separator, RoundedCornerShape(50)).padding(3.dp)) {
        options.forEachIndexed { i, option ->
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(animateColorAsState(if (i == selected) p.accent else Color.Transparent, label = "segment").value)
                    .tap { onSelect(i) }.padding(horizontal = 18.dp, vertical = 7.dp),
                Alignment.Center,
            ) { Label(option, size = 13, weight = FontWeight.SemiBold, color = if (i == selected) Color.White else p.text) }
        }
    }
}

@Composable
fun ActionSheet(title: String, actions: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        Appear(fadeIn(), Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().background(Color(0x66000000)).tap(onDismiss)) }
        Appear(slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it }) {
            Column(Modifier.navigationBarsPadding().padding(10.dp), Arrangement.spacedBy(8.dp)) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card).tap {}) {
                    Label(title, Modifier.align(Alignment.CenterHorizontally).padding(12.dp), 13, color = p.secondary)
                    actions.forEach { (name, run) ->
                        Box(
                            Modifier.fillMaxWidth().tap { onDismiss(); run() }.padding(vertical = if (actions.size > 4) 10.dp else 16.dp),
                            Alignment.Center,
                        ) { Label(name, size = 20, color = if (name.startsWith("Delete")) Color(0xFFFF3B30) else p.accent) }
                    }
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card).bounce(onDismiss).padding(16.dp), Alignment.Center) {
                    Label("Cancel", size = 20, weight = FontWeight.SemiBold, color = p.accent)
                }
            }
        }
    }
}
