package com.kerneltweakers.simplepdfviewer.data.model

data class PdfDocumentItem(
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val lastOpenedMillis: Long? = null,
    val lastPage: Int = 0,
    val pageCount: Int = 0,
    val relativePath: String? = null,
) {
    val cleanTitle: String
        get() = displayName.removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { displayName }

    val hasReadingProgress: Boolean
        get() = pageCount > 0 && lastPage >= 0

    val readingProgressFraction: Float
        get() = if (pageCount > 0) {
            ((lastPage + 1).toFloat() / pageCount.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
