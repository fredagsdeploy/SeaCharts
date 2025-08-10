package dev.fredag.chart.map

import mil.nga.geopackage.GeoPackage
import mil.nga.geopackage.GeoPackageCore
import mil.nga.geopackage.GeoPackageManager

actual suspend fun openGeoPackage(resourcePath: String): GeoPackage {
    // Try exact path, then try with charts/ prefix
    val cl = Thread.currentThread().contextClassLoader
    val url = cl.getResource(resourcePath) ?: cl.getResource("charts/" + resourcePath)
        ?: throw IllegalArgumentException("Resource not found: $resourcePath")
    val tmp = kotlin.io.path.createTempFile("chart", ".gpkg").toFile()
    url.openStream().use { input -> tmp.outputStream().use { output -> input.copyTo(output) } }

    return GeoPackageManager.open(tmp)
}

// No mapping needed; we use mil.nga.sf geometries directly via typealias


