package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.AppConfig
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.GeneratedFileMeta
import com.example.data.model.UserPreferences
import com.example.data.model.WorkspaceProject
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Silakan masuk dengan Google terlebih dahulu.")

    private fun safeId(): String =
        UUID.randomUUID().toString().replace("-", "").take(24)

    fun observeConversations(userId: String): Flow<List<ChatConversation>> = flow {
        val path = "users/$userId/conversations"
        emitAll(
            db.collection("users").document(userId).collection("conversations")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatConversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeProjects(userId: String): Flow<List<WorkspaceProject>> = flow {
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        WorkspaceProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeGeneratedFiles(userId: String): Flow<List<GeneratedFileMeta>> = flow {
        val path = "users/$userId/generated_files"
        emitAll(
            db.collection("users").document(userId).collection("generated_files")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        GeneratedFileMeta::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observePreferences(userId: String): Flow<UserPreferences?> = flow {
        val path = "users/$userId/preferences/${AppConfig.PREF_DOC_ID}"
        emitAll(
            db.collection("users").document(userId)
                .collection("preferences").document(AppConfig.PREF_DOC_ID)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            UserPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else null
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun createConversation(
        title: String,
        edition: String = "UNIVERSAL",
        capabilityTag: String = "",
    ): Result<String> {
        val convId = safeId()
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/conversations/$convId"
        return try {
            val realUid = requireUserId()
            val cleanTitle = title.trim().ifEmpty { "New Chat" }.take(160)
            val cleanEdition = edition.takeIf { it in setOf("UNIVERSAL", "JAVA", "BEDROCK") } ?: "UNIVERSAL"
            val payload = buildMap<String, Any> {
                put("userId", realUid)
                put("title", cleanTitle)
                put("edition", cleanEdition)
                if (capabilityTag.isNotBlank()) put("capabilityTag", capabilityTag.take(120))
                put("messageCount", 0L)
                put("lastMessagePreview", "")
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(realUid)
                .collection("conversations").document(convId)
                .set(payload)
                .await()
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateConversationMeta(
        conversationId: String,
        title: String? = null,
        edition: String? = null,
        messageCount: Long? = null,
        lastMessagePreview: String? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/conversations/$conversationId"
        return try {
            val realUid = requireUserId()
            require(conversationId.isNotBlank())
            val updates = buildMap<String, Any> {
                if (!title.isNullOrBlank()) put("title", title.trim().take(160))
                if (edition != null && edition in setOf("UNIVERSAL", "JAVA", "BEDROCK")) put("edition", edition)
                if (messageCount != null && messageCount >= 0L) put("messageCount", messageCount)
                if (lastMessagePreview != null) put("lastMessagePreview", lastMessagePreview.take(300))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(realUid)
                .collection("conversations").document(conversationId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/conversations/$conversationId"
        return try {
            val realUid = requireUserId()
            val convRef = db.collection("users").document(realUid)
                .collection("conversations").document(conversationId)
            // Clean up child messages first so no orphaned docs remain
            val msgSnap = convRef.collection("messages").get().await()
            msgSnap.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        content: String,
        capabilityUsed: String = "",
        attachmentNames: List<String> = emptyList(),
        generatedFileNames: List<String> = emptyList(),
        status: String = "complete",
    ): Result<String> {
        val msgId = safeId()
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/conversations/$conversationId/messages/$msgId"
        return try {
            val realUid = requireUserId()
            val cleanContent = content.trim().ifEmpty { "(empty)" }.take(120000)
            val safeRole = role.takeIf { it in setOf("user", "model", "system") } ?: "user"
            val safeStatus = status.takeIf { it in setOf("complete", "error") } ?: "complete"
            val payload = buildMap<String, Any> {
                put("userId", realUid)
                put("conversationId", conversationId)
                put("role", safeRole)
                put("content", cleanContent)
                if (capabilityUsed.isNotBlank()) put("capabilityUsed", capabilityUsed.take(160))
                if (attachmentNames.isNotEmpty()) put("attachmentNames", attachmentNames.take(20))
                if (generatedFileNames.isNotEmpty()) put("generatedFileNames", generatedFileNames.take(20))
                put("status", safeStatus)
                put("createdAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(realUid)
                .collection("conversations").document(conversationId)
                .collection("messages").document(msgId)
                .set(payload)
                .await()
            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMessage(
        conversationId: String,
        messageId: String,
        newContent: String,
        status: String = "complete",
        generatedFileNames: List<String>? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/conversations/$conversationId/messages/$messageId"
        return try {
            val realUid = requireUserId()
            val updates = buildMap<String, Any> {
                put("content", newContent.trim().ifEmpty { "(empty)" }.take(120000))
                put("status", status.takeIf { it in setOf("complete", "error") } ?: "complete")
                if (generatedFileNames != null) put("generatedFileNames", generatedFileNames.take(20))
            }
            db.collection("users").document(realUid)
                .collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/conversations/$conversationId/messages/$messageId"
        return try {
            val realUid = requireUserId()
            db.collection("users").document(realUid)
                .collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveProject(project: WorkspaceProject): Result<String> {
        val projId = project.id.ifBlank { safeId() }
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/projects/$projId"
        return try {
            val realUid = requireUserId()
            val safeEdition = project.edition.takeIf { it in setOf("UNIVERSAL", "JAVA", "BEDROCK") } ?: "UNIVERSAL"
            val safeLoader = project.loader.takeIf { it in AppConfig.SUPPORTED_LOADERS } ?: "FABRIC"
            val safeStatus = project.validationStatus.takeIf { it in setOf("PASSED", "WARNING", "FAILED", "NOT_TESTED") } ?: "NOT_TESTED"
            val payload = buildMap<String, Any> {
                put("userId", realUid)
                put("name", project.name.trim().ifEmpty { "Untitled Project" }.take(140))
                put("edition", safeEdition)
                put("loader", safeLoader)
                put("mcVersion", project.mcVersion.ifBlank { "1.21.4" }.take(40))
                if (project.targetVersion.isNotBlank()) put("targetVersion", project.targetVersion.take(40))
                put("description", project.description.take(2000))
                put("fileCount", project.fileCount.coerceIn(0L, 50000L))
                put("validationStatus", safeStatus)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(realUid)
                .collection("projects").document(projId)
                .set(payload)
                .await()
            Result.success(projId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveGeneratedFileMeta(meta: GeneratedFileMeta): Result<String> {
        val fileId = meta.id.ifBlank { safeId() }
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/generated_files/$fileId"
        return try {
            val realUid = requireUserId()
            val safeStatus = meta.validationStatus.takeIf { it in setOf("PASSED", "WARNING", "FAILED", "NOT_TESTED") } ?: "NOT_TESTED"
            val safeSize = meta.sizeBytes.coerceIn(0L, AppConfig.MAX_FILE_SIZE_BYTES)
            val payload = buildMap<String, Any> {
                put("userId", realUid)
                if (meta.projectId.isNotBlank()) put("projectId", meta.projectId.take(128))
                put("fileName", meta.fileName.trim().ifEmpty { "output.txt" }.take(255))
                put("mimeType", meta.mimeType.ifBlank { "application/octet-stream" }.take(120))
                put("category", meta.category.ifBlank { "DOCUMENT" }.take(60))
                put("sizeBytes", safeSize)
                put("localPath", meta.localPath.ifBlank { "generated_files/unknown" }.take(512))
                put("checksumSha256", meta.checksumSha256.take(128))
                put("validationStatus", safeStatus)
                put("createdAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(realUid)
                .collection("generated_files").document(fileId)
                .set(payload)
                .await()
            Result.success(fileId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGeneratedFileMeta(fileId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/generated_files/$fileId"
        return try {
            val realUid = requireUserId()
            db.collection("users").document(realUid)
                .collection("generated_files").document(fileId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun savePreferences(prefs: UserPreferences): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/preferences/${AppConfig.PREF_DOC_ID}"
        return try {
            val realUid = requireUserId()
            val payload = mapOf(
                "userId" to realUid,
                "aiModel" to prefs.aiModel.takeIf { it in AppConfig.SUPPORTED_MODELS }.orEmpty().ifEmpty { "gemini-4-hydrogen" },
                "temperature" to prefs.temperature.coerceIn(0.0, 2.0),
                "maxTokens" to prefs.maxTokens.coerceIn(256L, 32768L),
                "language" to prefs.language.takeIf { it in setOf("auto", "id", "en") }.orEmpty().ifEmpty { "auto" },
                "defaultEdition" to prefs.defaultEdition.takeIf { it in setOf("UNIVERSAL", "JAVA", "BEDROCK") }.orEmpty().ifEmpty { "UNIVERSAL" },
                "defaultLoader" to prefs.defaultLoader.takeIf { it in AppConfig.SUPPORTED_LOADERS }.orEmpty().ifEmpty { "FABRIC" },
                "retentionDays" to prefs.retentionDays.coerceIn(1L, 365L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(realUid)
                .collection("preferences").document(AppConfig.PREF_DOC_ID)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(toLog, op, path)
        }
    }
}
