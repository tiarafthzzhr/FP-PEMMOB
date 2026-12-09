package com.snapmap.app.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.max

/** Satu titik di poster rute: nomor urut, judul, waktu, dan thumbnail. */
data class PosterStop(val number: Int, val title: String, val timeText: String, val thumbPath: String?)

/** Data teks untuk kartu polaroid / poster lokasi satu entri. */
data class EntryPosterData(
    val photoPath: String,
    val title: String,
    val place: String?,
    val dateText: String,
    val extraText: String?,
)

/** Data poster rute trip. */
data class TripPosterData(
    val title: String,
    val dateText: String,
    val photoCount: Int,
    val distanceText: String,
    val stepsText: String,
    val stops: List<PosterStop>,
)

/**
 * Menggambar kartu bagikan (polaroid / poster) ke Bitmap memakai Canvas Android.
 * Semua fungsi berat: panggil dari Dispatchers.Default / IO, bukan main thread.
 */
object PosterRenderer {
    private const val W = 1080
    private val TEAL = Color.parseColor("#C2185B") // berry pink
    private val TEAL_LIGHT = Color.parseColor("#FF6FAE")
    private val ORANGE = Color.parseColor("#FF3D8B") // hot pink
    private val INK = Color.parseColor("#1C1917")
    private val MUTED = Color.parseColor("#78716C")
    private val PAPER = Color.parseColor("#FAFAF9")

    // ---------------- Polaroid ----------------

