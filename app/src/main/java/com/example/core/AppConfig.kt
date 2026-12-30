package com.example.core

import java.text.DecimalFormat

object AppConfig {
    const val APP_BRAND_NAME = "MINECRAFT AI ULTIMATE"

    // Exact 500 MB limit per file: 500 * 1024 * 1024 bytes = 524,288,000 bytes
    const val MAX_FILE_SIZE_BYTES: Long = 500L * 1024L * 1024L
    const val MAX_INLINE_IMAGE_BYTES: Long = 16L * 1024L * 1024L
    const val MAX_ZIP_ENTRIES: Int = 5000
    const val MAX_ZIP_UNCOMPRESSED_BYTES: Long = 500L * 1024L * 1024L
    const val MAX_ZIP_COMPRESSION_RATIO: Double = 100.0
    const val MAX_TEXT_PREVIEW_BYTES: Int = 256 * 1024

    const val PREF_DOC_ID = "settings"

    val SUPPORTED_MODELS = listOf(
        "auto",
        "gemini-3.5-flash-lite",
        "gemini-4-hydrogen",
        "gemini-3.8-flash",
    )

    val SUPPORTED_LOADERS = listOf(
        "FABRIC",
        "FORGE",
        "NEOFORGE",
        "DATAPACK",
        "PLUGIN",
        "BEDROCK_ADDON",
        "RESOURCE_PACK",
        "BEHAVIOR_PACK",
        "UNIVERSAL",
    )

    val SUPPORTED_JAVA_VERSIONS = listOf("1.21.4", "1.21.1", "1.21", "1.20.6", "1.20.4", "1.20.1", "1.19.4")
    val SUPPORTED_BEDROCK_VERSIONS = listOf("1.26.71", "1.26.0", "1.21.60", "1.21.50", "1.21.40", "1.21.0", "1.20.80")

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        val df = DecimalFormat("0.##")
        return when {
            bytes >= gb -> "${df.format(bytes / gb)} GB"
            bytes >= mb -> "${df.format(bytes / mb)} MB"
            bytes >= kb -> "${df.format(bytes / kb)} KB"
            else -> "$bytes B"
        }
    }
}

enum class ValidationStatus(val label: String) {
    PASSED("PASSED"),
    WARNING("WARNING"),
    FAILED("FAILED"),
    NOT_TESTED("NOT TESTED");

    companion object {
        fun fromRaw(raw: String?): ValidationStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_TESTED
    }
}
