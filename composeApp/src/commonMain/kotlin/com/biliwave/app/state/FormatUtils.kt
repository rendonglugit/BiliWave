package com.biliwave.app.state

fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "${hours}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    } else {
        "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }
}

fun formatDurationSec(durationSec: Int): String = formatDurationMs(durationSec * 1000L)

fun formatPlayCount(count: Long?): String {
    if (count == null || count <= 0L) return ""
    return when {
        count >= 100_000_000L -> "${(count / 10_000_000L) / 10.0}亿"
        count >= 10_000L -> "${(count / 1_000L) / 10.0}万"
        else -> count.toString()
    }
}
