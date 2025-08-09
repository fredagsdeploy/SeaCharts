package dev.fredag.chart.map

import android.content.Context
import java.io.File
import mil.nga.geopackage.GeoPackage
import mil.nga.geopackage.GeoPackageFactory
import mil.nga.geopackage.GeoPackageManager
// Note: For MVP, we query all features without index; can add RTREE later if needed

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
                    val sfa = row.geometry?.geometry
                    val geometry = GeoPackageSfaMapper.toGeometry(sfa)
                    if (geometry != null) {
                        features.add(Feature(type = "Feature", properties = emptyMap(), geometry = geometry))
                    }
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
    val ctx: Context = appContext ?: throw IllegalStateException("Android appContext not set")
    val assetName = resourcePath.removePrefix("charts/")
    val cacheFile = File(ctx.cacheDir, assetName)
    if (!cacheFile.exists()) {
        val assetPath = if (resourcePath.startsWith("charts/")) resourcePath else "charts/" + assetName
        ctx.assets.open(assetPath).use { input ->
            cacheFile.outputStream().use { output -> input.copyTo(output) }
        }
    }
    val manager: GeoPackageManager = GeoPackageFactory.getManager(ctx)
    val dbName = cacheFile.nameWithoutExtension
    if (!manager.databases().contains(dbName)) {
        manager.importGeoPackage(cacheFile)
    }
    val gp: GeoPackage = manager.open(dbName)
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


