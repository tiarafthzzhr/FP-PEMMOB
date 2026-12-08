package com.snapmap.app.ui.components.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max

/**
 * Menggambar ikon marker peta dengan Canvas:
 * - foto: thumbnail bulat berbingkai putih + "kerucut pandang" ke arah hadap kamera (azimuth)
 * - cluster: lingkaran berisi jumlah foto
 */
object MarkerIconFactory {

    /**
     * @param azimuth arah hadap kamera (0 = Utara). Null → tanpa kerucut.
     * @param fovDegrees lebar kerucut = field of view kamera.
     */
    fun photoMarker(
        context: Context,
        thumbnailPath: String,
        azimuth: Float?,
        fovDegrees: Float,
        accentColor: Int,
        selected: Boolean = false,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val photoSize = (if (selected) 58 else 46) * density
        val canvasSize = (photoSize * 2.4f).toInt()
        val center = canvasSize / 2f
        val bitmap = Bitmap.createBitmap(canvasSize, canvasSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1) Kerucut pandang. Sudut Canvas 0° = Timur & searah jarum jam, sedangkan azimuth 0° = Utara,
        //    sehingga sudut awal = azimuth − 90 − fov/2.
        if (azimuth != null) {
            val conePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    center, center, center,
                    intArrayOf(withAlpha(accentColor, 170), withAlpha(accentColor, 0)),
                    floatArrayOf(0.3f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            val oval = RectF(0f, 0f, canvasSize.toFloat(), canvasSize.toFloat())
            canvas.drawArc(oval, azimuth - 90f - fovDegrees / 2f, fovDegrees, true, conePaint)
        }

        // 2) Bayangan + bingkai putih
        val radius = photoSize / 2f
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) }
        canvas.drawCircle(center, center + 2 * density, radius + 3 * density, shadow)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (selected) accentColor else Color.WHITE }
        canvas.drawCircle(center, center, radius + 3 * density, border)

        // 3) Thumbnail dipotong bulat dengan BitmapShader
        val thumb = decodeThumb(thumbnailPath, photoSize.toInt())
        if (thumb != null) {
            val scale = photoSize / minOf(thumb.width, thumb.height)
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(center - thumb.width * scale / 2f, center - thumb.height * scale / 2f)
            }
            val shader = BitmapShader(thumb, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
            canvas.drawCircle(center, center, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader })
            thumb.recycle()
        } else {
            canvas.drawCircle(center, center, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor })
        }
        return bitmap
    }

    /** Marker cluster: lingkaran berwarna dengan cincin transparan dan angka jumlah foto. */
    fun clusterMarker(context: Context, count: Int, color: Int): Bitmap {
        val density = context.resources.displayMetrics.density
        val size = ((44 + minOf(count, 50) * 0.4f) * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2f
        canvas.drawCircle(c, c, c, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = withAlpha(color, 80) })
        canvas.drawCircle(c, c, c * 0.78f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
        canvas.drawCircle(c, c, c * 0.68f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            textSize = 15 * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val label = if (count > 99) "99+" else count.toString()
        canvas.drawText(label, c, c - (text.descent() + text.ascent()) / 2f, text)
        return bitmap
    }

    /** Titik biru lokasi pengguna. */
    fun userDot(context: Context, color: Int): Bitmap {
        val density = context.resources.displayMetrics.density
        val size = (28 * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2f
        canvas.drawCircle(c, c, c, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = withAlpha(color, 60) })
        canvas.drawCircle(c, c, c * 0.45f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
        canvas.drawCircle(c, c, c * 0.33f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        return bitmap
    }

    private fun decodeThumb(path: String, targetPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / (sample * 2) >= targetPx) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    private fun withAlpha(color: Int, alpha: Int) = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
}
