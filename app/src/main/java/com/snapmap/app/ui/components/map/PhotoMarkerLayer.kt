package com.snapmap.app.ui.components.map

import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.drawable.BitmapDrawable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/** Data minimal satu foto untuk ditampilkan di peta. */
data class MapPhoto(
    val id: Long,
    val latitude: Double,
    val longitude: Double,
    val thumbnailPath: String,
    val azimuth: Float?,
)

/**
 * Mengelola overlay foto di MapView osmdroid:
 * marker thumbnail + kerucut arah, clustering saat zoom jauh, polyline rute (opsional),
 * serta tap/long-press di peta.
 */
class PhotoMarkerLayer(
    private val mapView: MapView,
    private val scope: CoroutineScope,
    private val accentColor: Int,
    private val clusterColor: Int,
    private val clusteringEnabled: Boolean = true,
    private val onPhotoClick: (Long) -> Unit,
    private val onMapLongPress: ((GeoPoint) -> Unit)? = null,
    private val onMapTap: (() -> Unit)? = null,
) {
    private val markersFolder = FolderOverlay()
    private val routeLine = Polyline(mapView).apply {
        outlinePaint.color = accentColor
        outlinePaint.strokeWidth = 8f * mapView.resources.displayMetrics.density
        outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
        isGeodesic = true
        setOnClickListener { _, _, _ -> false }
    }
    private var userMarker: Marker? = null

    private var photos: List<MapPhoto> = emptyList()
    private var selectedId: Long? = null
    private var fovDegrees: Float = DEFAULT_FOV
    private val iconCache = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
    private var loadJob: Job? = null

    init {
        mapView.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                onMapTap?.invoke()
                return false
            }

            override fun longPressHelper(p: GeoPoint?): Boolean {
                if (p != null && onMapLongPress != null) {
                    onMapLongPress.invoke(p)
                    return true
                }
                return false
            }
        }))
        mapView.overlays.add(routeLine)
        mapView.overlays.add(markersFolder)
        // Hitung ulang cluster setelah peta selesai digeser/di-zoom (ditunda 120 ms agar tidak berat)
        mapView.addMapListener(DelayedMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean = refresh().let { false }
            override fun onZoom(event: ZoomEvent?): Boolean = refresh().let { false }
        }, 120))
        mapView.addOnFirstLayoutListener { _, _, _, _, _ -> refresh() }
    }

    /** Ganti daftar foto. Ikon dibuat di background thread lalu marker digambar ulang. */
    fun submit(newPhotos: List<MapPhoto>, fov: Float = fovDegrees) {
        photos = newPhotos
        fovDegrees = fov
        loadJob?.cancel()
        loadJob = scope.launch {
            withContext(Dispatchers.IO) { newPhotos.forEach { iconFor(it, it.id == selectedId) } }
            refresh()
        }
    }

    fun setSelected(id: Long?) {
        if (selectedId == id) return
        selectedId = id
        scope.launch {
            id?.let { sel -> photos.firstOrNull { it.id == sel } }?.let { p -> withContext(Dispatchers.IO) { iconFor(p, true) } }
            refresh()
        }
    }

    /** Polyline yang menghubungkan foto sesuai urutan waktu (dipakai di Peta Trip). */
    fun setRoute(points: List<GeoPoint>) {
        routeLine.setPoints(points)
        mapView.invalidate()
    }

    fun setUserLocation(point: GeoPoint?, color: Int) {
        userMarker?.let { markersFolder.remove(it); mapView.overlays.remove(it) }
        if (point == null) return
        userMarker = Marker(mapView).apply {
            position = point
            icon = BitmapDrawable(mapView.resources, MarkerIconFactory.userDot(mapView.context, color))
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
            setOnMarkerClickListener { _, _ -> true }
        }
        mapView.overlays.add(userMarker)
        mapView.invalidate()
    }

    /** Zoom agar semua foto terlihat. */
    fun zoomToAll(animated: Boolean = true) {
        if (photos.isEmpty()) return
        if (photos.size == 1) {
            mapView.controller.animateTo(GeoPoint(photos[0].latitude, photos[0].longitude), 16.0, 600L)
            return
        }
        val box = BoundingBox.fromGeoPointsSafe(photos.map { GeoPoint(it.latitude, it.longitude) })
        mapView.post { mapView.zoomToBoundingBox(box.increaseByScale(1.4f), animated, 80) }
    }

    /** Gambar ulang marker; foto yang berdekatan dikelompokkan jika zoom < [CLUSTER_MAX_ZOOM]. */
    fun refresh() {
        if (mapView.width == 0 || mapView.height == 0) return
        // Callback geser/zoom yang tertunda bisa datang setelah peta dilepas dari layar
        // (pindah tab/kembali): daftar overlay sudah null, jadi lewati saja daripada crash.
        if (!mapView.isAttachedToWindow) return
        val items: MutableList<org.osmdroid.views.overlay.Overlay> = markersFolder.items ?: return
        items.clear()
        val projection = mapView.projection
        val shouldCluster = clusteringEnabled && mapView.zoomLevelDouble < CLUSTER_MAX_ZOOM
        val groups: List<List<MapPhoto>> = if (shouldCluster) {
            val point = Point()
            val items = photos.map {
                projection.toPixels(GeoPoint(it.latitude, it.longitude), point)
                ClusterItem(it.id, point.x.toFloat(), point.y.toFloat())
            }
            val byId = photos.associateBy { it.id }
            PhotoClusterer.cluster(items, CLUSTER_RADIUS_DP * mapView.resources.displayMetrics.density)
                .map { group -> group.mapNotNull { byId[it.id] } }
        } else {
            photos.map { listOf(it) }
        }

        groups.forEach { group ->
            if (group.size == 1) addPhotoMarker(group.first()) else addClusterMarker(group)
        }
        mapView.invalidate()
    }

    private fun addPhotoMarker(photo: MapPhoto) {
        val selected = photo.id == selectedId
        val icon = iconCache[cacheKey(photo, selected)] ?: return
        markersFolder.add(Marker(mapView).apply {
            position = GeoPoint(photo.latitude, photo.longitude)
            this.icon = BitmapDrawable(mapView.resources, icon)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
            setOnMarkerClickListener { _, _ ->
                onPhotoClick(photo.id)
                true
            }
        })
    }

    private fun addClusterMarker(group: List<MapPhoto>) {
        val lat = group.map { it.latitude }.average()
        val lng = group.map { it.longitude }.average()
        val key = "cluster_${group.size}"
        val icon = iconCache.getOrPut(key) { MarkerIconFactory.clusterMarker(mapView.context, group.size, clusterColor) }
        markersFolder.add(Marker(mapView).apply {
            position = GeoPoint(lat, lng)
            this.icon = BitmapDrawable(mapView.resources, icon)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
            setOnMarkerClickListener { _, _ ->
                // Tap cluster → zoom masuk ke area foto-foto tersebut
                val box = BoundingBox.fromGeoPointsSafe(group.map { GeoPoint(it.latitude, it.longitude) })
                if (box.latitudeSpan < 1e-5 && box.longitudeSpanWithDateLine < 1e-5) {
                    mapView.controller.animateTo(GeoPoint(lat, lng), CLUSTER_MAX_ZOOM + 0.5, 600L)
                } else {
                    mapView.zoomToBoundingBox(box.increaseByScale(1.6f), true, 60)
                }
                true
            }
        })
    }

    private fun iconFor(photo: MapPhoto, selected: Boolean): Bitmap? {
        val key = cacheKey(photo, selected)
        iconCache[key]?.let { return it }
        val bmp = runCatching {
            MarkerIconFactory.photoMarker(mapView.context, photo.thumbnailPath, photo.azimuth, fovDegrees, accentColor, selected)
        }.getOrNull() ?: return null
        iconCache[key] = bmp
        return bmp
    }

    private fun cacheKey(photo: MapPhoto, selected: Boolean) =
        "${photo.id}_${photo.azimuth}_${fovDegrees}_$selected"

    companion object {
        const val DEFAULT_FOV = 66f
        const val CLUSTER_MAX_ZOOM = 16.5
        const val CLUSTER_RADIUS_DP = 52f
    }
}
