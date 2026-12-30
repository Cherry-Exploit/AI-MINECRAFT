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

@Entity(tableName = "validation_runs")
data class ValidationRunEntity(
    @PrimaryKey val testKey: String,
    val title: String,
    val category: String,
    val status: String, // PASSED, WARNING, FAILED, NOT_TESTED
    val detail: String,
    val durationMs: Long,
    val executedAtMs: Long,
)

@Entity(tableName = "local_attachments")
data class LocalAttachmentEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String,
    val signatureStatus: String,
    val cachedPath: String,
    val createdAtMs: Long,
)

@Entity(tableName = "conversations")
data class LocalConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val edition: String,
    val capabilityTag: String,
    val messageCount: Long,
    val lastMessagePreview: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "messages")
data class LocalMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val capabilityUsed: String,
    val attachmentNamesCsv: String,
    val generatedFileNamesCsv: String,
    val status: String,
    val createdAtMs: Long,
)

@Entity(tableName = "projects")
data class LocalProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val edition: String,
    val loader: String,
    val mcVersion: String,
    val targetVersion: String,
    val description: String,
    val fileCount: Long,
    val validationStatus: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "generated_files")
data class LocalGeneratedFileEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val fileName: String,
    val mimeType: String,
    val category: String,
    val sizeBytes: Long,
    val localPath: String,
    val checksumSha256: String,
    val validationStatus: String,
    val createdAtMs: Long,
)

@Entity(tableName = "user_preferences")
data class LocalPreferencesEntity(
    @PrimaryKey val id: String = "settings",
    val aiModel: String = "gemini-4-hydrogen",
    val temperature: Double = 0.7,
    val maxTokens: Long = 8192L,
    val language: String = "auto",
    val defaultEdition: String = "UNIVERSAL",
    val defaultLoader: String = "FABRIC",
    val retentionDays: Long = 30L,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Dao
interface LocalCacheDao {
    @Query("SELECT * FROM validation_runs ORDER BY category, title")
    fun observeValidationRuns(): Flow<List<ValidationRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertValidationRuns(runs: List<ValidationRunEntity>)

    @Query("DELETE FROM validation_runs")
    suspend fun clearValidationRuns()

    @Query("SELECT * FROM local_attachments ORDER BY createdAtMs DESC")
    fun observeAttachments(): Flow<List<LocalAttachmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttachment(item: LocalAttachmentEntity)

    @Query("DELETE FROM local_attachments WHERE createdAtMs < :cutoffMs")
    suspend fun deleteExpiredAttachments(cutoffMs: Long): Int

    @Query("DELETE FROM local_attachments")
    suspend fun clearAllAttachments()
}

@Dao
interface LocalWorkspaceDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAtMs DESC")
    fun observeConversations(): Flow<List<LocalConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(entity: LocalConversationEntity)

    @Query("UPDATE conversations SET edition = COALESCE(:edition, edition), messageCount = COALESCE(:messageCount, messageCount), lastMessagePreview = COALESCE(:preview, lastMessagePreview), title = COALESCE(:title, title), updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateConversationMeta(
        id: String,
        title: String?,
        edition: String?,
        messageCount: Long?,
        preview: String?,
        updatedAtMs: Long,
    )

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAtMs ASC")
    fun observeMessages(conversationId: String): Flow<List<LocalMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(entity: LocalMessageEntity)

    @Query("UPDATE messages SET content = :content, status = :status WHERE id = :id")
    suspend fun updateMessage(id: String, content: String, status: String)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: String)

    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeProjects(): Flow<List<LocalProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: LocalProjectEntity)

    @Query("SELECT * FROM generated_files ORDER BY createdAtMs DESC")
    fun observeGeneratedFiles(): Flow<List<LocalGeneratedFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGeneratedFile(entity: LocalGeneratedFileEntity)

    @Query("DELETE FROM generated_files WHERE id = :id")
    suspend fun deleteGeneratedFile(id: String)

    @Query("SELECT * FROM user_preferences WHERE id = 'settings' LIMIT 1")
    fun observePreferences(): Flow<LocalPreferencesEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreferences(entity: LocalPreferencesEntity)
}

@Database(
    entities = [
        ValidationRunEntity::class,
        LocalAttachmentEntity::class,
        LocalConversationEntity::class,
        LocalMessageEntity::class,
        LocalProjectEntity::class,
        LocalGeneratedFileEntity::class,
        LocalPreferencesEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class McAiLocalDatabase : RoomDatabase() {
    abstract fun localCacheDao(): LocalCacheDao
    abstract fun workspaceDao(): LocalWorkspaceDao

    companion object {
        @Volatile
        private var INSTANCE: McAiLocalDatabase? = null

        fun getInstance(context: Context): McAiLocalDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    McAiLocalDatabase::class.java,
                    "mcai_ultimate_cache.db",
                ).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
    }
}
