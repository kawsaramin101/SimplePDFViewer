package com.kerneltweakers.simplepdfviewer.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.kerneltweakers.simplepdfviewer.data.local.RecentPdfDao
import com.kerneltweakers.simplepdfviewer.data.local.RecentPdfEntity
import com.kerneltweakers.simplepdfviewer.data.model.PdfDocumentItem
import com.kerneltweakers.simplepdfviewer.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class PdfRepository(
    private val context: Context,
    private val recentPdfDao: RecentPdfDao,
) {
    fun observeRecents(): Flow<List<PdfDocumentItem>> {
        return recentPdfDao.observeAll().map { entities ->
            entities.map { it.toModel() }
        }
    }

    suspend fun getMostRecentPdf(): PdfDocumentItem? = withContext(Dispatchers.IO) {
        recentPdfDao.getMostRecent()?.toModel()
    }

    suspend fun getRecentByUri(uri: String): PdfDocumentItem? = withContext(Dispatchers.IO) {
        recentPdfDao.getByUri(uri)?.toModel()
    }

    suspend fun recordOpenedPdf(
        uri: Uri,
        fallbackName: String? = null,
    ): PdfDocumentItem = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        val existing = recentPdfDao.getByUri(uriString)
        val metadata = resolveMetadata(uri, fallbackName)
        val now = System.currentTimeMillis()

        val entity = RecentPdfEntity(
            uri = uriString,
            displayName = metadata.displayName,
            sizeBytes = if (metadata.sizeBytes > 0L) metadata.sizeBytes else existing?.sizeBytes ?: 0L,
            lastModifiedMillis = if (metadata.lastModifiedMillis > 0L) {
                metadata.lastModifiedMillis
            } else {
                existing?.lastModifiedMillis ?: now
            },
            lastOpenedMillis = now,
            lastPage = existing?.lastPage ?: 0,
            pageCount = existing?.pageCount ?: 0,
        )
        recentPdfDao.upsert(entity)
        entity.toModel()
    }

    suspend fun updateReadingProgress(
        uri: String,
        lastPage: Int,
        pageCount: Int,
    ) = withContext(Dispatchers.IO) {
        val existing = recentPdfDao.getByUri(uri)
        val now = System.currentTimeMillis()
        if (existing != null) {
            recentPdfDao.updateProgress(
                uri = uri,
                lastPage = lastPage.coerceAtLeast(0),
                pageCount = pageCount.coerceAtLeast(0),
                lastOpenedMillis = now,
            )
        } else {
            val metadata = resolveMetadata(Uri.parse(uri), null)
            recentPdfDao.upsert(
                RecentPdfEntity(
                    uri = uri,
                    displayName = metadata.displayName,
                    sizeBytes = metadata.sizeBytes,
                    lastModifiedMillis = metadata.lastModifiedMillis.takeIf { it > 0L } ?: now,
                    lastOpenedMillis = now,
                    lastPage = lastPage.coerceAtLeast(0),
                    pageCount = pageCount.coerceAtLeast(0),
                )
            )
        }
    }

    suspend fun removeRecent(uri: String) = withContext(Dispatchers.IO) {
        recentPdfDao.deleteByUri(uri)
    }

    suspend fun clearRecents() = withContext(Dispatchers.IO) {
        recentPdfDao.clearAll()
    }

    suspend fun loadDevicePdfs(): List<PdfDocumentItem> = withContext(Dispatchers.IO) {
        val results = LinkedHashMap<String, PdfDocumentItem>()

        // 1. Query MediaStore for all accessible PDFs on external storage
        queryMediaStorePdfs().forEach { item ->
            results[item.uri] = item
        }

        // 2. Also scan any persisted SAF document trees the user explicitly granted
        context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .forEach { permission ->
                val treeDoc = runCatching {
                    DocumentFile.fromTreeUri(context, permission.uri)
                }.getOrNull()
                if (treeDoc != null && treeDoc.isDirectory) {
                    collectPdfsFromTree(treeDoc, results, maxDepth = 3)
                }
            }

        Formatters.sortPdfsNewestFirst(results.values.toList())
    }

    private fun queryMediaStorePdfs(): List<PdfDocumentItem> {
        val items = mutableListOf<PdfDocumentItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }

        val projection = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.DISPLAY_NAME)
            add(MediaStore.Files.FileColumns.SIZE)
            add(MediaStore.Files.FileColumns.DATE_MODIFIED)
            add(MediaStore.Files.FileColumns.DATE_ADDED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Files.FileColumns.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Files.FileColumns.MIME_TYPE} = ? OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("application/pdf", "%.pdf")
        val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC, ${MediaStore.Files.FileColumns.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    if (!name.endsWith(".pdf", ignoreCase = true)) continue

                    val size = cursor.getLong(sizeCol)
                    val modifiedSec = cursor.getLong(modifiedCol)
                    val addedSec = cursor.getLong(addedCol)
                    val newestMillis = maxOf(modifiedSec, addedSec) * 1000L
                    val relativePath = if (pathCol >= 0) {
                        cursor.getString(pathCol)?.trimEnd('/')
                    } else {
                        null
                    }
                    val contentUri = ContentUris.withAppendedId(collection, id)

                    items.add(
                        PdfDocumentItem(
                            uri = contentUri.toString(),
                            displayName = name,
                            sizeBytes = size,
                            lastModifiedMillis = newestMillis,
                            relativePath = relativePath,
                        )
                    )
                }
            }
        }
        return items
    }

    private fun collectPdfsFromTree(
        directory: DocumentFile,
        out: MutableMap<String, PdfDocumentItem>,
        maxDepth: Int,
        depth: Int = 0,
    ) {
        if (depth > maxDepth) return
        val children = runCatching { directory.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (child.isDirectory) {
                collectPdfsFromTree(child, out, maxDepth, depth + 1)
            } else if (child.isFile) {
                val name = child.name ?: continue
                val isPdf = child.type.equals("application/pdf", ignoreCase = true) ||
                    name.endsWith(".pdf", ignoreCase = true)
                if (isPdf) {
                    val uriStr = child.uri.toString()
                    if (!out.containsKey(uriStr)) {
                        out[uriStr] = PdfDocumentItem(
                            uri = uriStr,
                            displayName = name,
                            sizeBytes = child.length(),
                            lastModifiedMillis = child.lastModified(),
                            relativePath = directory.name,
                        )
                    }
                }
            }
        }
    }

    fun resolveMetadata(uri: Uri, fallbackName: String? = null): PdfDocumentItem {
        var displayName: String? = null
        var sizeBytes = 0L
        var lastModifiedMillis = 0L

        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        if (displayName.isNullOrBlank() || lastModifiedMillis == 0L) {
            runCatching {
                DocumentFile.fromSingleUri(context, uri)?.let { doc ->
                    if (displayName.isNullOrBlank()) displayName = doc.name
                    if (sizeBytes == 0L) sizeBytes = doc.length()
                    lastModifiedMillis = doc.lastModified()
                }
            }
        }

        val resolvedName = displayName
            ?.takeIf { it.isNotBlank() }
            ?: fallbackName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "Document.pdf"

        return PdfDocumentItem(
            uri = uri.toString(),
            displayName = resolvedName,
            sizeBytes = sizeBytes,
            lastModifiedMillis = lastModifiedMillis,
        )
    }
}
