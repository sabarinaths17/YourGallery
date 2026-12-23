package dev.keepsake.gallery.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Thin line icons on a 24x24 grid, drawn for this app. */
enum class Glyph(val data: String) {
    Library("M4 6h16a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z M3 16l5-5 4 4 3-3 6 6 M16 9.5h.1"),
    Albums("M4 9h16v11H4z M6 6h12 M8 3h8"),
    Sticker("M20 12a8 8 0 1 1-8-8c0 5 3 8 8 8z M12 4l8 8 M8.5 13h.1 M12 16c-1.3 0-2.4-.5-3-1.300"),
    Search("M10.5 4a6.500 6.500 0 1 1 0 13a6.500 6.500 0 1 1 0-13z M15.500 15.500L21 21"),
    Heart("M12 20C5 15 3 12 3 8.500C3 6 5 4 7.500 4C9.500 4 11 5 12 7C13 5 14.500 4 16.500 4C19 4 21 6 21 8.500C21 12 19 15 12 20z"),
    Trash("M4 7h16 M9 7V4h6v3 M6 7l1 13h10l1-13 M10 11v5 M14 11v5"),
    Share("M12 15V3 M8 7l4-4 4 4 M8 10H6v11h12V10h-2"),
    Info("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z M12 11v6 M12 7.500h.1"),
    Back("M15 4L7 12l8 8"),
    Chevron("M9 5l7 7-7 7"),
    TextScan("M4 8V4h4 M16 4h4v4 M20 16v4h-4 M8 20H4v-4 M8 9h8 M8 12h8 M8 15h5"),
    Check("M5 13l4 4L19 7"),
    Play("M8 5l11 7-11 7z"),
    More("M5 10.800a1.200 1.200 0 1 1 0 2.400a1.200 1.200 0 1 1 0-2.400z M12 10.800a1.200 1.200 0 1 1 0 2.400a1.200 1.200 0 1 1 0-2.400z M19 10.800a1.200 1.200 0 1 1 0 2.400a1.200 1.200 0 1 1 0-2.400z"),
    Grid("M4 4h6.5v6.5H4z M13.5 4H20v6.5h-6.5z M4 13.5h6.5V20H4z M13.5 13.5H20V20h-6.5z"),
}

@Composable
fun Icon(glyph: Glyph, modifier: Modifier = Modifier, color: Color = LocalPalette.current.accent, size: Dp = 26.dp, filled: Boolean = false) {
    val path = remember(glyph) { PathParser().parsePathString(glyph.data).toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, color, style = if (filled) Fill else Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
