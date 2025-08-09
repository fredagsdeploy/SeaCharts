package dev.fredag.chart

class Greeting {
    private val platform = getPlatform()
    fun greet(): String = "SeaCharts on ${platform.name}"
}