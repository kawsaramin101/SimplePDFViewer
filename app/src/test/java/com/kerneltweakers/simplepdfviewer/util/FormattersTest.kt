package com.kerneltweakers.simplepdfviewer.util

import com.kerneltweakers.simplepdfviewer.data.model.PdfDocumentItem
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun sortPdfsNewestFirst_ordersByNewestModifiedDescending() {
        val oldest = PdfDocumentItem(
            uri = "content://pdf/1",
            displayName = "Alpha.pdf",
            sizeBytes = 1000,
            lastModifiedMillis = 1_000L,
        )
        val newest = PdfDocumentItem(
            uri = "content://pdf/2",
            displayName = "Zeta.pdf",
            sizeBytes = 2000,
            lastModifiedMillis = 5_000L,
        )
        val middle = PdfDocumentItem(
            uri = "content://pdf/3",
            displayName = "Beta.pdf",
            sizeBytes = 1500,
            lastModifiedMillis = 3_000L,
        )

        val sorted = Formatters.sortPdfsNewestFirst(listOf(oldest, middle, newest))

        assertEquals(listOf("Zeta.pdf", "Beta.pdf", "Alpha.pdf"), sorted.map { it.displayName })
    }

    @Test
    fun formatFileSize_formatsHumanReadableUnits() {
        assertEquals("512 B", Formatters.formatFileSize(512))
        assertEquals("2 KB", Formatters.formatFileSize(2048))
        assertEquals("1.5 MB", Formatters.formatFileSize(1_572_864))
    }

    @Test
    fun formatRelativeDate_formatsMinutesHoursAndYesterday() {
        val now = 1_700_000_000_000L
        assertEquals("Just now", Formatters.formatRelativeDate(now - 10_000L, now))
        assertEquals("5m ago", Formatters.formatRelativeDate(now - 5 * 60_000L, now))
        assertEquals("3h ago", Formatters.formatRelativeDate(now - 3 * 3_600_000L, now))
        assertEquals("Yesterday", Formatters.formatRelativeDate(now - 30 * 3_600_000L, now))
    }
}
