package dev.fredag.chart.map

import mil.nga.geopackage.GeoPackage

expect suspend fun openGeoPackage(resourcePath: String): GeoPackage


