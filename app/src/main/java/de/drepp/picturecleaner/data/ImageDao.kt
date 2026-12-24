package de.drepp.picturecleaner.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ImageDao {
    @Query("SELECT originalPath FROM images")
    suspend fun knownPaths(): List<String>

    @Query("SELECT originalPath FROM images WHERE pendingKeepDecision = 1")
    suspend fun pendingKeepPaths(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entries: List<ImageEntry>)

    @Update
    suspend fun update(entry: ImageEntry)

    @Update
    suspend fun updateAll(entries: List<ImageEntry>)

    @Query("DELETE FROM images WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT score, sizeBytes FROM images WHERE state = 'SCORED' AND embedding IS NOT NULL AND score >= 0")
    fun observeScored(): Flow<List<ScoreRow>>

    @Query("SELECT * FROM images WHERE state = 'SCORED' AND embedding IS NOT NULL AND score >= 0 AND score >= :threshold")
    suspend fun candidates(threshold: Float): List<ImageEntry>

    @Query("SELECT id, originalPath, currentPath, sizeBytes, score, state FROM images")
    fun observeRows(): Flow<List<ImageRow>>

    @Query("SELECT * FROM images WHERE id = :id")
    suspend fun findById(id: Long): ImageEntry?

    @Query("SELECT * FROM images WHERE state = 'TRASHED'")
    suspend fun trashed(): List<ImageEntry>

    @Query("SELECT * FROM images WHERE state = 'QUARANTINED'")
    suspend fun quarantined(): List<ImageEntry>

    @Query("SELECT * FROM images WHERE embedding IS NULL AND id > :afterId ORDER BY id LIMIT :limit")
    suspend fun withoutEmbedding(afterId: Long, limit: Int): List<ImageEntry>

    @Query("SELECT * FROM images WHERE embedding IS NOT NULL AND id > :afterId ORDER BY id LIMIT :limit")
    suspend fun withEmbedding(afterId: Long, limit: Int): List<ImageEntry>

    @Query("SELECT * FROM images")
    suspend fun all(): List<ImageEntry>

    @Query("SELECT * FROM images WHERE originalPath = :path OR currentPath = :path LIMIT 1")
    suspend fun findByPath(path: String): ImageEntry?

    @Insert
    suspend fun insert(entry: ImageEntry): Long

    @Query("SELECT COUNT(*) FROM images WHERE state = 'KEPT'")
    fun observeKeptCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM images WHERE embedding IS NULL AND score >= -1")
    fun observePendingEmbeddings(): Flow<Int>

    @Query("SELECT COUNT(*) FROM images WHERE embedding IS NULL AND score < -1")
    fun observeFailedEmbeddings(): Flow<Int>

    @Query("SELECT COUNT(*) FROM images WHERE embedding IS NULL")
    suspend fun countMissingEmbeddings(): Int
}

@Dao
interface LabelDao {
    @Upsert
    suspend fun upsert(labels: List<Label>)

    @Query("SELECT * FROM labels")
    suspend fun all(): List<Label>

    @Query("DELETE FROM labels WHERE originalPath = :path")
    suspend fun delete(path: String)

    @Query("SELECT COUNT(*) FROM labels WHERE isReference = 1")
    fun observeReferenceCount(): Flow<Int>

    @Query("SELECT junk, COUNT(*) AS count FROM labels GROUP BY junk")
    fun observeCounts(): Flow<List<LabelCount>>
}

data class LabelCount(val junk: Boolean, val count: Int)
