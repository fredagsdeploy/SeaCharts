package dev.fredag.chart.map

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

actual suspend fun readResourceText(path: String): String = withContext(Dispatchers.IO) {
    val cl = Thread.currentThread().contextClassLoader
    val url: URL = cl.getResource(path)
        ?: cl.getResource("/" + path.removePrefix("/"))
        ?: throw IllegalArgumentException("Resource not found: $path")
    url.readText()
}

private fun URL.readText(): String = openStream().bufferedReader().use { it.readText() }


