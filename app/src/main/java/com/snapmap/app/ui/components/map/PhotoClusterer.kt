package com.snapmap.app.ui.components.map

/** Titik di layar (piksel) milik satu foto. */
data class ClusterItem(val id: Long, val x: Float, val y: Float)

/**
 * Clustering sederhana berbasis jarak piksel (greedy):
 * ambil satu titik, gabungkan semua titik lain yang jaraknya ≤ radius dari titik itu, ulangi.
 * Cukup untuk puluhan–ratusan foto dan mudah dijelaskan saat presentasi.
 */
object PhotoClusterer {
    fun cluster(items: List<ClusterItem>, radiusPx: Float): List<List<ClusterItem>> {
        val remaining = items.toMutableList()
        val result = mutableListOf<List<ClusterItem>>()
        val r2 = radiusPx * radiusPx
        while (remaining.isNotEmpty()) {
            val seed = remaining.removeAt(0)
            val group = mutableListOf(seed)
            val iterator = remaining.iterator()
            while (iterator.hasNext()) {
                val other = iterator.next()
                val dx = other.x - seed.x
                val dy = other.y - seed.y
                if (dx * dx + dy * dy <= r2) {
                    group += other
                    iterator.remove()
                }
            }
            result += group
        }
        return result
    }
}
