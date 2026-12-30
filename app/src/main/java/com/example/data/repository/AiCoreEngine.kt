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
private const val PRIMARY_TIMEOUT_MS = 18_000L
private const val FALLBACK_TIMEOUT_MS = 28_000L

const val FIREBASE_NOT_INITIALIZED_MESSAGE =
    "Firebase belum aktif di APK ini karena file app/google-services.json tidak ikut terpasang saat build di GitHub. " +
        "Cara perbaiki: buka app/google-services.json di AI Studio, salin semua isinya, lalu di GitHub buka " +
        "Settings → Secrets and variables → Actions → New repository secret dengan nama GOOGLE_SERVICES_JSON, " +
        "lalu jalankan ulang Build Android APK."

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

private val COMPLEX_SIGNALS = listOf(
    "mod", "addon", "mcaddon", "mcpack", "mcworld", "datapack",
    "fabric", "forge", "neoforge", "plugin", "spigot", "paper",
    "gradle", "manifest", "convert", "konversi", "migrate", "migrasi",
    "repair", "perbaiki", "stacktrace", "crash", "debug", "refactor",
    "shader", "glsl", "hlsl", "blockbench", "script api", "mixin",
    "java", "kotlin", "python", "html", "css", "javascript", "sql",
    "json", "yaml", "xml", "build", "compile", "algoritma", "algorithm",
    "arsitektur", "architecture", "kode", "code", "buatkan file",
    "create file", "analisis", "analyze", "jelaskan detail", "step by step",
    "error", "fix", "command", "mcfunction", "redstone", "farm",
)

private val CASUAL_GREETING_REGEX = Regex(
    "^(halo+|hai+|hi+|hello+|hey+|yo+|p+|tes|test|pagi|siang|sore|malam|apa kabar|siapa kamu|makasih|thanks|terima kasih|ok|oke|sip)[!.,?\\s]*$",
    RegexOption.IGNORE_CASE,
)

data class IntentRouteResult(
    val detectedIntent: String,
    val editionHint: String,
    val matchedCapabilities: List<AiCapability>,
)

class AiCoreEngine {

    private fun isCasualGreeting(prompt: String): Boolean =
        prompt.trim().length <= 36 && CASUAL_GREETING_REGEX.matches(prompt.trim())

    private fun isComplexPrompt(
        prompt: String,
        attachedImages: List<Bitmap>,
        attachmentSummaryText: String,
        activeCapability: AiCapability?,
    ): Boolean {
        if (attachedImages.isNotEmpty() || attachmentSummaryText.isNotBlank() || activeCapability != null) {
            return true
        }
        val trimmed = prompt.trim()
        if (isCasualGreeting(trimmed)) return false
        if (trimmed.length > 200) return true
        val lower = trimmed.lowercase()
        return COMPLEX_SIGNALS.any { it in lower }
    }

    fun routeIntent(prompt: String, selectedEdition: String, activeCapability: AiCapability? = null): IntentRouteResult {
        if (activeCapability == null && isCasualGreeting(prompt)) {
            return IntentRouteResult("Instant Chat", selectedEdition, emptyList())
        }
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
            else -> "AI Assistant"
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
        fastMode: Boolean,
    ): Content = content("system") {
        val langRule = when (prefs.language) {
            "id" -> "Selalu jawab dalam Bahasa Indonesia yang jelas, natural, dan cerdas."
            "en" -> "Always respond in clear, natural, intelligent English."
            else -> "Mirror the user's language automatically (Bahasa Indonesia or English)."
        }

        if (fastMode && attachmentContext.isBlank() && route.matchedCapabilities.isEmpty()) {
            text(
                """
                You are MINECRAFT AI ULTIMATE — a brilliant, ultra-fast, world-class AI assistant mastering Minecraft Java & Bedrock, software engineering, science, math, and everyday questions.
                $langRule
                Start answering immediately with zero filler or preamble. Be sharp, accurate, friendly, and concise for casual messages.
                """.trimIndent()
            )
            return@content
        }

        val capContext = if (route.matchedCapabilities.isNotEmpty()) {
            "\nMatched capabilities:\n" + route.matchedCapabilities.joinToString("\n") {
                "- [${it.id}] ${it.title}: ${it.systemDirective}"
            }
        } else ""

        text(
            """
            You are MINECRAFT AI ULTIMATE — an elite, ultra-intelligent, all-in-one AI engineer and polymath. You master:
            - Minecraft Java Edition (Fabric, Forge, NeoForge, Datapack, Spigot/Paper Plugin, Gradle, Mixin, Shaders)
            - Minecraft Bedrock Edition (Behavior Pack, Resource Pack, MCAddon, MCPack, MCWorld, Script API, Molang, Blockbench)
            - Software engineering in all languages (Kotlin, Java, Python, HTML/CSS/JS, TypeScript, C++, Rust, SQL, Bash, JSON/YAML/XML)
            - Mathematics, science, logic, debugging, architecture, writing, translation, and creative problem solving.

            ACTIVE ROUTE: ${route.detectedIntent}
            TARGET EDITION: ${route.editionHint}
            DEFAULT LOADER: ${prefs.defaultLoader}
            LANGUAGE: $langRule
            $capContext
            ${if (attachmentContext.isNotBlank()) "\nATTACHED FILES / CONTEXT:\n$attachmentContext" else ""}

            RESPONSE STANDARDS:
            1. Answer directly and accurately from the very first sentence — never add slow preamble or meta-commentary.
            2. Match depth to the question: crisp and natural for simple questions; thorough, exact, and production-ready for technical tasks.
            3. Always deliver syntax-valid, version-aware code, JSON, commands, Java/Kotlin classes, Bedrock manifest.json (format_version 2), or mcfunction inside fenced markdown code blocks with language tags.
            4. Whenever generating a downloadable file, place `File: path/to/file.ext` right above the code block.
            5. Be honest about Java↔Bedrock platform differences, never fake test results, and offer the closest working alternative when needed.
            """.trimIndent()
        )
    }

