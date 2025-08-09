package dev.fredag.chart

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform