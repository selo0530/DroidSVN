package com.droidsvn.app.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object Formatters {
    private val shortDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    private val compactDateFormat = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "-"
        return shortDateFormat.format(Date(millis))
    }

    fun formatCompactDate(millis: Long): String {
        if (millis <= 0L) return "-"
        return compactDateFormat.format(Date(millis))
    }

    fun formatRelativeTime(millis: Long): String {
        if (millis <= 0L) return ""
        val diff = System.currentTimeMillis() - millis
        if (diff < 0) return formatCompactDate(millis)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        val hours = TimeUnit.MILLISECONDS.toHours(diff)
        val days = TimeUnit.MILLISECONDS.toDays(diff)
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days < 7 -> "${days}d ago"
            else -> formatCompactDate(millis)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 0) return "-"
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun suggestBranchDestination(currentUrl: String, isTag: Boolean, name: String): String {
        val cleanName = name.trim().replace(" ", "-")
        val folder = if (isTag) "tags" else "branches"
        val normalized = currentUrl.trimEnd('/')
        return when {
            normalized.endsWith("/trunk") ->
                normalized.removeSuffix("/trunk") + "/$folder/$cleanName"
            normalized.contains("/branches/") ->
                normalized.substringBefore("/branches/") + "/$folder/$cleanName"
            normalized.contains("/tags/") ->
                normalized.substringBefore("/tags/") + "/$folder/$cleanName"
            else -> "$normalized/$folder/$cleanName"
        }
    }
}
