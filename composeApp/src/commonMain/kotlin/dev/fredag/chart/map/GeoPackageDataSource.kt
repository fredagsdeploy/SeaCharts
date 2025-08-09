package dev.fredag.chart.map

// Cross-platform GeoPackage data source API
expect class GeoPackageDataSource {
    fun listFeatureTables(): List<String>
    fun queryCollections(minLon: Double, minLat: Double, maxLon: Double, maxLat: Double): List<FeatureCollection>
    fun close()
}

expect suspend fun openGeoPackage(resourcePath: String): GeoPackageDataSource