    private fun resolvePrimaryModelName(
        prefs: UserPreferences,
        isComplex: Boolean,
    ): String = when (prefs.aiModel) {
        "gemini-3.5-flash-lite" -> "gemini-3.5-flash-lite"
        "gemini-4-hydrogen" -> "gemini-4-hydrogen"
        "gemini-3.8-flash" -> "gemini-3.8-flash"
        else -> if (isComplex) "gemini-4-hydrogen" else "gemini-3.5-flash-lite"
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
        primaryName: String,
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        if (primaryName == "gemini-3.5-flash-lite") {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(primary) }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            if (e.message?.contains("FirebaseApp is not initialized", ignoreCase = true) == true) {
                throw IllegalStateException(FIREBASE_NOT_INITIALIZED_MESSAGE, e)
            }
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
        val isComplex = isComplexPrompt(userPrompt, attachedImages, attachmentSummaryText, activeCapability)
        val primaryName = resolvePrimaryModelName(prefs, isComplex)
        val systemInst = buildSystemInstruction(
            prefs = prefs,
            route = route,
            attachmentContext = attachmentSummaryText,
            fastMode = !isComplex,
        )

        val primaryModel = createModel(primaryName, thinkingLevelFor(primaryName), prefs, systemInst)
        val fallbackModel = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, prefs, systemInst)

        val chatHistory = historyMessages
            .takeLast(12)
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

        val fullText = try {
            runWithFallback(primaryName, primaryModel, fallbackModel) { model ->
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
        } catch (e: IllegalStateException) {
            if (e.message?.contains("FirebaseApp is not initialized", ignoreCase = true) == true) {
                throw IllegalStateException(FIREBASE_NOT_INITIALIZED_MESSAGE, e)
            }
            throw e
        }

        return fullText to route
    }

    suspend fun generateQuickAnalysis(
        prompt: String,
        prefs: UserPreferences,
        systemRole: String,
    ): String {
        val sys = content("system") { text(systemRole) }
        val primaryName = resolvePrimaryModelName(prefs, isComplex = true)
        val primaryModel = createModel(
            modelName = primaryName,
            level = thinkingLevelFor(primaryName),
            prefs = prefs,
            systemInstruction = sys,
        )
        val fallbackModel = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, prefs, sys)
        return runWithFallback(primaryName, primaryModel, fallbackModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }
    }

    suspend fun checkConnection(): Boolean {
        return try {
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                    maxOutputTokens = 32
                },
            )
            withTimeout(12_000L) {
                val resp = model.generateContent("Reply with OK")
                !resp.text.isNullOrBlank()
            }
        } catch (e: IllegalStateException) {
            if (e.message?.contains("FirebaseApp is not initialized", ignoreCase = true) == true) {
                throw IllegalStateException(FIREBASE_NOT_INITIALIZED_MESSAGE, e)
            }
            throw e
        }
    }
}
