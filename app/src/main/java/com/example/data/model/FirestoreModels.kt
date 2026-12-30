package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ChatConversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val edition: String = "UNIVERSAL",
    val capabilityTag: String = "",
    val messageCount: Long = 0L,
    val lastMessagePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val content: String = "",
    val capabilityUsed: String = "",
    val attachmentNames: List<String> = emptyList(),
    val generatedFileNames: List<String> = emptyList(),
    val status: String = "complete",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WorkspaceProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val edition: String = "UNIVERSAL",
    val loader: String = "FABRIC",
    val mcVersion: String = "1.21.4",
    val targetVersion: String = "",
    val description: String = "",
    val fileCount: Long = 0L,
    val validationStatus: String = "NOT_TESTED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GeneratedFileMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val fileName: String = "",
    val mimeType: String = "application/octet-stream",
    val category: String = "DOCUMENT",
    val sizeBytes: Long = 0L,
    val localPath: String = "",
    val checksumSha256: String = "",
    val validationStatus: String = "NOT_TESTED",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "settings",
    val userId: String = "",
    val aiModel: String = "gemini-4-hydrogen",
    val temperature: Double = 0.7,
    val maxTokens: Long = 8192L,
    val language: String = "auto",
    val defaultEdition: String = "UNIVERSAL",
    val defaultLoader: String = "FABRIC",
    val retentionDays: Long = 30L,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
