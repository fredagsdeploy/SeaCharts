package dev.fredag.chart.map

import android.content.Context
import mil.nga.geopackage.GeoPackage
import mil.nga.geopackage.features.index.FeatureIndexManager
import java.io.File
import mil.nga.geopackage.GeoPackageCore
import mil.nga.geopackage.GeoPackageFactory
import mil.nga.geopackage.GeoPackageManager

actual suspend fun openGeoPackage(resourcePath: String): GeoPackage {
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
    return manager.open(dbName)
}

actual fun ensureIndexed(geoPackage: GeoPackage, table: String) {
    val dao = geoPackage.getFeatureDao(table)
    val fim = FeatureIndexManager(appContext, geoPackage, dao)
    if (!fim.isIndexed) fim.index()
}