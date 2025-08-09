package dev.fredag.chart.map

data class DepthSettings(
    val shallowContourMeters: Double = 2.0,   // S-52 default
    val safetyContourMeters: Double = 5.0,    // user-settable; default 5 m per S-52 guidance
    val deepContourMeters: Double = 30.0,     // S-52 default deep contour
)


