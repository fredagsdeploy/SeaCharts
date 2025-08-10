package dev.fredag.chart.map

import androidx.compose.ui.graphics.Color

data class Palette(
    val waterArea: Color,
    val coastline: Color,
    val landArea: Color,
    val cautionArea: Color,
    val lineDefault: Color,
    val navAidMagenta: Color,
    val buoyRed: Color,
    val buoyGreen: Color,
    val slconsLine: Color,
    val seabedArea: Color,
    val trackMagenta: Color,
    val pipelineBrown: Color,
    val topmark: Color,
    val trackBlack: Color,
    val black: Color,
    // Depth area colors (approximate S-52 day palette)
    // Per S-52 (Ed. 6.1.1) logical bands relative to user contours:
    // shallow water (shoal): 0 .. shallowContour
    // safe water: shallowContour .. safetyContour
    // deeper water: safetyContour .. deepContour
    // deepest water: > deepContour
    val depthShallow: Color,
    val depthSafe: Color,
    val depthDeeper: Color,
    val depthDeepest: Color,
)

object S52DayPalette {
    // S-52-inspired day palette (approximate hexes)
    val value = Palette(
        waterArea = Color(0xFFFFFFFF),   // light water blue
        coastline = Color(0xFF1E4F8A),   // deep coastline blue
        landArea = Color(0xFFFFF7D6),    // light land tint (paper-like)
        cautionArea = Color(0x66FFD200), // translucent amber
        lineDefault = Color(0xFF1E4F8A), // default line
        navAidMagenta = Color(0xFFFF00FF), // aids magenta
        buoyRed = Color(0xFFFF3B30),
        buoyGreen = Color(0xFF34C759),
        slconsLine = Color(0xFF475569),
        seabedArea = Color(0xFFB9D8F2),
        trackMagenta = Color(0xFFFF00FF),
        pipelineBrown = Color(0xFF8B4513),
        topmark = Color(0xFF111111),
        trackBlack = Color(0xFF000000),
        black = Color(0xFF000000),
        // Inverted scale: shallower = darker blue, deepest = white
        depthShallow = Color(0xFFC8E9FA), // darkest for shallow
        depthSafe    = Color(0xFFE7F5FD), // dark-mid
        depthDeeper  = Color(0xFFFFFFFF), // light-mid
        depthDeepest = Color(0xFFFFFFFF), // deepest = white
    )
}


