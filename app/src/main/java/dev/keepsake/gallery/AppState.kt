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
    /** The in-app bin, newest first. These are hidden from everything else but still on the phone. */
    var trash by mutableStateOf(emptyList<Media>())
        private set
    private var all = emptyList<Media>()
    private var binned = emptyMap<Long, Long>()
    var favorites by mutableStateOf(emptySet<Long>())
        private set
    var pinned by mutableStateOf(emptySet<String>())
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
            all = MediaRepo.load(context)
            binned = withContext(Dispatchers.IO) {
                val saved = store.binned()
                // Forget photos that were deleted for good, here or in another app.
                val present = all.mapTo(HashSet()) { it.id }
                val gone = saved.keys.filter { it !in present }
                if (gone.isNotEmpty()) store.unbin(gone)
                saved - gone.toSet()
            }
            split()
            favorites = withContext(Dispatchers.IO) { store.favorites() }
            pinned = withContext(Dispatchers.IO) { store.pinned() }
            startIndexing()
        }
    }

    private fun split() {
        media = all.filter { it.id !in binned }
        trash = all.filter { it.id in binned }.map { it.copy(expires = binned.getValue(it.id)) }.sortedByDescending { it.expires }
    }

    /** Hides photos in the bin at once, with no system dialog. */
    fun moveToBin(list: List<Media>) {
        val now = System.currentTimeMillis()
        binned = binned + list.associate { it.id to now }
        split()
        scope.launch(Dispatchers.IO) { store.bin(list.map { it.id }, now) }
    }

    fun restore(list: List<Media>) {
        val ids = list.mapTo(HashSet()) { it.id }
        binned = binned - ids
        split()
        scope.launch(Dispatchers.IO) { store.unbin(ids) }
    }

    fun togglePin(album: String) {
        val on = album !in pinned
        pinned = if (on) pinned + album else pinned - album
        scope.launch(Dispatchers.IO) { store.setPinned(album, on) }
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
