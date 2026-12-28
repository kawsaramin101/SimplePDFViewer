package com.kerneltweakers.simplepdfviewer.util

import com.kerneltweakers.simplepdfviewer.data.model.PdfDocumentItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatRelativeDate(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ): String {
        if (timestampMillis <= 0L) return ""
        val diffMillis = nowMillis - timestampMillis
        val absDiff = abs(diffMillis)
        val minuteMs = 60_000L
        val hourMs = 60 * minuteMs
        val dayMs = 24 * hourMs

        return when {
            absDiff < minuteMs -> "Just now"
            diffMillis in minuteMs until hourMs -> "${diffMillis / minuteMs}m ago"
            diffMillis in hourMs until dayMs -> "${diffMillis / hourMs}h ago"
            diffMillis in dayMs until (2 * dayMs) -> "Yesterday"
            diffMillis in (2 * dayMs) until (7 * dayMs) -> "${diffMillis / dayMs}d ago"
            else -> {
                val pattern = if (absDiff < 365 * dayMs) "MMM d" else "MMM d, yyyy"
                SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMillis))
            }
        }
    }

    fun sortPdfsNewestFirst(items: List<PdfDocumentItem>): List<PdfDocumentItem> {
        return items.sortedWith(
            compareByDescending<PdfDocumentItem> { it.lastModifiedMillis }
                .thenBy { it.displayName.lowercase(Locale.ROOT) }
        )
    }
}
