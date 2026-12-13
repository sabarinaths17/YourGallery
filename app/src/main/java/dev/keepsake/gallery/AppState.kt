package dev.keepsake.gallery

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.keepsake.gallery.data.Images
import dev.keepsake.gallery.data.Indexed
import dev.keepsake.gallery.data.Media
import dev.keepsake.gallery.data.MediaRepo
import dev.keepsake.gallery.data.Store
import dev.keepsake.gallery.ml.Vision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppState(private val context: Context) {
    val scope: CoroutineScope = MainScope()
    private val store = Store(context)

    var granted by mutableStateOf(false)
    var media by mutableStateOf(emptyList<Media>())
        private set
    var trash by mutableStateOf(emptyList<Media>())
        private set
    var favorites by mutableStateOf(emptySet<Long>())
        private set
    var index by mutableStateOf(emptyMap<Long, Indexed>())
        private set
    var indexing by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    private var indexJob: Job? = null

    init {
        // Fetch the cutout model up front so the first press-and-hold works.
        scope.launch { Vision.prepareCutout(context) }
    }

    fun refresh() {
        if (!granted) return
        scope.launch {
            media = MediaRepo.load(context)
            trash = MediaRepo.load(context, trashed = true)
            favorites = withContext(Dispatchers.IO) { store.favorites() }
            startIndexing()
        }
    }

    fun toggleFavorite(m: Media) {
        val on = m.id !in favorites
        favorites = if (on) favorites + m.id else favorites - m.id
        scope.launch(Dispatchers.IO) { store.setFavorite(m.id, on) }
    }

    /** Reads text and counts faces in photos not yet seen. Resumes where it stopped. */
    private fun startIndexing() {
        if (indexJob?.isActive == true) return
        indexJob = scope.launch {
            val known = withContext(Dispatchers.IO) { store.index() }
            index = known
            val todo = media.asReversed().filter { !it.isVideo && known[it.id]?.modified != it.modified }
            val done = HashMap(known)
            for ((n, m) in todo.withIndex()) {
                indexing = n to todo.size
                val item = withContext(Dispatchers.Default) {
                    val bitmap = Images.decode(context, m.uri, 1600) ?: return@withContext null
                    runCatching {
                        Indexed(m.modified, Vision.readText(bitmap).joinToString("\n") { it.text }, Vision.countFaces(bitmap))
                    }.getOrNull().also { bitmap.recycle() }
                } ?: continue
                withContext(Dispatchers.IO) { store.putIndex(m.id, item) }
                done[m.id] = item
                if (n % 20 == 0) index = HashMap(done)
                delay(30)
            }
            index = done
            indexing = null
        }
    }
}
