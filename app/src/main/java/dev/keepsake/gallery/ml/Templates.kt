package dev.keepsake.gallery.ml

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

/** Where the cutout sits: centre as a fraction of the canvas, size relative to the default fit. */
data class Placement(val x: Float = 0.5f, val y: Float = 0.55f, val scale: Float = 1f)

enum class Template(val label: String, val caption: String) {
    Poster("Poster", "THE ONE AND ONLY"),
    Magazine("Cover", "ICON"),
    Instant("Instant", "good times"),
    Card("Player card", "MVP"),
    Birthday("Birthday", "Happy Birthday!"),
    Wanted("Wanted", "WANTED"),
    Sunset("Sunset", "golden hour"),
    Plain("Studio", "");

    fun draw(canvas: Canvas, w: Float, h: Float, cut: Bitmap, at: Placement, text: String) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fun fill(top: String, bottom: String) {
            p.shader = LinearGradient(0f, 0f, 0f, h, Color.parseColor(top), Color.parseColor(bottom), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, p)
            p.shader = null
        }
        fun title(y: Float, size: Float, color: Int, face: Typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)) {
            p.color = color; p.typeface = face; p.textAlign = Paint.Align.CENTER; p.textSize = w * size
            val width = p.measureText(text)
            if (width > w * 0.9f) p.textSize *= w * 0.9f / width
            canvas.drawText(text, w / 2, h * y, p)
        }
        fun person() {
            val fit = minOf(w * 0.85f / cut.width, h * 0.7f / cut.height) * at.scale
            val cw = cut.width * fit
            val ch = cut.height * fit
            p.color = Color.BLACK
            canvas.drawBitmap(cut, null, RectF(w * at.x - cw / 2, h * at.y - ch / 2, w * at.x + cw / 2, h * at.y + ch / 2), p)
        }
        fun frame(color: Int, inset: Float, stroke: Float) {
            p.style = Paint.Style.STROKE; p.strokeWidth = w * stroke; p.color = color
            canvas.drawRect(w * inset, w * inset, w - w * inset, h - w * inset, p)
            p.style = Paint.Style.FILL
        }
        val serif = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        val hand = Typeface.create("cursive", Typeface.BOLD)
        when (this) {
            Poster -> { fill("#FF5F6D", "#FFC371"); title(0.2f, 0.3f, 0x55FFFFFF); person(); title(0.93f, 0.085f, Color.WHITE) }
            Magazine -> { fill("#141E30", "#243B55"); title(0.2f, 0.36f, Color.parseColor("#FF2D55"), serif); person(); frame(Color.WHITE, 0.035f, 0.006f) }
            Instant -> {
                canvas.drawColor(Color.parseColor("#FAF8F2"))
                val photo = RectF(w * 0.06f, w * 0.06f, w * 0.94f, h * 0.8f)
                p.color = Color.parseColor("#9FD3E0"); canvas.drawRect(photo, p)
                canvas.save(); canvas.clipRect(photo); person(); canvas.restore()
                title(0.91f, 0.11f, Color.parseColor("#222222"), hand)
            }
            Card -> {
                fill("#0F2027", "#2C5364"); p.color = Color.parseColor("#D4AF37")
                canvas.drawCircle(w / 2, h * 0.45f, w * 0.38f, p); person()
                p.color = Color.parseColor("#D4AF37"); canvas.drawRect(0f, h * 0.82f, w, h * 0.94f, p)
                title(0.905f, 0.1f, Color.BLACK); frame(Color.parseColor("#D4AF37"), 0.03f, 0.02f)
            }
            Birthday -> {
                fill("#A18CD1", "#FBC2EB")
                val colors = intArrayOf(Color.YELLOW, Color.WHITE, Color.CYAN, Color.parseColor("#FF375F"))
                for (i in 0 until 70) {
                    p.color = colors[i % 4]
                    canvas.drawCircle((i * 137 % 100) / 100f * w, (i * 61 % 100) / 100f * h, w * (0.006f + (i % 3) * 0.004f), p)
                }
                person(); title(0.13f, 0.13f, Color.WHITE, hand)
            }
            Wanted -> {
                fill("#E8D3A2", "#C9A66B"); title(0.15f, 0.2f, Color.parseColor("#3B2414"), serif); person()
                frame(Color.parseColor("#3B2414"), 0.04f, 0.012f)
            }
            Sunset -> {
                fill("#2B1055", "#FF7E5F"); p.color = Color.parseColor("#FFD36E")
                canvas.drawCircle(w / 2, h * 0.5f, w * 0.34f, p); person(); title(0.93f, 0.1f, Color.WHITE, hand)
            }
            Plain -> { fill("#F5F5F7", "#D1D1D6"); person(); if (text.isNotEmpty()) title(0.93f, 0.08f, Color.DKGRAY) }
        }
    }
}
