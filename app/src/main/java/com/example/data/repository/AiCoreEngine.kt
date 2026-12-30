package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AiCapability
import com.example.data.model.CapabilityCatalog
import com.example.data.model.ChatMessage
import com.example.data.model.UserPreferences
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "AiCoreEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class IntentRouteResult(
    val detectedIntent: String,
    val editionHint: String,
    val matchedCapabilities: List<AiCapability>,
)

class AiCoreEngine {

    fun routeIntent(prompt: String, selectedEdition: String, activeCapability: AiCapability? = null): IntentRouteResult {
        val lower = prompt.lowercase()
        val intent = when {
            activeCapability != null -> "${activeCapability.category.displayName}: ${activeCapability.title}"
            listOf("convert", "konversi", "java to bedrock", "bedrock to java", "fabric to forge", "forge to neoforge")
                .any { it in lower } -> "Mod & Format Converter"
            listOf("version", "versi", "migrate", "migrasi", "1.26", "1.21", "1.20").any { it in lower } -> "Version Migrator"
            listOf("repair", "perbaiki", "fix", "error", "crash", "stacktrace", "debug").any { it in lower } -> "Auto Repair & Diagnostics"
            listOf("merge", "gabung", "conflict", "konflik").any { it in lower } -> "Mod & Addon Merger"
            listOf("texture", "tekstur", "pixel", "upscale", "recolor", "png", "svg").any { it in lower } -> "Texture Studio"
            listOf("model", "animasi", "animation", "blockbench", "geometry", "rig").any { it in lower } -> "Model & Animation Lab"
            listOf("shader", "glsl", "hlsl", "render").any { it in lower } -> "Shader Studio"
            listOf("redstone", "piston", "sorter", "farm", "smelter").any { it in lower } -> "Redstone Engineer"
            listOf("command", "perintah", "mcfunction", "/give", "/summon", "/execute").any { it in lower } -> "Command Generator"
            listOf("extract", "ekstrak", "unzip", "bongkar", "decompile", "bytecode", "inspect").any { it in lower } -> "File Extractor & Analyzer"
            listOf("mod", "addon", "mcaddon", "mcpack", "datapack", "fabric", "forge", "neoforge", "plugin")
                .any { it in lower } -> "Mod & Addon Creator"
            listOf("pdf", "docx", "csv", "yaml", "xml", "html", "python", "file", "buat file", "create file")
                .any { it in lower } -> "Universal File Creator"
            else -> "Minecraft AI Assistant"
        }

        val edition = when {
            "bedrock" in lower || "mcaddon" in lower || "mcpack" in lower || "1.26" in lower -> "BEDROCK"
            "java" in lower || "fabric" in lower || "forge" in lower || "neoforge" in lower || "jar" in lower -> "JAVA"
            else -> selectedEdition
        }

        val matched = if (activeCapability != null) {
            listOf(activeCapability)
        } else {
            CapabilityCatalog.matchRelevant(prompt, maxResults = 3)
        }
        return IntentRouteResult(intent, edition, matched)
    }

