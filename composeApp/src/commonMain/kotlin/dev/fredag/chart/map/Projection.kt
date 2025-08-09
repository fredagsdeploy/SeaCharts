package dev.fredag.chart.map

import kotlin.math.*

interface Projection {
    fun toWorldXY(lon: Double, lat: Double, zoom: Double): Pair<Double, Double>
    fun worldXToLongitude(worldX: Double, zoom: Double): Double
    fun worldYToLatitude(worldY: Double, zoom: Double): Double
}

object WebMercatorProjection : Projection {
    private const val tileSize: Double = 256.0

    fun projectLongitudeToWorldX(longitudeDeg: Double, zoom: Double): Double {
        val normalized = (longitudeDeg + 180.0) / 360.0
        val worldSize = tileSize * 2.0.pow(zoom)
        return normalized * worldSize
    }

    fun projectLatitudeToWorldY(latitudeDeg: Double, zoom: Double): Double {
        val lat = latitudeDeg.coerceIn(-85.05112878, 85.05112878)
        val phi = Math.toRadians(lat)
        val sinPhi = sin(phi)
        val mercatorY = 0.5 - ln((1.0 + sinPhi) / (1.0 - sinPhi)) / (4.0 * Math.PI)
        val worldSize = tileSize * 2.0.pow(zoom)
        return mercatorY * worldSize
    }

    override fun toWorldXY(lon: Double, lat: Double, zoom: Double): Pair<Double, Double> =
        projectLongitudeToWorldX(lon, zoom) to projectLatitudeToWorldY(lat, zoom)

    override fun worldXToLongitude(worldX: Double, zoom: Double): Double {
        val worldSize = tileSize * 2.0.pow(zoom)
        val normalized = (worldX / worldSize)
        return normalized * 360.0 - 180.0
    }

    override fun worldYToLatitude(worldY: Double, zoom: Double): Double {
        val worldSize = tileSize * 2.0.pow(zoom)
        val mercatorY = worldY / worldSize
        val t = PI * (1.0 - 2.0 * mercatorY)
        return Math.toDegrees(atan(sinh(t)))
    }
}

object EquirectangularProjection : Projection {
    private const val tileSize: Double = 256.0

    override fun toWorldXY(lon: Double, lat: Double, zoom: Double): Pair<Double, Double> {
        val x = (lon + 180.0) / 360.0
        val y = (90.0 - lat) / 180.0
        val worldSize = tileSize * 2.0.pow(zoom)
        return x * worldSize to y * worldSize
    }

    override fun worldXToLongitude(worldX: Double, zoom: Double): Double {
        val worldSize = tileSize * 2.0.pow(zoom)
        return (worldX / worldSize) * 360.0 - 180.0
    }

    override fun worldYToLatitude(worldY: Double, zoom: Double): Double {
        val worldSize = tileSize * 2.0.pow(zoom)
        return 90.0 - (worldY / worldSize) * 180.0
    }
}

data class Viewport(
    var centerLon: Double,
    var centerLat: Double,
    var zoom: Double,
    var widthPx: Float,
    var heightPx: Float,
    val projection: Projection = WebMercatorProjection,
) {
    private fun centerWorldXY(): Pair<Double, Double> =
        projection.toWorldXY(centerLon, centerLat, zoom)

    fun worldToScreen(worldX: Double, worldY: Double): Pair<Float, Float> {
        val (cx, cy) = centerWorldXY()
        val screenX = (widthPx / 2.0 + (worldX - cx)).toFloat()
        val screenY = (heightPx / 2.0 + (worldY - cy)).toFloat()
        return screenX to screenY
    }

    fun geoToScreen(lon: Double, lat: Double): Pair<Float, Float> {
        val (wx, wy) = projection.toWorldXY(lon, lat, zoom)
        return worldToScreen(wx, wy)
    }

    fun screenToWorld(screenX: Float, screenY: Float): Pair<Double, Double> {
        val (cx, cy) = centerWorldXY()
        val worldX = cx + (screenX - widthPx / 2.0f)
        val worldY = cy + (screenY - heightPx / 2.0f)
        return worldX to worldY
    }

    fun screenToGeo(screenX: Float, screenY: Float): Pair<Double, Double> {
        val (wx, wy) = screenToWorld(screenX, screenY)
        val lon = projection.worldXToLongitude(wx, zoom)
        val lat = projection.worldYToLatitude(wy, zoom)
        return lon to lat
    }

    // Approximate scale denominator for current zoom and center latitude
    // Based on Web Mercator meters-per-pixel and OGC pixel size (0.28 mm)
    fun scaleDenominator(): Double {
        val metersPerPixelAtEquator = 156543.03392804097
        val mpp = metersPerPixelAtEquator * cos(centerLat * PI / 180.0) / 2.0.pow(zoom)
        return mpp / 0.00028
    }
}

// Compute geographic bounds of collections
fun computeBounds(collections: List<FeatureCollection>): Quadruple<Double, Double, Double, Double>? {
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

    collections.forEach { fc ->
        fc.features.forEach { f ->
            when (val g = f.geometry) {
                is Point -> update(g.coordinates[0], g.coordinates[1])
                is MultiPoint -> g.coordinates.forEach { c -> update(c[0], c[1]) }
                is LineString -> g.coordinates.forEach { c -> update(c[0], c[1]) }
                is MultiLineString -> g.coordinates.flatten().forEach { c -> update(c[0], c[1]) }
                is Polygon -> g.coordinates.forEach { ring -> ring.forEach { c -> update(c[0], c[1]) } }
                is MultiPolygon -> g.coordinates.flatten().forEach { ring -> ring.forEach { c -> update(c[0], c[1]) } }
                null -> {}
            }
        }
    }

    if (minLon.isFinite() && minLat.isFinite() && maxLon.isFinite() && maxLat.isFinite()) {
        return Quadruple(minLon, minLat, maxLon, maxLat)
    }
    return null
}

data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

// Compute center and zoom to fit bbox with padding
fun computeFitViewport(
    minLon: Double,
    minLat: Double,
    maxLon: Double,
    maxLat: Double,
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float = 0f,
    projection: Projection = WebMercatorProjection,
): Triple<Double, Double, Double> {
    val areaLon = (minLon + maxLon) / 2.0
    val areaLat = (minLat + maxLat) / 2.0
    // Start from an approximate zoom that fits horizontally and vertically
    // Iterate to find max zoom that fits
    var zoom = 2.0
    fun fits(z: Double): Boolean {
        val (minX, minY) = projection.toWorldXY(minLon, minLat, z)
        val (maxX, maxY) = projection.toWorldXY(maxLon, maxLat, z)
        val widthWorld = abs(maxX - minX)
        val heightWorld = abs(maxY - minY)
        val availableW = max(1f, widthPx - 2 * paddingPx).toDouble()
        val availableH = max(1f, heightPx - 2 * paddingPx).toDouble()
        return widthWorld <= availableW && heightWorld <= availableH
    }
    // Binary search zoom
    var low = 2.0
    var high = 18.0
    repeat(30) {
        val mid = (low + high) / 2.0
        if (fits(mid)) low = mid else high = mid
    }
    zoom = low
    return Triple(areaLon, areaLat, zoom)
}


