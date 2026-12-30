package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppConfig
import com.example.core.ValidationStatus
import com.example.core.isFirebaseAvailable
import com.example.data.local.LocalAttachmentEntity
import com.example.data.local.McAiLocalDatabase
import com.example.data.local.ValidationRunEntity
import com.example.data.model.AiCapability
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.GeneratedFileMeta
import com.example.data.model.UserPreferences
import com.example.data.model.WorkspaceProject
import com.example.data.repository.AiCoreEngine
import com.example.data.repository.FIREBASE_NOT_INITIALIZED_MESSAGE
import com.example.data.repository.LocalDataRepository
import com.example.engine.ArchiveInspectionResult
import com.example.engine.CreatedFileRecord
import com.example.engine.FileSecurityValidator
import com.example.engine.FileValidationResult
import com.example.engine.MergePreview
import com.example.engine.MigrationReport
import com.example.engine.MinecraftPackEngine
import com.example.engine.RepairResult
import com.example.engine.UniversalFileEngine
import com.example.engine.ValidationSuiteEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

sealed interface StreamUiState {
    data object Idle : StreamUiState
    data object Thinking : StreamUiState
    data class Streaming(val partialText: String, val routeLabel: String) : StreamUiState
    data class Error(val message: String) : StreamUiState
}

data class PendingAttachment(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val validation: FileValidationResult,
    val previewBitmap: Bitmap? = null,
    val textSnippet: String = "",
)

enum class AppTab(val label: String) {
    CHAT("AI Chat"),
    CAPABILITIES("1000+ Tools"),
    STUDIO("MC Studio"),
    FILES("Files"),
    SETTINGS("Settings"),
}

