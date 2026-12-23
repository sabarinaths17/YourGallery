package dev.keepsake.gallery.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Media(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val name: String,
    val taken: Long,
    val modified: Long,
    val width: Int,
    val height: Int,
    val size: Long,
    val bucket: String,
    val path: String,
    val duration: Long,
    /** When an item was moved to the in-app bin, in milliseconds; 0 if not binned. */
    val expires: Long = 0,
)

object MediaRepo {
    suspend fun load(context: Context, trashed: Boolean = false): List<Media> = withContext(Dispatchers.IO) {
        if (trashed && Build.VERSION.SDK_INT < 30) return@withContext emptyList()
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val columns = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.DATE_EXPIRES,
        )
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (1,3)")
            if (Build.VERSION.SDK_INT >= 30 && trashed) putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        val out = ArrayList<Media>()
        context.contentResolver.query(collection, columns, args, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val video = c.getInt(1) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val taken = c.getLong(3).takeIf { it > 0 } ?: (c.getLong(4) * 1000)
                out += Media(
                    id, ContentUris.withAppendedId(base, id), video, c.getString(2) ?: "", taken, c.getLong(5),
                    c.getInt(6), c.getInt(7), c.getLong(8), c.getString(9) ?: "Other", c.getString(10) ?: "", c.getLong(11), if (trashed) c.getLong(12) * 1000 else 0,
                )
            }
        }
        // Trash: most recently binned first (it has the most time left).
        if (trashed) out.sortByDescending { it.expires } else out.sortBy { it.taken }
        out
    }
}

object Images {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 5).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val thumbs = Dispatchers.IO.limitedParallelism(4)

    fun cached(m: Media, px: Int): Bitmap? = cache.get("${m.id}:${m.modified}:$px")

    suspend fun thumbnail(context: Context, m: Media, px: Int): Bitmap? = withContext(thumbs) {
        cached(m, px) ?: runCatching { context.contentResolver.loadThumbnail(m.uri, Size(px, px), null) }
            .getOrNull()?.also { cache.put("${m.id}:${m.modified}:$px", it) }
    }

    /** Decodes a software bitmap whose longest side is at most [max] pixels. */
    suspend fun decode(context: Context, uri: Uri, max: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > max) {
                    val s = max.toFloat() / longest
                    d.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
                }
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()
    }
}
