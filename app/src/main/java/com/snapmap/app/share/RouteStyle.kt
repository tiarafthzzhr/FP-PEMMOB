package com.snapmap.app.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/**
 * Gaya rute ala Google Maps di osmdroid: garis biru tebal bertepi gelap,
 * pin bernomor (hijau = awal, merah = akhir, biru = titik tengah).
 */
object RouteStyle {
    val ROUTE_BLUE = Color.parseColor("#4285F4")
    private val ROUTE_EDGE = Color.parseColor("#1A56C4")
    private val START_GREEN = Color.parseColor("#34A853")
    private val END_RED = Color.parseColor("#EA4335")

    fun pinColor(isFirst: Boolean, isLast: Boolean): Int = when {
        isFirst -> START_GREEN
        isLast -> END_RED
        else -> ROUTE_BLUE
    }

    /** Hapus overlay lama lalu gambar rute + pin. [stops] = titik foto berurutan waktu. */
    fun apply(mapView: MapView, path: List<GeoPoint>, stops: List<GeoPoint>) {
        mapView.overlays.clear()
        val density = mapView.resources.displayMetrics.density
        if (path.size >= 2) {
            mapView.overlays.add(line(mapView, path, ROUTE_EDGE, 9f * density))
            mapView.overlays.add(line(mapView, path, ROUTE_BLUE, 6f * density))
        }
        stops.forEachIndexed { i, p ->
            mapView.overlays.add(Marker(mapView).apply {
                position = p
                icon = BitmapDrawable(mapView.resources, numberedPin(mapView.context, i + 1, pinColor(i == 0, i == stops.lastIndex && stops.size > 1)))
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setInfoWindow(null)
                setOnMarkerClickListener { _, _ -> true }
            })
        }
        mapView.invalidate()
    }

    /** Zoom agar seluruh titik terlihat dengan sedikit ruang di tepi. */
    fun frame(mapView: MapView, points: List<GeoPoint>) {
        if (points.isEmpty()) return
        if (points.size == 1) {
            mapView.controller.setZoom(16.5)
            mapView.controller.setCenter(points.first())
            return
        }
        val box = BoundingBox.fromGeoPointsSafe(points).increaseByScale(1.35f)
        mapView.post { mapView.zoomToBoundingBox(box, false, (48 * mapView.resources.displayMetrics.density).toInt()) }
    }

    private fun line(mapView: MapView, points: List<GeoPoint>, color: Int, width: Float) = Polyline(mapView).apply {
        setPoints(points)
        outlinePaint.color = color
        outlinePaint.strokeWidth = width
        outlinePaint.strokeCap = Paint.Cap.ROUND
        outlinePaint.strokeJoin = Paint.Join.ROUND
        outlinePaint.isAntiAlias = true
        setOnClickListener { _, _, _ -> true }
    }

    /** Pin tetes bernomor, ujung bawah = koordinat foto. */
    fun numberedPin(context: Context, number: Int, color: Int): Bitmap {
        val d = context.resources.displayMetrics.density
        val w = (34 * d).toInt()
        val h = (46 * d).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = w / 2f - 2 * d
        val cx = w / 2f
        val cy = r + 2 * d
        val pin = Path().apply {
            addCircle(cx, cy, r, Path.Direction.CW)
            moveTo(cx - r * 0.6f, cy + r * 0.75f)
            lineTo(cx, h - 1 * d)
            lineTo(cx + r * 0.6f, cy + r * 0.75f)
            close()
        }
        c.drawPath(pin, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        c.drawPath(pin, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2 * d })
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            textSize = (if (number > 9) 12 else 15) * d
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        c.drawText(number.toString(), cx, cy - (tp.descent() + tp.ascent()) / 2, tp)
        return bmp
    }
}
