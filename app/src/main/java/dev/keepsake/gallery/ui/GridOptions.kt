package dev.keepsake.gallery.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class GridKind { Photos, Albums, Stickers }

/** How the grids look. Remembered between launches; photo grids everywhere share one setting. */
object GridOptions {
    private val sizes = listOf(1 to "Single", 3 to "Large", 4 to "Medium", 5 to "Small", 7 to "Smaller", 9 to "Tiny")
    private val albumSizes = listOf(2 to "Large", 3 to "Medium", 4 to "Small")
    private val stickerSizes = listOf(2 to "Large", 3 to "Medium", 4 to "Small", 5 to "Tiny")

    var columns by mutableIntStateOf(5)
        private set
    var albumColumns by mutableIntStateOf(2)
        private set
    var stickerColumns by mutableIntStateOf(3)
        private set
    var fullPhoto by mutableStateOf(false)
        private set
    /** Which grid's choices are on screen, if any. */
    var menu by mutableStateOf<GridKind?>(null)

    private fun prefs(context: Context) = context.getSharedPreferences("grid", Context.MODE_PRIVATE)

    fun load(context: Context) {
        columns = prefs(context).getInt("columns", columns)
        albumColumns = prefs(context).getInt("albumColumns", albumColumns)
        stickerColumns = prefs(context).getInt("stickerColumns", stickerColumns)
        fullPhoto = prefs(context).getBoolean("fullPhoto", false)
    }

    fun sizesFor(kind: GridKind) = when (kind) {
        GridKind.Photos -> sizes
        GridKind.Albums -> albumSizes
        GridKind.Stickers -> stickerSizes
    }

    fun columnsFor(kind: GridKind) = when (kind) {
        GridKind.Photos -> columns
        GridKind.Albums -> albumColumns
        GridKind.Stickers -> stickerColumns
    }

    fun setColumns(context: Context, value: Int, kind: GridKind = GridKind.Photos) {
        val key = when (kind) {
            GridKind.Photos -> { columns = value; "columns" }
            GridKind.Albums -> { albumColumns = value; "albumColumns" }
            GridKind.Stickers -> { stickerColumns = value; "stickerColumns" }
        }
        prefs(context).edit().putInt(key, value).apply()
    }

    fun toggleFullPhoto(context: Context) {
        fullPhoto = !fullPhoto
        prefs(context).edit().putBoolean("fullPhoto", fullPhoto).apply()
    }

    /** One pinch: [larger] photos means one step fewer columns. */
    fun step(context: Context, larger: Boolean) {
        val at = sizes.indexOfFirst { it.first == columns }.coerceAtLeast(0)
        setColumns(context, sizes[(at + if (larger) -1 else 1).coerceIn(sizes.indices)].first)
    }
}
