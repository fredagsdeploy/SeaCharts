package dev.fredag.chart.map

import mil.nga.geopackage.BoundingBox
import mil.nga.geopackage.GeoPackage
import mil.nga.geopackage.features.index.FeatureIndexManager
import mil.nga.geopackage.features.user.FeatureRow
import java.util.WeakHashMap

private object FeatureIndexProvider {
    private val cache: WeakHashMap<GeoPackage, MutableMap<String, FeatureIndexManager>> = WeakHashMap()

    @Synchronized
    fun get(geoPackage: GeoPackage, table: String): FeatureIndexManager {
        val perTable = cache.getOrPut(geoPackage) { mutableMapOf() }
        val existing = perTable[table]
        if (existing != null) return existing
        val dao = geoPackage.getFeatureDao(table)
        val manager = FeatureIndexManager(appContext, geoPackage, dao)
        if (!manager.isIndexed) manager.index()
        perTable[table] = manager
        return manager
    }
}

fun queryByBoundingBox(
    geoPackage: GeoPackage,
    table: String,
    bbox: BoundingBox
): List<FeatureRow> {
    val indexManager = FeatureIndexProvider.get(geoPackage, table)
    val results = indexManager.query(bbox)
    val rows = mutableListOf<FeatureRow>()
    for (row in results) rows.add(row)
    results.close()
    return rows
}

fun queryByBoundingBox(
    geoPackage: GeoPackage,
    table: String,
    bbox: BoundingBox,
    currentScaleDenominator: Double
): List<FeatureRow> {
    val indexManager = FeatureIndexProvider.get(geoPackage, table)
    // Visible if (SCAMIN is null or current < SCAMIN) and (SCAMAX is null or current > SCAMAX)
    val where = "(SCAMIN IS NULL OR ? < SCAMIN) AND (SCAMAX IS NULL OR ? > SCAMAX)"
    val args = arrayOf(currentScaleDenominator.toString(), currentScaleDenominator.toString())
    val results = indexManager.query(bbox, where, args)
    val rows = mutableListOf<FeatureRow>()
    for (row in results) rows.add(row)
    results.close()
    return rows
}


