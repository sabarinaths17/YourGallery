package dev.keepsake.gallery.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How photo grids look. Shared by every grid and remembered between launches. */
object GridOptions {
    val sizes = listOf(1 to "Single", 3 to "Large", 4 to "Medium", 5 to "Small", 7 to "Smaller", 9 to "Tiny")
    private const val DEFAULT = 5

    var columns by mutableIntStateOf(DEFAULT)
        private set
    var fullPhoto by mutableStateOf(false)
        private set
    var menuOpen by mutableStateOf(false)

    private fun prefs(context: Context) = context.getSharedPreferences("grid", Context.MODE_PRIVATE)

    fun load(context: Context) {
        columns = prefs(context).getInt("columns", DEFAULT)
        fullPhoto = prefs(context).getBoolean("fullPhoto", false)
    }

    fun setColumns(context: Context, value: Int) {
        columns = value
        prefs(context).edit().putInt("columns", value).apply()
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
