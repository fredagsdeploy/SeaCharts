package dev.fredag.chart.map

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

lateinit var appContext: Context

actual suspend fun readResourceText(path: String): String = withContext(Dispatchers.IO) {
    // First try classloader (for unit tests/jvm), then Android assets
    val clStream = appContext.classLoader.getResourceAsStream(path)
    if (clStream != null) return@withContext clStream.bufferedReader().use { it.readText() }

    // Normalize to assets path; we copy charts into assets/charts/* during build
    val normalized = path.removePrefix("/")
    val assetStream = runCatching { appContext.assets.open(normalized) }
        .getOrElse {
            // Try with charts/ prefix added/removed
            val alt = if (normalized.startsWith("charts/")) normalized else "charts/$normalized"
            appContext.assets.open(alt)
        }
    assetStream.bufferedReader().use { it.readText() }
}


