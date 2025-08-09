package dev.fredag.chart.map

import kotlin.math.floor
import kotlinx.serialization.json.JsonElement

data class LayerIndex(
    val name: String,
    val features: List<Feature>,
    val gridDeg: Double = 0.1
) {
    private val cellToFeatureIdx: MutableMap<Long, MutableList<Int>> = mutableMapOf()

    init {
        features.forEachIndexed { idx, f ->
            val b = geometryBounds(f.geometry) ?: return@forEachIndexed
            val lon0 = floor(b.first / gridDeg).toInt()
            val lat0 = floor(b.second / gridDeg).toInt()
            val lon1 = floor(b.third / gridDeg).toInt()
            val lat1 = floor(b.fourth / gridDeg).toInt()
            for (gx in lon0..lon1) {
                for (gy in lat0..lat1) {
                    val key = cellKey(gx, gy)
                    val list = cellToFeatureIdx.getOrPut(key) { mutableListOf() }
                    list.add(idx)
                }
            }
        }
    }

    fun query(minLon: Double, minLat: Double, maxLon: Double, maxLat: Double): List<Feature> {
        val resIdx = LinkedHashSet<Int>()
        val lon0 = floor(minLon / gridDeg).toInt()
        val lat0 = floor(minLat / gridDeg).toInt()
        val lon1 = floor(maxLon / gridDeg).toInt()
        val lat1 = floor(maxLat / gridDeg).toInt()
        for (gx in lon0..lon1) {
            for (gy in lat0..lat1) {
                val list = cellToFeatureIdx[cellKey(gx, gy)] ?: continue
                resIdx.addAll(list)
            }
        }
        // refine by bbox intersection
        val result = ArrayList<Feature>(resIdx.size)
        for (idx in resIdx) {
            val f = features[idx]
            val b = geometryBounds(f.geometry) ?: continue
            if (b.third < minLon || b.first > maxLon || b.fourth < minLat || b.second > maxLat) continue
            result.add(f)
        }
        return result
    }

    private fun cellKey(gx: Int, gy: Int): Long = (gx.toLong() shl 32) or (gy.toLong() and 0xffffffffL)
}

// Reuse Quadruple from Projection.kt if present; define locally only if needed.
// Here we rely on the one already defined in Projection.kt

fun geometryBounds(geometry: Geometry?): Quadruple<Double, Double, Double, Double>? {
    if (geometry == null) return null
    var minLon = Double.POSITIVE_INFINITY
    var minLat = Double.POSITIVE_INFINITY
    var maxLon = Double.NEGATIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY

    fun update(lon: Double, lat: Double) {
        if (lon < minLon) minLon = lon
        if (lat < minLat) minLat = lat
        if (lon > maxLon) maxLon = lon
        if (lat > maxLat) maxLat = lat
    }
    when (geometry) {
        is Point -> update(geometry.coordinates[0], geometry.coordinates[1])
        is MultiPoint -> geometry.coordinates.forEach { update(it[0], it[1]) }
        is LineString -> geometry.coordinates.forEach { update(it[0], it[1]) }
        is MultiLineString -> geometry.coordinates.flatten().forEach { update(it[0], it[1]) }
        is Polygon -> geometry.coordinates.forEach { ring -> ring.forEach { update(it[0], it[1]) } }
        is MultiPolygon -> geometry.coordinates.flatten().forEach { ring -> ring.forEach { update(it[0], it[1]) } }
    }
    if (!minLon.isFinite()) return null
    return Quadruple(minLon, minLat, maxLon, maxLat)
}


