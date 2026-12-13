package dev.keepsake.gallery.ml

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.File

private const val PACK_ID = "keepsake"
private const val PACK_NAME = "YourGallery"
private const val TRAY = "tray.png"

/** Builds the sticker pack in the sizes WhatsApp accepts: 512px WebP, at most 100 KB, 3 to 30 per pack. */
object WhatsApp {
    const val MINIMUM = 3
    private const val MAXIMUM = 30

    fun dir(context: Context) = File(context.filesDir, "whatsapp").apply { mkdirs() }

    fun installed(context: Context): String? = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull {
        context.packageManager.getLaunchIntentForPackage(it) != null
    }

    private fun signature(context: Context) =
        Stickers.list(context).take(MAXIMUM).joinToString { "${it.name}:${Stickers.effectOf(context, it)}" }

    /**
     * Rebuilds a pack that was added earlier if the stickers or their effects have changed since.
     * The new tray file gives the pack a new version number, which tells WhatsApp to reload it.
     */
    fun refresh(context: Context) {
        val built = File(context.filesDir, "whatsapp.signature")
        if (built.exists() && built.readText() != signature(context)) build(context)
    }

    /** Converts the newest stickers. Slow enough to run off the main thread. */
    @Synchronized
    fun build(context: Context) {
        val files = Stickers.list(context).take(MAXIMUM)
        val out = dir(context)
        out.listFiles()?.forEach { it.delete() }
        files.forEachIndexed { i, file ->
            val cut = Stickers.load(file) ?: return@forEachIndexed
            val styled = Stickers.render(cut, Stickers.effectOf(context, file))
            File(out, "s${i + 1}.webp").writeBytes(encode(styled))
            if (i == 0) File(out, TRAY).outputStream().use { fit(styled, 96, 92).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        File(context.filesDir, "whatsapp.signature").writeText(signature(context))
    }

    fun addIntent(context: Context, target: String): Intent =
        Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
            .setPackage(target)
            .putExtra("sticker_pack_id", PACK_ID)
            .putExtra("sticker_pack_authority", "${context.packageName}.stickers")
            .putExtra("sticker_pack_name", PACK_NAME)

    private fun fit(source: Bitmap, canvasSize: Int, content: Int): Bitmap {
        val out = Bitmap.createBitmap(canvasSize, canvasSize, Bitmap.Config.ARGB_8888)
        val scale = content.toFloat() / maxOf(source.width, source.height)
        val w = source.width * scale
        val h = source.height * scale
        val left = (canvasSize - w) / 2
        val top = (canvasSize - h) / 2
        Canvas(out).drawBitmap(source, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    @Suppress("DEPRECATION")
    private fun encode(source: Bitmap): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        var content = 480
        while (true) {
            val image = fit(source, 512, content)
            for (quality in 90 downTo 30 step 15) {
                val bytes = ByteArrayOutputStream().also { image.compress(format, quality, it) }.toByteArray()
                if (bytes.size <= 100_000 || (content <= 240 && quality <= 30)) return bytes
            }
            content -= 60
        }
    }
}

/** WhatsApp reads the pack through this provider. Only apps holding WhatsApp's permission can. */
class StickerProvider : ContentProvider() {
    override fun onCreate() = true

    private fun stickers() = WhatsApp.dir(context!!).listFiles { f -> f.extension == "webp" }
        ?.sortedBy { it.name.drop(1).substringBefore('.').toInt() }.orEmpty()

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor? {
        val parts = uri.pathSegments
        return when (parts.firstOrNull()) {
            "metadata" -> MatrixCursor(
                arrayOf(
                    "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
                    "android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email",
                    "sticker_pack_publisher_website", "sticker_pack_privacy_policy_website",
                    "sticker_pack_license_agreement_website", "image_data_version",
                    "whatsapp_will_not_cache_this_pack", "animated_sticker_pack",
                )
            ).apply {
                val version = File(WhatsApp.dir(context!!), TRAY).lastModified()
                if (parts.size == 1 || parts[1] == PACK_ID)
                    addRow(arrayOf<Any>(PACK_ID, PACK_NAME, PACK_NAME, TRAY, "", "", "", "", "", "", version.toString(), 0, 0))
            }
            "stickers" -> MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text")).apply {
                if (parts.getOrNull(1) == PACK_ID) stickers().forEach { addRow(arrayOf<Any>(it.name, "🙂", "Photo sticker")) }
            }
            else -> null
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val parts = uri.pathSegments
        if (parts.size != 3 || parts[0] != "stickers_asset" || parts[1] != PACK_ID) return null
        // Serve only files that are really in the pack folder.
        val file = WhatsApp.dir(context!!).listFiles()?.firstOrNull { it.name == parts[2] } ?: return null
        return AssetFileDescriptor(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun getType(uri: Uri): String? = when (uri.pathSegments.firstOrNull()) {
        "metadata" -> "vnd.android.cursor.dir/vnd.${context!!.packageName}.stickers.metadata"
        "stickers" -> "vnd.android.cursor.dir/vnd.${context!!.packageName}.stickers.stickers"
        "stickers_asset" -> if (uri.lastPathSegment == TRAY) "image/png" else "image/webp"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}