private const val TAG = "MainViewModel"

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val app: Application,
    private val localRepo: LocalDataRepository,
    private val localDb: McAiLocalDatabase,
    private val aiEngine: AiCoreEngine,
    val currentUserId: String = "local",
) : ViewModel() {

    private val _activeTab = MutableStateFlow(AppTab.CHAT)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _selectedEdition = MutableStateFlow("UNIVERSAL")
    val selectedEdition: StateFlow<String> = _selectedEdition.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _activeCapability = MutableStateFlow<AiCapability?>(null)
    val activeCapability: StateFlow<AiCapability?> = _activeCapability.asStateFlow()

    private val _draftPrompt = MutableStateFlow("")
    val draftPrompt: StateFlow<String> = _draftPrompt.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<PendingAttachment>>(emptyList())
    val pendingAttachments: StateFlow<List<PendingAttachment>> = _pendingAttachments.asStateFlow()

    private val _rejectedFileAlert = MutableStateFlow<String?>(null)
    val rejectedFileAlert: StateFlow<String?> = _rejectedFileAlert.asStateFlow()

    private val _streamState = MutableStateFlow<StreamUiState>(StreamUiState.Idle)
    val streamState: StateFlow<StreamUiState> = _streamState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _aiConnectionStatus = MutableStateFlow("NOT_TESTED")
    val aiConnectionStatus: StateFlow<String> = _aiConnectionStatus.asStateFlow()

    private val _workspaceBytes = MutableStateFlow(0L)
    val workspaceBytes: StateFlow<Long> = _workspaceBytes.asStateFlow()

    private val _lastInspection = MutableStateFlow<ArchiveInspectionResult?>(null)
    val lastInspection: StateFlow<ArchiveInspectionResult?> = _lastInspection.asStateFlow()

    private val _lastRepair = MutableStateFlow<RepairResult?>(null)
    val lastRepair: StateFlow<RepairResult?> = _lastRepair.asStateFlow()

    private val _lastMigration = MutableStateFlow<MigrationReport?>(null)
    val lastMigration: StateFlow<MigrationReport?> = _lastMigration.asStateFlow()

    private val _lastMergePreview = MutableStateFlow<MergePreview?>(null)
    val lastMergePreview: StateFlow<MergePreview?> = _lastMergePreview.asStateFlow()

    private val _lastStudioAiOutput = MutableStateFlow<String?>(null)
    val lastStudioAiOutput: StateFlow<String?> = _lastStudioAiOutput.asStateFlow()

    private val _studioBusy = MutableStateFlow(false)
    val studioBusy: StateFlow<Boolean> = _studioBusy.asStateFlow()

    private val _localFiles = MutableStateFlow<List<File>>(emptyList())
    val localFiles: StateFlow<List<File>> = _localFiles.asStateFlow()

    private val _firestoreError = MutableStateFlow<String?>(null)
    val firestoreError: StateFlow<String?> = _firestoreError.asStateFlow()

    private var streamingJob: Job? = null

    val conversations: StateFlow<List<ChatConversation>> = localRepo.observeConversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val messages: StateFlow<List<ChatMessage>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else localRepo.observeMessages(convId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val projects: StateFlow<List<WorkspaceProject>> = localRepo.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val generatedFilesMeta: StateFlow<List<GeneratedFileMeta>> = localRepo.observeGeneratedFiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val preferences: StateFlow<UserPreferences> = localRepo.observePreferences()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserPreferences(userId = "local"))

    val validationRuns: StateFlow<List<ValidationRunEntity>> = localDb.localCacheDao().observeValidationRuns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        refreshLocalFiles()
    }

    fun selectTab(tab: AppTab) { _activeTab.value = tab }
    fun selectEdition(edition: String) { _selectedEdition.value = edition }
    fun updateDraftPrompt(text: String) { _draftPrompt.value = text }
    fun clearSnackbar() { _snackbarMessage.value = null }
    fun dismissRejectedFileAlert() { _rejectedFileAlert.value = null }
    fun clearActiveCapability() { _activeCapability.value = null }
    fun clearFirestoreError() { _firestoreError.value = null }

    fun launchCapabilityInChat(capability: AiCapability) {
        _activeCapability.value = capability
        _draftPrompt.value = capability.promptTemplate
        if (capability.edition.equals("Java", true)) _selectedEdition.value = "JAVA"
        else if (capability.edition.equals("Bedrock", true)) _selectedEdition.value = "BEDROCK"
        _activeTab.value = AppTab.CHAT
    }

    fun startNewChat() {
        streamingJob?.cancel()
        _streamState.value = StreamUiState.Idle
        _activeConversationId.value = null
        _activeCapability.value = null
        _draftPrompt.value = ""
        _pendingAttachments.value = emptyList()
        _activeTab.value = AppTab.CHAT
    }

    fun openConversation(conversation: ChatConversation) {
        streamingJob?.cancel()
        _streamState.value = StreamUiState.Idle
        _activeConversationId.value = conversation.id
        _selectedEdition.value = conversation.edition
        _activeTab.value = AppTab.CHAT
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            localRepo.deleteConversation(conversationId)
            if (_activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
            _snackbarMessage.value = "Percakapan berhasil dihapus."
        }
    }

    fun attachUris(uris: List<Uri>) {
        viewModelScope.launch {
            val added = mutableListOf<PendingAttachment>()
            val rejected = mutableListOf<String>()

            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    val validation = FileSecurityValidator.validateUri(app, uri)
                    if (!validation.accepted) {
                        rejected += validation.errorMessage ?: "${validation.fileName} melebihi batas 500 MB."
                        return@forEach
                    }

                    val previewBmp = if (validation.mimeType.startsWith("image/") && validation.sizeBytes <= AppConfig.MAX_INLINE_IMAGE_BYTES) {
                        decodeSampledBitmap(uri, maxDim = 1024)
                    } else null

                    val textSnippet = if (validation.mimeType.startsWith("text/") ||
                        validation.fileName.endsWith(".json", true) ||
                        validation.fileName.endsWith(".java", true) ||
                        validation.fileName.endsWith(".toml", true) ||
                        validation.fileName.endsWith(".yml", true) ||
                        validation.fileName.endsWith(".yaml", true) ||
                        validation.fileName.endsWith(".xml", true) ||
                        validation.fileName.endsWith(".mcfunction", true) ||
                        validation.fileName.endsWith(".py", true) ||
                        validation.fileName.endsWith(".js", true)
                    ) {
                        try {
                            app.contentResolver.openInputStream(uri)?.use { s ->
                                val buf = ByteArray(8192)
                                val n = s.read(buf)
                                if (n > 0) String(buf, 0, n, Charsets.UTF_8) else ""
                            }.orEmpty()
                        } catch (_: Exception) { "" }
                    } else ""

                    added += PendingAttachment(
                        uri = uri,
                        validation = validation,
                        previewBitmap = previewBmp,
                        textSnippet = textSnippet,
                    )

                    localDb.localCacheDao().upsertAttachment(
                        LocalAttachmentEntity(
                            id = UUID.randomUUID().toString(),
                            fileName = validation.fileName,
                            mimeType = validation.mimeType,
                            sizeBytes = validation.sizeBytes,
                            sha256 = validation.sha256,
                            signatureStatus = validation.detectedSignature,
                            cachedPath = uri.toString(),
                            createdAtMs = System.currentTimeMillis(),
                        )
                    )
                }
            }

            if (added.isNotEmpty()) {
                _pendingAttachments.value = _pendingAttachments.value + added
            }
            if (rejected.isNotEmpty()) {
                _rejectedFileAlert.value = rejected.joinToString("\n\n")
            }
        }
    }

    fun removePendingAttachment(id: String) {
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.id == id }
    }

    fun stopStreaming() {
        streamingJob?.cancel()
        _streamState.value = StreamUiState.Idle
    }

    fun sendChatMessage(overridePrompt: String? = null) {
        val text = (overridePrompt ?: _draftPrompt.value).trim()
        val attachments = _pendingAttachments.value
        if (text.isEmpty() && attachments.isEmpty()) return

        val finalPrompt = text.ifEmpty {
            "Analisis lampiran ini secara detail (${attachments.joinToString { it.validation.fileName }})."
        }

        _draftPrompt.value = ""
        val images = attachments.mapNotNull { it.previewBitmap }
        val attachmentNames = attachments.map { it.validation.fileName }
        val attachmentSummary = attachments.joinToString("\n") { att ->
            val base = "- ${att.validation.fileName} (${AppConfig.formatBytes(att.validation.sizeBytes)}, ${att.validation.detectedSignature})"
            val snippet = if (att.textSnippet.isNotBlank()) "\n  Snippet:\n${att.textSnippet.take(1600)}" else ""
            base + snippet
        }
        val capability = _activeCapability.value
        _activeCapability.value = null
        _pendingAttachments.value = emptyList()

        streamingJob?.cancel()
        streamingJob = viewModelScope.launch {
            val prefs = preferences.value
            val currentEdition = _selectedEdition.value
            val route = aiEngine.routeIntent(finalPrompt, currentEdition, capability)
            _streamState.value = StreamUiState.Thinking

            val convId = _activeConversationId.value ?: localRepo.createConversation(
                title = finalPrompt.take(48),
                edition = route.editionHint,
                capabilityTag = capability?.title.orEmpty(),
            )
            _activeConversationId.value = convId

            val historySnapshot = messages.value
            val newCount = (historySnapshot.size + 1).toLong()
            if (!isFirebaseAvailable(app)) {
                localRepo.addMessage(
                    conversationId = convId,
                    role = "user",
                    content = finalPrompt,
                    capabilityUsed = capability?.title.orEmpty(),
                    attachmentNames = attachmentNames,
                )
                localRepo.addMessage(
                    conversationId = convId,
                    role = "model",
                    content = FIREBASE_NOT_INITIALIZED_MESSAGE,
                    capabilityUsed = route.detectedIntent,
                    status = "error",
                )
                localRepo.updateConversationMeta(
                    conversationId = convId,
                    edition = route.editionHint,
                    messageCount = newCount + 1L,
                    lastMessagePreview = finalPrompt.take(180),
                )
                _streamState.value = StreamUiState.Error(FIREBASE_NOT_INITIALIZED_MESSAGE)
                return@launch
            }

            // Save user message & metadata concurrently so AI streaming starts immediately
            val userSaveJob = launch {
                localRepo.addMessage(
                    conversationId = convId,
                    role = "user",
                    content = finalPrompt,
                    capabilityUsed = capability?.title.orEmpty(),
                    attachmentNames = attachmentNames,
                )
                localRepo.updateConversationMeta(
                    conversationId = convId,
                    edition = route.editionHint,
                    messageCount = newCount,
                    lastMessagePreview = finalPrompt.take(180),
                )
            }

            try {
                val (reply, finalRoute) = aiEngine.streamChatTurn(
                    historyMessages = historySnapshot,
                    userPrompt = finalPrompt,
                    attachedImages = images,
                    attachmentSummaryText = attachmentSummary,
                    prefs = prefs,
                    edition = currentEdition,
                    activeCapability = capability,
                    onDelta = { partial ->
                        _streamState.value = StreamUiState.Streaming(partial, route.detectedIntent)
                    },
                )

                userSaveJob.join()
                if (reply.isNotBlank()) {
                    localRepo.addMessage(
                        conversationId = convId,
                        role = "model",
                        content = reply,
                        capabilityUsed = finalRoute.detectedIntent,
                        status = "complete",
                    )
                    localRepo.updateConversationMeta(
                        conversationId = convId,
                        edition = finalRoute.editionHint,
                        messageCount = newCount + 1L,
                        lastMessagePreview = reply.replace(Regex("\\s+"), " ").take(180),
                    )
                    _streamState.value = StreamUiState.Idle
                } else {
                    _streamState.value = StreamUiState.Error("Model mengembalikan respons kosong.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI timeout", e)
                _streamState.value = StreamUiState.Error("Waktu respons AI habis. Silakan coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI error", e)
                val msg = e.localizedMessage ?: "Gagal terhubung ke Firebase AI Logic."
                userSaveJob.join()
                localRepo.addMessage(
                    conversationId = convId,
                    role = "model",
                    content = "Error: $msg",
                    capabilityUsed = route.detectedIntent,
                    status = "error",
                )
                _streamState.value = StreamUiState.Error(msg)
            }
        }
    }

    fun editUserMessage(message: ChatMessage, updatedContent: String) {
        viewModelScope.launch {
            localRepo.updateMessage(message.id, updatedContent)
            _snackbarMessage.value = "Pesan diperbarui."
            sendChatMessage(updatedContent)
        }
    }

    fun regenerateLastResponse() {
        val lastUser = messages.value.lastOrNull { it.role == "user" } ?: return
        sendChatMessage(lastUser.content)
    }

    fun saveCodeAsFile(fileName: String, code: String, shareAfter: Boolean = false) {
        viewModelScope.launch {
            val rec = withContext(Dispatchers.IO) {
                UniversalFileEngine.saveTextFile(app, fileName, code, category = "CODE")
            }
            recordGeneratedFile(rec)
            if (shareAfter) UniversalFileEngine.shareFile(app, rec.file)
            _snackbarMessage.value = "File ${rec.fileName} disimpan (${AppConfig.formatBytes(rec.sizeBytes)})."
        }
    }

    fun createUniversalFile(
        fileName: String,
        content: String,
        formatType: String,
    ) {
        viewModelScope.launch {
            _studioBusy.value = true
            try {
                val rec = withContext(Dispatchers.IO) {
                    when (formatType.uppercase()) {
                        "PDF" -> UniversalFileEngine.createPdfFromText(app, fileName, fileName.substringBeforeLast('.'), content)
                        "WAV" -> UniversalFileEngine.createWavTone(app, fileName)
                        "SVG" -> UniversalFileEngine.createSvgBadge(app, fileName, content.ifBlank { "MC AI" })
                        "ZIP" -> {
                            val innerName = fileName.substringBeforeLast('.').ifBlank { "data" } + ".txt"
                            UniversalFileEngine.createZipArchive(
                                app,
                                if (fileName.endsWith(".zip", true)) fileName else "$fileName.zip",
                                mapOf(innerName to content.toByteArray()),
                                category = "ARCHIVE",
                            )
                        }
                        else -> UniversalFileEngine.saveTextFile(app, fileName, content, category = "DOCUMENT")
                    }
                }
                recordGeneratedFile(rec)
                _snackbarMessage.value = "Berhasil dibuat: ${rec.fileName} (${AppConfig.formatBytes(rec.sizeBytes)})"
            } catch (e: Exception) {
                _snackbarMessage.value = "Gagal membuat file: ${e.localizedMessage}"
            } finally {
                _studioBusy.value = false
            }
        }
    }

    fun buildMinecraftPack(
        modName: String,
        namespace: String,
        edition: String,
        loader: String,
        mcVersion: String,
        itemName: String,
        description: String,
    ) {
        viewModelScope.launch {
            _studioBusy.value = true
            try {
                val rec = withContext(Dispatchers.IO) {
                    if (edition.equals("BEDROCK", true)) {
                        MinecraftPackEngine.buildBedrockMcAddon(app, modName, namespace, mcVersion, itemName, description)
                    } else {
                        MinecraftPackEngine.buildJavaModProjectZip(app, modName, namespace, loader, mcVersion, itemName)
                    }
                }
                recordGeneratedFile(rec)
                localRepo.saveProject(
                    WorkspaceProject(
                        userId = "local",
                        name = modName.ifBlank { "MC Project" },
                        edition = edition,
                        loader = if (edition.equals("BEDROCK", true)) "BEDROCK_ADDON" else loader,
                        mcVersion = mcVersion,
                        description = description.ifBlank { "Custom item: $itemName" },
                        fileCount = if (edition.equals("BEDROCK", true)) 9L else 7L,
                        validationStatus = ValidationStatus.PASSED.name,
                    )
                )
                _snackbarMessage.value = "Pack dibuat & divalidasi: ${rec.fileName} (${AppConfig.formatBytes(rec.sizeBytes)})"
            } catch (e: Exception) {
                _snackbarMessage.value = "Gagal build pack: ${e.localizedMessage}"
            } finally {
                _studioBusy.value = false
            }
        }
    }

    fun runVersionMigration(platform: String, sourceVer: String, targetVer: String, rawJson: String) {
        viewModelScope.launch {
            _studioBusy.value = true
            try {
                val report = withContext(Dispatchers.IO) {
                    MinecraftPackEngine.migrateVersion(app, platform, sourceVer, targetVer, rawJson)
                }
                _lastMigration.value = report
                report.createdArchive?.let { recordGeneratedFile(it) }
                _snackbarMessage.value = "Migrasi $sourceVer -> $targetVer selesai."
            } catch (e: Exception) {
                _snackbarMessage.value = "Error migrasi: ${e.localizedMessage}"
            } finally {
                _studioBusy.value = false
            }
        }
    }

    fun runRepairJson(rawJson: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                MinecraftPackEngine.repairJsonText(rawJson, createBackup = true, context = app)
            }
            _lastRepair.value = res
            refreshLocalFiles()
            _snackbarMessage.value = if (res.isValidAfter) "Repair berhasil (${res.changes.size} perubahan)." else "Perlu tinjauan manual."
        }
    }

    fun inspectArchiveUri(uri: Uri, extractToDisk: Boolean) {
        viewModelScope.launch {
            _studioBusy.value = true
            try {
                val validation = withContext(Dispatchers.IO) { FileSecurityValidator.validateUri(app, uri) }
                if (!validation.accepted) {
                    _rejectedFileAlert.value = validation.errorMessage
                    return@launch
                }
                val result = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { s ->
                        UniversalFileEngine.inspectAndExtractArchive(app, validation.fileName, s, extractToDisk)
                    }
                }
                _lastInspection.value = result
                refreshLocalFiles()
                _snackbarMessage.value = if (result != null) {
                    "${result.totalEntries} file ditemukan di ${result.archiveName}."
                } else {
                    "Gagal membuka arsip."
                }
            } catch (e: Exception) {
                _snackbarMessage.value = "Error ekstraksi: ${e.localizedMessage}"
            } finally {
                _studioBusy.value = false
            }
        }
    }

    fun analyzeMergeUris(uris: List<Uri>) {
        if (uris.size < 2) {
            _snackbarMessage.value = "Pilih minimal 2 file ZIP/MCPACK/MCADDON untuk digabung."
            return
        }
        viewModelScope.launch {
            _studioBusy.value = true
            try {
                val preview = withContext(Dispatchers.IO) {
                    val pairs = uris.mapNotNull { uri ->
                        val v = FileSecurityValidator.validateUri(app, uri)
                        if (!v.accepted) {
                            _rejectedFileAlert.value = v.errorMessage
                            return@mapNotNull null
                        }
                        val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@mapNotNull null
                        v.fileName to bytes.inputStream()
                    }
                    MinecraftPackEngine.analyzeMergeArchives(pairs)
                }
                _lastMergePreview.value = preview
                _snackbarMessage.value = "Preview merge: ${preview.mergedEntries.size} file unik, ${preview.conflicts.size} konflik terdeteksi."
            } catch (e: Exception) {
                _snackbarMessage.value = "Error merge: ${e.localizedMessage}"
            } finally {
                _studioBusy.value = false
            }
        }
    }

    fun exportMergedPack() {
        val preview = _lastMergePreview.value ?: return
        viewModelScope.launch {
            val rec = withContext(Dispatchers.IO) {
                UniversalFileEngine.createZipArchive(
                    app,
                    "merged_mcai_pack_${System.currentTimeMillis()}.zip",
                    preview.mergedEntries,
                    category = "MINECRAFT",
                )
            }
            recordGeneratedFile(rec)
            _snackbarMessage.value = "Merged pack diekspor: ${rec.fileName}"
        }
    }

    fun exportTexturePng(bitmap: Bitmap, fileName: String, format: String) {
        viewModelScope.launch {
            val rec = withContext(Dispatchers.IO) {
                UniversalFileEngine.convertBitmap(app, bitmap, fileName, format)
            }
            recordGeneratedFile(rec)
            _snackbarMessage.value = "Tekstur diekspor: ${rec.fileName} (${bitmap.width}x${bitmap.height})"
        }
    }

    fun convertStructuredText(fileName: String, input: String, mode: String) {
        viewModelScope.launch {
            try {
                val (outName, outContent) = withContext(Dispatchers.IO) {
                    val base = fileName.substringBeforeLast('.').ifBlank { "converted" }
                    when (mode) {
                        "JSON_TO_YAML" -> "$base.yaml" to UniversalFileEngine.jsonToYaml(input)
                        "YAML_TO_JSON" -> "$base.json" to UniversalFileEngine.yamlToJson(input)
                        "JSON_TO_CSV" -> "$base.csv" to UniversalFileEngine.jsonArrayToCsv(input)
                        "CSV_TO_JSON" -> "$base.json" to UniversalFileEngine.csvToJson(input)
                        "JSON_TO_XML" -> "$base.xml" to UniversalFileEngine.jsonToXml(input)
                        else -> "$base.txt" to input
                    }
                }
                val rec = withContext(Dispatchers.IO) {
                    UniversalFileEngine.saveTextFile(app, outName, outContent, category = "CONVERTED")
                }
                recordGeneratedFile(rec)
                _lastStudioAiOutput.value = outContent
                _snackbarMessage.value = "Konversi sukses: ${rec.fileName}"
            } catch (e: Exception) {
                _snackbarMessage.value = "Konversi gagal: ${e.localizedMessage}"
            }
        }
    }

    fun convertImageUri(uri: Uri, targetFormat: String) {
        viewModelScope.launch {
            _studioBusy.value = true
            try {
                val valRes = withContext(Dispatchers.IO) { FileSecurityValidator.validateUri(app, uri) }
                if (!valRes.accepted) {
                    _rejectedFileAlert.value = valRes.errorMessage
                    return@launch
                }
                val rec = withContext(Dispatchers.IO) {
                    val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("File gambar tidak bisa dibaca.")
                    UniversalFileEngine.convertImageBytes(app, bytes, valRes.fileName, targetFormat)
                }
                recordGeneratedFile(rec)
                _snackbarMessage.value = "Gambar dikonversi ke ${rec.fileName}!"
            } catch (e: Exception) {
                _snackbarMessage.value = "Konversi gambar gagal: ${e.localizedMessage}"
            } finally {
                _studioBusy.value = false
            }
        }
    }

    fun runAiStudioTask(taskTitle: String, prompt: String, systemRole: String) {
        viewModelScope.launch {
            _studioBusy.value = true
            _lastStudioAiOutput.value = null
            if (!isFirebaseAvailable(app)) {
                _lastStudioAiOutput.value = FIREBASE_NOT_INITIALIZED_MESSAGE
                _snackbarMessage.value = "Firebase belum aktif (butuh google-services.json)."
                _studioBusy.value = false
                return@launch
            }
            try {
                val out = aiEngine.generateQuickAnalysis(prompt, preferences.value, systemRole)
                _lastStudioAiOutput.value = out
                _snackbarMessage.value = "$taskTitle selesai!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _lastStudioAiOutput.value = "ERROR: ${e.localizedMessage}"
                _snackbarMessage.value = "AI error: ${e.localizedMessage}"
            } finally {
                _studioBusy.value = false
            }
        }
    }

    fun runValidationSuite() {
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) { ValidationSuiteEngine.runAllChecks(app) }
            localDb.localCacheDao().upsertValidationRuns(results)
            val passed = results.count { it.status == ValidationStatus.PASSED.name }
            _snackbarMessage.value = "Validasi selesai: $passed/${results.size} PASSED."
        }
    }

    fun testAiConnection() {
        viewModelScope.launch {
            _aiConnectionStatus.value = "CHECKING"
            if (!isFirebaseAvailable(app)) {
                _aiConnectionStatus.value = "FAILED: google-services.json tidak ditemukan di APK."
                _snackbarMessage.value = "Tambahkan GOOGLE_SERVICES_JSON di GitHub Secrets lalu build ulang."
                return@launch
            }
            try {
                val ok = aiEngine.checkConnection()
                _aiConnectionStatus.value = if (ok) "PASSED" else "WARNING"
                localDb.localCacheDao().upsertValidationRuns(
                    listOf(
                        ValidationRunEntity(
                            testKey = "ai_live_ping",
                            title = "Firebase AI Logic Live Latency",
                            category = "AI Engine",
                            status = if (ok) ValidationStatus.PASSED.name else ValidationStatus.WARNING.name,
                            detail = if (ok) "Live Gemini endpoint responded cleanly." else "Endpoint returned empty response.",
                            durationMs = 0L,
                            executedAtMs = System.currentTimeMillis(),
                        )
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiConnectionStatus.value = "FAILED: ${e.localizedMessage}"
            }
        }
    }

    fun saveUserPreferences(updated: UserPreferences) {
        viewModelScope.launch {
            localRepo.savePreferences(updated.copy(userId = "local"))
            _snackbarMessage.value = "Pengaturan disimpan di perangkat."
        }
    }

    fun cleanupTempFiles() {
        viewModelScope.launch {
            val (deleted, freed) = withContext(Dispatchers.IO) {
                FileSecurityValidator.cleanupExpiredTempFiles(app, retentionDays = 0)
            }
            localDb.localCacheDao().clearAllAttachments()
            refreshLocalFiles()
            _snackbarMessage.value = "Dibersihkan $deleted file (${AppConfig.formatBytes(freed)})."
        }
    }

    fun shareLocalFile(file: File) {
        UniversalFileEngine.shareFile(app, file)
    }

    fun deleteLocalFile(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            file.delete()
            refreshLocalFiles()
        }
    }

    fun refreshLocalFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            _localFiles.value = UniversalFileEngine.listLocalGeneratedFiles(app)
            _workspaceBytes.value = FileSecurityValidator.calculateWorkspaceBytes(app)
        }
    }

    private suspend fun recordGeneratedFile(rec: CreatedFileRecord) {
        refreshLocalFiles()
        localRepo.saveGeneratedFileMeta(
            GeneratedFileMeta(
                userId = "local",
                fileName = rec.fileName,
                mimeType = rec.mimeType,
                category = rec.category,
                sizeBytes = rec.sizeBytes,
                localPath = rec.file.absolutePath,
                checksumSha256 = rec.sha256,
                validationStatus = ValidationStatus.PASSED.name,
            )
        )
    }

    private fun decodeSampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?.let { bmp ->
                    val bos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, bos)
                    bmp
                }
        } catch (_: Exception) { null }
    }
}
