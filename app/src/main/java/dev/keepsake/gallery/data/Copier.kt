package dev.keepsake.gallery.data

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where a copy goes: an existing album's folder, or a new album by name. */
class Destination(val path: String?, val name: String)

object Copier {
    /** Copies photos and videos into an album, keeping their date. Returns the ones that were copied. */
    suspend fun copy(context: Context, items: List<Media>, to: Destination): List<Media> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        items.filter { m ->
            val folder = (to.path ?: ((if (m.isVideo) "Movies/" else "Pictures/") + to.name + "/")).let { if (it.endsWith("/")) it else "$it/" }
            val table = if (m.isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, m.name.ifEmpty { "copy" })
                put(MediaStore.MediaColumns.MIME_TYPE, resolver.getType(m.uri) ?: if (m.isVideo) "video/mp4" else "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
                put(MediaStore.MediaColumns.DATE_TAKEN, m.taken)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val target = runCatching { resolver.insert(table, values) }.getOrNull() ?: return@filter false
            val ok = runCatching {
                resolver.openInputStream(m.uri)!!.use { input -> resolver.openOutputStream(target)!!.use { input.copyTo(it) } }
                resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                true
            }.getOrDefault(false)
            if (!ok) runCatching { resolver.delete(target, null, null) }
            ok
        }
    }
}
