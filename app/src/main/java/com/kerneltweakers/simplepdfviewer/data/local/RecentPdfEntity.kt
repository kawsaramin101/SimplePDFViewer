package com.kerneltweakers.simplepdfviewer.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.kerneltweakers.simplepdfviewer.data.model.PdfDocumentItem

@Entity(tableName = "recent_pdfs")
data class RecentPdfEntity(
    @PrimaryKey val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val lastOpenedMillis: Long,
    val lastPage: Int = 0,
    val pageCount: Int = 0,
) {
    fun toModel(): PdfDocumentItem = PdfDocumentItem(
        uri = uri,
        displayName = displayName,
        sizeBytes = sizeBytes,
        lastModifiedMillis = lastModifiedMillis,
        lastOpenedMillis = lastOpenedMillis,
        lastPage = lastPage,
        pageCount = pageCount,
    )
}