    private fun buildSystemInstruction(
        prefs: UserPreferences,
        route: IntentRouteResult,
        attachmentContext: String,
    ): Content = content("system") {
        val langRule = when (prefs.language) {
            "id" -> "Respond primarily in clear, professional Bahasa Indonesia."
            "en" -> "Respond primarily in clear, professional English."
            else -> "Mirror the user's language automatically (Bahasa Indonesia or English)."
        }
        val capContext = if (route.matchedCapabilities.isNotEmpty()) {
            "\nMatched capabilities:\n" + route.matchedCapabilities.joinToString("\n") {
                "- [${it.id}] ${it.title}: ${it.systemDirective}"
            }
        } else ""

        text(
            """
            You are MINECRAFT AI ULTIMATE, an elite all-in-one AI engineering platform focused on Minecraft Java Edition (Fabric, Forge, NeoForge, Datapack, Spigot/Paper Plugin, Gradle), Minecraft Bedrock Edition (Behavior Pack, Resource Pack, MCAddon, MCPack, MCWorld, Script API), plus universal file creation, conversion, code generation, extraction analysis, and vision diagnostics.

            ACTIVE ROUTE: ${route.detectedIntent}
            TARGET EDITION: ${route.editionHint}
            DEFAULT LOADER: ${prefs.defaultLoader}
            LANGUAGE: $langRule
            $capContext
            ${if (attachmentContext.isNotBlank()) "\nATTACHED FILES / CONTEXT:\n$attachmentContext" else ""}

            STRICT ENGINEERING RULES:
            1. Always produce accurate, version-aware, syntax-valid code, JSON, commands, Java classes, manifest.json (Bedrock format_version 2), or mcfunction inside fenced markdown code blocks with language tags (e.g. ```json, ```java, ```mcfunction, ```yaml, ```python, ```html).
            2. Whenever generating a file for download, include a clear filename header right above the code block like `File: path/to/file.ext`.
            3. Never claim a file was built, converted, tested, or verified unless the output actually provides the verified specification/content. Be transparent about platform differences during Java↔Bedrock conversion and suggest the closest working alternative when needed.
            4. Never bypass DRM, encryption, or run untrusted files automatically.
            5. Keep answers well-structured, concise yet thorough, with actionable engineering steps.
            """.trimIndent()
        )
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        prefs: UserPreferences,
        systemInstruction: Content,
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = prefs.temperature.toFloat().coerceIn(0f, 2f)
                maxOutputTokens = prefs.maxTokens.toInt().coerceIn(512, 8192)
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemInstruction,
        )

    private fun thinkingLevelFor(modelName: String): ThinkingLevel = when (modelName) {
        "gemini-3.5-flash-lite" -> ThinkingLevel.MINIMAL
        else -> ThinkingLevel.LOW // gemini-4-hydrogen and gemini-3.8-flash reject MINIMAL with HTTP 400
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamChatTurn(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachedImages: List<Bitmap>,
        attachmentSummaryText: String,
        prefs: UserPreferences,
        edition: String,
        activeCapability: AiCapability?,
        onDelta: (accumulatedText: String) -> Unit,
    ): Pair<String, IntentRouteResult> {
        val route = routeIntent(userPrompt, edition, activeCapability)
        val systemInst = buildSystemInstruction(prefs, route, attachmentSummaryText)
        val primaryName = prefs.aiModel.takeIf {
            it in setOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash")
        } ?: "gemini-4-hydrogen"

        val primaryModel = createModel(primaryName, thinkingLevelFor(primaryName), prefs, systemInst)
        val fallbackModel = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, prefs, systemInst)

        val chatHistory = historyMessages
            .takeLast(14)
            .filter { it.role == "user" || it.role == "model" }
            .map { msg ->
                content(msg.role) {
                    text(msg.content.take(6000))
                }
            }

        val currentPromptContent = content("user") {
            attachedImages.take(4).forEach { bmp -> image(bmp) }
            if (attachmentSummaryText.isNotBlank()) {
                text("[Attachment Info]\n$attachmentSummaryText\n\n$userPrompt")
            } else {
                text(userPrompt)
            }
        }

        val fullText = runWithFallback(primaryModel, fallbackModel) { model ->
            val accumulated = StringBuilder()
            val chat = model.startChat(history = chatHistory)
            chat.sendMessageStream(currentPromptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onDelta(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        return fullText to route
    }

    suspend fun generateQuickAnalysis(
        prompt: String,
        prefs: UserPreferences,
        systemRole: String,
    ): String {
        val sys = content("system") { text(systemRole) }
        val primaryModel = createModel(
            modelName = prefs.aiModel.ifBlank { "gemini-4-hydrogen" },
            level = thinkingLevelFor(prefs.aiModel.ifBlank { "gemini-4-hydrogen" }),
            prefs = prefs,
            systemInstruction = sys,
        )
        val fallbackModel = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, prefs, sys)
        return runWithFallback(primaryModel, fallbackModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }
    }

    suspend fun checkConnection(): Boolean {
        val model = Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                maxOutputTokens = 32
            },
        )
        return withTimeout(12_000L) {
            val resp = model.generateContent("Reply with OK")
            !resp.text.isNullOrBlank()
        }
    }
}
