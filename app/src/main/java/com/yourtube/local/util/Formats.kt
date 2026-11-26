package com.yourtube.local.util

import java.util.Locale

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0) return ""
    val totalSeconds = durationMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun viewsLabel(viewCount: String): String =
    if (viewCount.isBlank()) "0 views" else "$viewCount views"

fun subscriberLabel(subscriberCount: String): String {
    val value = subscriberCount.ifBlank { "0" }
    return if (value.contains("subscriber", ignoreCase = true)) value else "$value subscribers"
}

fun likeLabel(likeCount: String): String = likeCount.ifBlank { "0" }

fun normalizeHandle(handle: String, fallback: String): String {
    val cleaned = handle.trim().removePrefix("@").ifBlank { fallback }
    return "@$cleaned"
}

fun channelInitials(name: String): String =
    name.trim().split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "YT" }
