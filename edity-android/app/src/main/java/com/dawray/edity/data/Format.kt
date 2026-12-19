package com.dawray.edity.data

import java.util.Locale

/** Short labels for the Projects grid and the editor. */
object Format {
    /** "now", "2m", "17h", "2d", "3w", "5mo", "1y" since [then]. */
    fun age(now: Long, then: Long): String {
        val s = ((now - then) / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "now"
            s < 3600 -> "${s / 60}m"
            s < 86_400 -> "${s / 3600}h"
            s < 7 * 86_400 -> "${s / 86_400}d"
            s < 30 * 86_400 -> "${s / (7 * 86_400)}w"
            s < 365 * 86_400 -> "${s / (30 * 86_400)}mo"
            else -> "${s / (365 * 86_400)}y"
        }
    }

    /** "850 KB", "33 MB", "1.2 GB". */
    fun size(bytes: Long): String = when {
        bytes < 1_000_000 -> "${(bytes / 1000).coerceAtLeast(if (bytes > 0) 1 else 0)} KB"
        bytes < 1_000_000_000 -> "${(bytes + 500_000) / 1_000_000} MB"
        else -> String.format(Locale.US, "%.1f GB", bytes / 1e9)
    }

    /** "00:15", "01:02", "1:00:05". Rounds down to the second. */
    fun time(seconds: Double): String {
        val total = seconds.coerceAtLeast(0.0).toLong()
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%02d:%02d", m, s)
    }
}
