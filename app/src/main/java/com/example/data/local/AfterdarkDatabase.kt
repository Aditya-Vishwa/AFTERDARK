package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_stories")
data class CachedStoryEntity(
    @PrimaryKey val storyId: String,
    val title: String,
    val summary: String,
    val genre: String,
    val coverAssetKey: String,
    val featured: Boolean,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "cached_sessions")
data class CachedSessionEntity(
    @PrimaryKey val sessionId: String,
    val userId: String,
    val storyId: String,
    val currentSceneId: String,
    val summaryMemory: String,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val messageId: String,
    val sessionId: String,
    val userId: String,
    val role: String,
    val speakerName: String,
    val content: String,
    val sequenceNumber: Long,
    val createdAtEpochMs: Long
)

@Dao
interface StoryCacheDao {
    @Query("SELECT * FROM cached_stories ORDER BY updatedAtEpochMs DESC")
    fun observeStories(): Flow<List<CachedStoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStories(stories: List<CachedStoryEntity>)

    @Query("SELECT * FROM cached_sessions WHERE userId = :userId ORDER BY updatedAtEpochMs DESC")
    fun observeSessions(userId: String): Flow<List<CachedSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: CachedSessionEntity)

    @Query("SELECT * FROM cached_messages WHERE sessionId = :sessionId AND userId = :userId ORDER BY sequenceNumber ASC")
    fun observeMessages(sessionId: String, userId: String): Flow<List<CachedMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<CachedMessageEntity>)

    @Query("DELETE FROM cached_messages WHERE userId = :userId")
    suspend fun clearUserMessages(userId: String)

    @Query("DELETE FROM cached_sessions WHERE userId = :userId")
    suspend fun clearUserSessions(userId: String)
}

@Database(
    entities = [
        CachedStoryEntity::class,
        CachedSessionEntity::class,
        CachedMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AfterdarkDatabase : RoomDatabase() {
    abstract fun storyCacheDao(): StoryCacheDao

    companion object {
        private const val DB_NAME = "afterdark_local.db"

        fun create(context: Context): AfterdarkDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AfterdarkDatabase::class.java,
                DB_NAME
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
        }
    }
}
