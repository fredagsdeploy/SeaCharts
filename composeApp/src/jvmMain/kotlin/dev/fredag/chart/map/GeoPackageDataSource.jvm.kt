package dev.fredag.chart.map

import mil.nga.geopackage.GeoPackage
import mil.nga.geopackage.GeoPackageManager

actual class GeoPackageDataSource internal constructor(private val gp: GeoPackage): AutoCloseable {
    actual fun listFeatureTables(): List<String> = gp.featureTables

    actual fun queryCollections(minLon: Double, minLat: Double, maxLon: Double, maxLat: Double): List<FeatureCollection> {
        val results = mutableListOf<FeatureCollection>()
        for (table in gp.featureTables) {
            val dao = gp.getFeatureDao(table)
            val features = mutableListOf<Feature>()
            val rs = dao.queryForAll()
            try {
                while (rs.moveToNext()) {
                    val row = rs.row
                    val geometry = GeoPackageSfaMapper.toGeometry(row.geometry?.geometry)
                    if (geometry != null) features.add(Feature(type = "Feature", properties = emptyMap(), geometry = geometry))
                }
            } finally {
                rs.close()
            }
            results.add(FeatureCollection(type = "FeatureCollection", name = table, crs = null, features = features))
        }
        return results
    }

    actual override fun close() { gp.close() }
}

actual suspend fun openGeoPackage(resourcePath: String): GeoPackageDataSource {
    // Try exact path, then try with charts/ prefix
    val cl = Thread.currentThread().contextClassLoader
    val url = cl.getResource(resourcePath) ?: cl.getResource("charts/" + resourcePath)
        ?: throw IllegalArgumentException("Resource not found: $resourcePath")
    val tmp = kotlin.io.path.createTempFile("chart", ".gpkg").toFile()
    url.openStream().use { input -> tmp.outputStream().use { output -> input.copyTo(output) } }
    val gp = GeoPackageManager.open(tmp)
    return GeoPackageDataSource(gp)
}

internal object GeoPackageSfaMapper {
    fun toGeometry(g: mil.nga.sf.Geometry?): Geometry? {
        return when (g) {
            is mil.nga.sf.Point -> Point(listOf(g.x, g.y))
            is mil.nga.sf.LineString -> LineString(g.points.map { listOf(it.x, it.y) })
            is mil.nga.sf.Polygon -> Polygon(g.rings.map { ring -> ring.points.map { listOf(it.x, it.y) } })
            is mil.nga.sf.MultiPoint -> MultiPoint(g.points.map { listOf(it.x, it.y) })
            is mil.nga.sf.MultiLineString -> MultiLineString(g.lineStrings.map { ls -> ls.points.map { listOf(it.x, it.y) } })
            is mil.nga.sf.MultiPolygon -> MultiPolygon(g.polygons.map { poly -> poly.rings.map { ring -> ring.points.map { listOf(it.x, it.y) } } })
            else -> null
        }
    }
}


