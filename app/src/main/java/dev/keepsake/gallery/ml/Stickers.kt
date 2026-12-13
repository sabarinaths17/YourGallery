package dev.keepsake.gallery.ml

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

enum class Effect(val label: String) { Original("Original"), Outline("Outline"), Comic("Comic"), Puffy("Puffy"), Mono("Mono") }

object Stickers {
    private fun dir(context: Context) = File(context.filesDir, "stickers").apply { mkdirs() }

    fun list(context: Context): List<File> = dir(context).listFiles()?.sortedByDescending { it.name }.orEmpty()

    fun load(file: File): Bitmap? = BitmapFactory.decodeFile(file.path)

    private fun prefs(context: Context) = context.getSharedPreferences("stickers", Context.MODE_PRIVATE)

    fun effectOf(context: Context, file: File): Effect =
        Effect.entries.firstOrNull { it.name == prefs(context).getString(file.name, null) } ?: Effect.Original

    fun setEffect(context: Context, file: File, effect: Effect) = prefs(context).edit().putString(file.name, effect.name).apply()

    /** A throwaway copy for sharing, so it does not show up as a new sticker. */
    fun temp(context: Context, bitmap: Bitmap): File {
        val dir = File(context.filesDir, "shared").apply { mkdirs() }
        dir.listFiles()?.sortedByDescending { it.name }?.drop(5)?.forEach { it.delete() }
        val file = File(dir, "${System.currentTimeMillis()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** Opens a new Instagram Story with the picture on it. Returns false if Instagram won't take it. */
    fun instagramStory(context: Context, bitmap: Bitmap): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", temp(context, bitmap))
        context.grantUriPermission("com.instagram.android", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(
            Intent("com.instagram.share.ADD_TO_STORY").setPackage("com.instagram.android").setType("image/png")
                .putExtra("interactive_asset_uri", uri)
                .putExtra("top_background_color", "#5856D6")
                .putExtra("bottom_background_color", "#FF9500")
                .putExtra("source_application", context.packageName)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }.isSuccess

    fun save(context: Context, bitmap: Bitmap): File {
        val file = File(dir(context), "${System.currentTimeMillis()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    fun render(source: Bitmap, effect: Effect): Bitmap {
        val longest = maxOf(source.width, source.height)
        val cut = if (longest <= 1200) source else
            Bitmap.createScaledBitmap(source, source.width * 1200 / longest, source.height * 1200 / longest, true)
        val border = (maxOf(cut.width, cut.height) * 0.035f).coerceAtLeast(4f)
        val pad = (border * 2.5f).toInt()
        val out = Bitmap.createBitmap(cut.width + pad * 2, cut.height + pad * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val alpha = cut.extractAlpha()
        fun ring(radius: Float, color: Int) {
            paint.color = color
            for (i in 0 until 36) {
                val a = i * Math.PI / 18
                canvas.drawBitmap(alpha, pad + (radius * cos(a)).toFloat(), pad + (radius * sin(a)).toFloat(), paint)
            }
        }
        when (effect) {
            Effect.Outline -> ring(border, Color.WHITE)
            Effect.Comic -> { ring(border * 1.7f, Color.BLACK); ring(border, Color.WHITE) }
            Effect.Puffy -> {
                paint.setShadowLayer(border * 1.4f, 0f, border, 0x66000000)
                paint.color = Color.WHITE
                canvas.drawBitmap(alpha, pad.toFloat(), pad.toFloat(), paint)
                paint.clearShadowLayer()
                ring(border * 0.8f, Color.WHITE)
            }
            else -> Unit
        }
        paint.color = Color.BLACK
        if (effect == Effect.Mono) paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        if (effect == Effect.Comic) paint.colorFilter = ColorMatrixColorFilter(
            ColorMatrix().apply {
                setSaturation(1.7f)
                postConcat(ColorMatrix(floatArrayOf(1.25f, 0f, 0f, 0f, -24f, 0f, 1.25f, 0f, 0f, -24f, 0f, 0f, 1.25f, 0f, -24f, 0f, 0f, 0f, 1f, 0f)))
            }
        )
        canvas.drawBitmap(cut, pad.toFloat(), pad.toFloat(), paint)
        alpha.recycle()
        return out
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, "Share"))
    }

    /** Writes a PNG into Pictures/YourGallery so it shows up in the library. */
    fun export(context: Context, bitmap: Bitmap): Boolean = runCatching {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "YourGallery_${System.currentTimeMillis()}.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/YourGallery")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.isSuccess
}
