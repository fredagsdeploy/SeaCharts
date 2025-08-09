package dev.fredag.chart.map

import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString

object ChartProvider {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    fun parseFeatureCollection(contents: String): FeatureCollection =
        json.decodeFromString(contents)
}


