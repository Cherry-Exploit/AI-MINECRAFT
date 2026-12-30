package com.example.data.repository

import com.example.core.AppConfig
import com.example.data.local.LocalConversationEntity
import com.example.data.local.LocalGeneratedFileEntity
import com.example.data.local.LocalMessageEntity
import com.example.data.local.LocalPreferencesEntity
import com.example.data.local.LocalProjectEntity
import com.example.data.local.LocalWorkspaceDao
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.GeneratedFileMeta
import com.example.data.model.UserPreferences
import com.example.data.model.WorkspaceProject
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Date
import java.util.UUID

class LocalDataRepository(
    private val dao: LocalWorkspaceDao,
) {
    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(24)

    fun observeConversations(): Flow<List<ChatConversation>> =
        dao.observeConversations().map { list ->
            list.map { e ->
                ChatConversation(
                    id = e.id,
                    userId = "local",
                    title = e.title,
                    edition = e.edition,
                    capabilityTag = e.capabilityTag,
                    messageCount = e.messageCount,
                    lastMessagePreview = e.lastMessagePreview,
                    createdAt = Timestamp(Date(e.createdAtMs)),
                    updatedAt = Timestamp(Date(e.updatedAtMs)),
                )
            }
        }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { list ->
            list.map { e ->
                ChatMessage(
                    id = e.id,
                    userId = "local",
                    conversationId = e.conversationId,
                    role = e.role,
                    content = e.content,
                    capabilityUsed = e.capabilityUsed,
                    attachmentNames = e.attachmentNamesCsv.split("||").filter { it.isNotBlank() },
                    generatedFileNames = e.generatedFileNamesCsv.split("||").filter { it.isNotBlank() },
                    status = e.status,
                    createdAt = Timestamp(Date(e.createdAtMs)),
                )
            }
        }

    fun observeProjects(): Flow<List<WorkspaceProject>> =
        dao.observeProjects().map { list ->
            list.map { e ->
                WorkspaceProject(
                    id = e.id,
                    userId = "local",
                    name = e.name,
                    edition = e.edition,
                    loader = e.loader,
                    mcVersion = e.mcVersion,
                    targetVersion = e.targetVersion,
                    description = e.description,
                    fileCount = e.fileCount,
                    validationStatus = e.validationStatus,
                    createdAt = Timestamp(Date(e.createdAtMs)),
                    updatedAt = Timestamp(Date(e.updatedAtMs)),
                )
            }
        }

    fun observeGeneratedFiles(): Flow<List<GeneratedFileMeta>> =
        dao.observeGeneratedFiles().map { list ->
            list.map { e ->
                GeneratedFileMeta(
                    id = e.id,
                    userId = "local",
                    projectId = e.projectId,
                    fileName = e.fileName,
                    mimeType = e.mimeType,
                    category = e.category,
                    sizeBytes = e.sizeBytes,
                    localPath = e.localPath,
                    checksumSha256 = e.checksumSha256,
                    validationStatus = e.validationStatus,
                    createdAt = Timestamp(Date(e.createdAtMs)),
                )
            }
        }

    fun observePreferences(): Flow<UserPreferences> =
        dao.observePreferences().map { e ->
            if (e == null) UserPreferences(userId = "local")
            else UserPreferences(
                id = e.id,
                userId = "local",
                aiModel = e.aiModel,
                temperature = e.temperature,
                maxTokens = e.maxTokens,
                language = e.language,
                defaultEdition = e.defaultEdition,
                defaultLoader = e.defaultLoader,
                retentionDays = e.retentionDays,
                updatedAt = Timestamp(Date(e.updatedAtMs)),
            )
        }

    suspend fun createConversation(
        title: String,
        edition: String = "UNIVERSAL",
        capabilityTag: String = "",
    ): String {
        val id = newId()
        val now = System.currentTimeMillis()
        dao.upsertConversation(
            LocalConversationEntity(
                id = id,
                title = title.trim().ifEmpty { "New Chat" }.take(160),
                edition = edition.takeIf { it in setOf("UNIVERSAL", "JAVA", "BEDROCK") } ?: "UNIVERSAL",
                capabilityTag = capabilityTag.take(120),
                messageCount = 0L,
                lastMessagePreview = "",
                createdAtMs = now,
                updatedAtMs = now,
            )
        )
        return id
    }

    suspend fun updateConversationMeta(
        conversationId: String,
        title: String? = null,
        edition: String? = null,
        messageCount: Long? = null,
        lastMessagePreview: String? = null,
    ) {
        dao.updateConversationMeta(
            id = conversationId,
            title = title?.take(160),
            edition = edition,
            messageCount = messageCount,
            preview = lastMessagePreview?.take(300),
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    suspend fun deleteConversation(conversationId: String) {
        dao.deleteMessagesForConversation(conversationId)
        dao.deleteConversation(conversationId)
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        content: String,
        capabilityUsed: String = "",
        attachmentNames: List<String> = emptyList(),
        generatedFileNames: List<String> = emptyList(),
        status: String = "complete",
    ): String {
        val id = newId()
        dao.upsertMessage(
            LocalMessageEntity(
                id = id,
                conversationId = conversationId,
                role = role,
                content = content.trim().ifEmpty { "(empty)" },
                capabilityUsed = capabilityUsed.take(160),
                attachmentNamesCsv = attachmentNames.take(20).joinToString("||"),
                generatedFileNamesCsv = generatedFileNames.take(20).joinToString("||"),
                status = status,
                createdAtMs = System.currentTimeMillis(),
            )
        )
        return id
    }

    suspend fun updateMessage(messageId: String, newContent: String, status: String = "complete") {
        dao.updateMessage(messageId, newContent.trim().ifEmpty { "(empty)" }, status)
    }

    suspend fun saveProject(project: WorkspaceProject): String {
        val id = project.id.ifBlank { newId() }
        val now = System.currentTimeMillis()
        dao.upsertProject(
            LocalProjectEntity(
                id = id,
                name = project.name.trim().ifEmpty { "Untitled Project" }.take(140),
                edition = project.edition,
                loader = project.loader,
                mcVersion = project.mcVersion,
                targetVersion = project.targetVersion,
                description = project.description.take(2000),
                fileCount = project.fileCount,
                validationStatus = project.validationStatus,
                createdAtMs = now,
                updatedAtMs = now,
            )
        )
        return id
    }

    suspend fun saveGeneratedFileMeta(meta: GeneratedFileMeta): String {
        val id = meta.id.ifBlank { newId() }
        dao.upsertGeneratedFile(
            LocalGeneratedFileEntity(
                id = id,
                projectId = meta.projectId,
                fileName = meta.fileName,
                mimeType = meta.mimeType,
                category = meta.category,
                sizeBytes = meta.sizeBytes.coerceIn(0L, AppConfig.MAX_FILE_SIZE_BYTES),
                localPath = meta.localPath,
                checksumSha256 = meta.checksumSha256,
                validationStatus = meta.validationStatus,
                createdAtMs = System.currentTimeMillis(),
            )
        )
        return id
    }

    suspend fun savePreferences(prefs: UserPreferences) {
        dao.upsertPreferences(
            LocalPreferencesEntity(
                id = "settings",
                aiModel = prefs.aiModel,
                temperature = prefs.temperature.coerceIn(0.0, 2.0),
                maxTokens = prefs.maxTokens.coerceIn(256L, 32768L),
                language = prefs.language,
                defaultEdition = prefs.defaultEdition,
                defaultLoader = prefs.defaultLoader,
                retentionDays = prefs.retentionDays.coerceIn(1L, 365L),
                updatedAtMs = System.currentTimeMillis(),
            )
        )
    }
}
