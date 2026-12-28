package com.kerneltweakers.simplepdfviewer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentPdfDao {
    @Query("SELECT * FROM recent_pdfs ORDER BY lastOpenedMillis DESC")
    fun observeAll(): Flow<List<RecentPdfEntity>>

    @Query("SELECT * FROM recent_pdfs ORDER BY lastOpenedMillis DESC LIMIT 1")
    suspend fun getMostRecent(): RecentPdfEntity?

    @Query("SELECT * FROM recent_pdfs WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): RecentPdfEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentPdfEntity)

    @Query(
        "UPDATE recent_pdfs SET lastPage = :lastPage, pageCount = :pageCount, lastOpenedMillis = :lastOpenedMillis WHERE uri = :uri"
    )
    suspend fun updateProgress(
        uri: String,
        lastPage: Int,
        pageCount: Int,
        lastOpenedMillis: Long,
    )

    @Query("DELETE FROM recent_pdfs WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM recent_pdfs")
    suspend fun clearAll()
}