    /** Kartu polaroid 1080×1350 (rasio 4:5, pas untuk feed Instagram). */
    fun polaroid(data: EntryPosterData, appLabel: String): Bitmap {
        val h = 1350
        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, W.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, W.toFloat(), h.toFloat(), Color.parseColor("#CCFBF1"), Color.parseColor("#FFEDD5"), Shader.TileMode.CLAMP)
        })
        drawConfettiDots(c, h)

        // Kartu putih sedikit miring, seperti foto yang ditempel
        val card = RectF(110f, 120f, 970f, 1210f)
        c.save()
        c.rotate(-2.5f, card.centerX(), card.centerY())
        c.drawRoundRect(RectF(card).apply { offset(10f, 16f) }, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(45, 0, 0, 0) })
        c.drawRoundRect(card, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val photoRect = RectF(card.left + 40f, card.top + 40f, card.right - 40f, card.top + 40f + 780f)
        decodeSampled(data.photoPath, 1100)?.let { drawCenterCrop(c, it, photoRect, 4f) }
            ?: c.drawRect(photoRect, Paint().apply { color = Color.LTGRAY })

        var y = photoRect.bottom + 34f
        y += drawText(c, data.title, photoRect.left, y, photoRect.width(), 54f, INK, bold = true, maxLines = 2)
        data.place?.let { y += 8f + drawText(c, "📍 $it", photoRect.left, y + 8f, photoRect.width(), 34f, TEAL, bold = true, maxLines = 1) }
        val meta = listOfNotNull(data.dateText, data.extraText).joinToString("  ·  ")
        drawText(c, meta, photoRect.left, y + 12f, photoRect.width(), 28f, MUTED, maxLines = 1)
        c.restore()

        // Selotip di atas kartu
        c.save()
        c.rotate(-8f, W / 2f, 120f)
        c.drawRect(W / 2f - 120f, 92f, W / 2f + 120f, 150f, Paint().apply { color = Color.argb(150, 253, 186, 116) })
        c.restore()

        drawFooter(c, h, appLabel, INK)
        return bmp
    }

    // ---------------- Poster lokasi (satu entri + peta) ----------------

    /** Poster 1080×1920 (ukuran story): foto di atas, peta lokasi di bawah. */
    fun entryMapPoster(data: EntryPosterData, map: Bitmap, appLabel: String): Bitmap {
        val h = 1920
        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(PAPER)
        val photoRect = RectF(0f, 0f, W.toFloat(), 1000f)
        decodeSampled(data.photoPath, 1400)?.let { drawCenterCrop(c, it, photoRect, 0f) }
        c.drawRect(0f, 560f, W.toFloat(), 1000f, Paint().apply {
            shader = LinearGradient(0f, 560f, 0f, 1000f, Color.TRANSPARENT, Color.argb(200, 0, 0, 0), Shader.TileMode.CLAMP)
        })
        val tH = measureText(data.title, 960f, 72f, bold = true, maxLines = 2)
        drawText(c, data.title, 60f, 940f - tH - 50f, 960f, 72f, Color.WHITE, bold = true, maxLines = 2)
        drawText(c, data.dateText, 60f, 940f - 46f, 960f, 32f, Color.argb(230, 255, 255, 255), maxLines = 1)

        val mapRect = RectF(60f, 1060f, 1020f, 1640f)
        drawCardShadow(c, mapRect, 36f)
        drawCenterCrop(c, map, mapRect, 36f)
        drawBorder(c, mapRect, 36f)

        var y = 1680f
        data.place?.let { y += drawText(c, "📍 $it", 60f, y, 960f, 40f, TEAL, bold = true, maxLines = 2) + 8f }
        data.extraText?.let { drawText(c, it, 60f, y, 960f, 30f, MUTED, maxLines = 1) }
        drawFooter(c, h, appLabel, INK)
        return bmp
    }

    // ---------------- Poster rute trip ----------------

    /** Poster rute 1080×1920: judul, peta rute (gaya Google Maps), statistik, dan daftar tempat. */
    fun tripRoutePoster(data: TripPosterData, map: Bitmap, appLabel: String, moreText: (Int) -> String): Bitmap {
        val h = 1920
        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(PAPER)
        c.drawRect(0f, 0f, W.toFloat(), 760f, Paint().apply {
            shader = LinearGradient(0f, 0f, W.toFloat(), 760f, TEAL, TEAL_LIGHT, Shader.TileMode.CLAMP)
        })

        val titleH = drawText(c, data.title, 60f, 70f, 960f, 68f, Color.WHITE, bold = true, maxLines = 2)
        drawText(c, data.dateText, 60f, 70f + titleH + 10f, 960f, 32f, Color.argb(225, 255, 255, 255), maxLines = 1)

        val mapTop = 70f + titleH + 80f
        val mapRect = RectF(60f, mapTop, 1020f, mapTop + 860f)
        drawCardShadow(c, mapRect, 40f)
        drawCenterCrop(c, map, mapRect, 40f)
        drawBorder(c, mapRect, 40f)

        // Statistik dalam 3 kapsul
        val stats = listOf("📷 ${data.photoCount}", "📏 ${data.distanceText}", "👣 ${data.stepsText}")
        val pillW = (960f - 2 * 20f) / 3
        val pillTop = mapRect.bottom + 36f
        stats.forEachIndexed { i, s ->
            val r = RectF(60f + i * (pillW + 20f), pillTop, 60f + i * (pillW + 20f) + pillW, pillTop + 90f)
            c.drawRoundRect(r, 45f, 45f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            drawBorder(c, r, 45f, Color.parseColor("#E7E5E4"))
            val p = textPaint(32f, INK, bold = true)
            val text = TextUtils.ellipsize(s, p, r.width() - 30f, TextUtils.TruncateAt.END).toString()
            c.drawText(text, r.centerX() - p.measureText(text) / 2, r.centerY() + 12f, p)
        }

        // Daftar tempat (maks. 4 baris agar muat)
        var y = pillTop + 130f
        val shown = data.stops.take(MAX_STOPS)
        shown.forEach { stop ->
            drawStopRow(c, stop, y, isFirst = stop == data.stops.first(), isLast = stop == data.stops.last())
            y += 120f
        }
        if (data.stops.size > MAX_STOPS) {
            drawText(c, moreText(data.stops.size - MAX_STOPS), 60f, y, 960f, 28f, MUTED, maxLines = 1)
        }
        drawFooter(c, h, appLabel, INK)
        return bmp
    }

    private fun drawStopRow(c: Canvas, stop: PosterStop, top: Float, isFirst: Boolean, isLast: Boolean) {
        val color = RouteStyle.pinColor(isFirst, isLast)
        val cx = 100f
        val cy = top + 50f
        c.drawCircle(cx, cy, 34f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        val np = textPaint(32f, Color.WHITE, bold = true)
        val n = stop.number.toString()
        c.drawText(n, cx - np.measureText(n) / 2, cy + 11f, np)

        val thumb = RectF(160f, top, 260f, top + 100f)
        stop.thumbPath?.let { decodeSampled(it, 200) }?.let { drawCenterCrop(c, it, thumb, 20f) }
            ?: c.drawRoundRect(thumb, 20f, 20f, Paint().apply { this.color = Color.LTGRAY })
        drawText(c, stop.title, 290f, top + 8f, 730f, 34f, INK, bold = true, maxLines = 1)
        drawText(c, stop.timeText, 290f, top + 56f, 730f, 26f, MUTED, maxLines = 1)
    }

    // ---------------- Helper gambar ----------------

    private fun drawFooter(c: Canvas, h: Int, label: String, color: Int) {
        val p = textPaint(28f, color, bold = true).apply { alpha = 150 }
        val text = "📍 $label"
        c.drawText(text, W / 2f - p.measureText(text) / 2, h - 50f, p)
    }

    private fun drawConfettiDots(c: Canvas, h: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val colors = intArrayOf(Color.argb(70, 15, 118, 110), Color.argb(70, 249, 115, 22), Color.argb(60, 255, 255, 255))
        // Pola titik deterministik (tanpa Random) agar hasil sama setiap kali dibuat
        for (i in 0 until 40) {
            p.color = colors[i % colors.size]
            val x = (i * 263 % W).toFloat()
            val y = (i * 157 % h).toFloat()
            c.drawCircle(x, y, (6 + i % 4 * 4).toFloat(), p)
        }
    }

    private fun drawCardShadow(c: Canvas, r: RectF, radius: Float) {
        c.drawRoundRect(RectF(r).apply { offset(0f, 14f) }, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(40, 0, 0, 0) })
    }

    private fun drawBorder(c: Canvas, r: RectF, radius: Float, color: Int = Color.WHITE) {
        c.drawRoundRect(r, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 6f; this.color = color
        })
    }

    /** Gambar [src] memenuhi [dst] (center-crop) dengan sudut membulat. */
    fun drawCenterCrop(c: Canvas, src: Bitmap, dst: RectF, radius: Float) {
        val scale = max(dst.width() / src.width, dst.height() / src.height)
        val cropW = (dst.width() / scale).toInt().coerceAtMost(src.width)
        val cropH = (dst.height() / scale).toInt().coerceAtMost(src.height)
        val left = (src.width - cropW) / 2
        val top = (src.height - cropH) / 2
        c.save()
        if (radius > 0f) c.clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
        c.drawBitmap(src, Rect(left, top, left + cropW, top + cropH), dst, Paint(Paint.FILTER_BITMAP_FLAG))
        c.restore()
    }

    /** Teks dengan word-wrap; mengembalikan tinggi yang dipakai. */
    private fun drawText(c: Canvas, text: String, x: Float, y: Float, width: Float, size: Float, color: Int, bold: Boolean = false, maxLines: Int = 3): Float {
        val layout = layout(text, width, textPaint(size, color, bold), maxLines)
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
        return layout.height.toFloat()
    }

    private fun measureText(text: String, width: Float, size: Float, bold: Boolean, maxLines: Int): Float =
        layout(text, width, textPaint(size, INK, bold), maxLines).height.toFloat()

    private fun layout(text: String, width: Float, paint: TextPaint, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.05f)
            .build()

    private fun textPaint(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    /** Decode foto dengan subsampling agar hemat memori (foto sudah diputar sesuai EXIF saat disimpan). */
    fun decodeSampled(path: String, maxSide: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    const val MAX_STOPS = 4
}
