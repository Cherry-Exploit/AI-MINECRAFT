package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.AppConfig
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

data class FileValidationResult(
    val accepted: Boolean,
    val fileName: String,
    val sizeBytes: Long,
    val maxBytes: Long = AppConfig.MAX_FILE_SIZE_BYTES,
    val detectedSignature: String,
    val mimeType: String,
    val riskFlags: List<String>,
    val errorMessage: String? = null,
    val sha256: String = "",
)

object FileSecurityValidator {

    /**
     * Strict per-file limit:
     * 500 MB = 500 * 1024 * 1024 = 524,288,000 bytes.
     * - 100 MB -> ACCEPTED
     * - 400 MB -> ACCEPTED
     * - 500 MB exact -> ACCEPTED
     * - 501 MB or higher -> REJECTED
     */
    fun validateSizeOnly(fileName: String, sizeBytes: Long): Pair<Boolean, String?> {
        if (sizeBytes < 0L) {
            return false to "Ukuran file tidak valid ($fileName)."
        }
        if (sizeBytes > AppConfig.MAX_FILE_SIZE_BYTES) {
            return false to "DITOLAK: $fileName berukuran ${AppConfig.formatBytes(sizeBytes)} " +
                "(${sizeBytes} bytes), melebihi batas maksimal 500 MB (${AppConfig.MAX_FILE_SIZE_BYTES} bytes). " +
                "Silakan pilih file lain."
        }
        return true to null
    }

    fun sanitizeEntryPath(rawPath: String): String? {
        if (rawPath.contains('\u0000')) return null
        val normalized = rawPath.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) return null
        val segments = normalized.split('/')
        if (segments.any { it == ".." || it.contains(":") }) return null
        return segments.filter { it.isNotEmpty() && it != "." }.joinToString("/")
    }

    fun isSafeZipEntry(entryName: String, uncompressedBytes: Long, compressedBytes: Long): Pair<Boolean, String?> {
        if (sanitizeEntryPath(entryName) == null) {
            return false to "Path traversal terdeteksi pada entry: $entryName"
        }
        if (uncompressedBytes > AppConfig.MAX_ZIP_UNCOMPRESSED_BYTES) {
            return false to "ZIP Bomb protection: ukuran ekstrak $entryName melebihi 500 MB."
        }
        if (compressedBytes > 0L && uncompressedBytes > 0L) {
            val ratio = uncompressedBytes.toDouble() / compressedBytes.toDouble()
            if (ratio > AppConfig.MAX_ZIP_COMPRESSION_RATIO && uncompressedBytes > 10L * 1024L * 1024L) {
                return false to "ZIP Bomb protection: rasio kompresi ekstrem (${ratio.toInt()}:1) pada $entryName."
            }
        }
        return true to null
    }

    fun detectSignature(header: ByteArray, fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (header.size >= 4) {
            val b0 = header[0].toInt() and 0xFF
            val b1 = header[1].toInt() and 0xFF
            val b2 = header[2].toInt() and 0xFF
            val b3 = header[3].toInt() and 0xFF
            return when {
                b0 == 0x50 && b1 == 0x4B && (b2 == 0x03 || b2 == 0x05 || b2 == 0x07) ->
                    when (ext) {
                        "jar" -> "ZIP/JAR Archive"
                        "mcpack" -> "Minecraft MCPack (ZIP)"
                        "mcaddon" -> "Minecraft MCAddon (ZIP)"
                        "mcworld" -> "Minecraft MCWorld (ZIP)"
                        "apk", "aab" -> "Android Package (ZIP)"
                        "docx" -> "Office DOCX (ZIP)"
                        "xlsx" -> "Office XLSX (ZIP)"
                        "pptx" -> "Office PPTX (ZIP)"
                        "odt" -> "OpenDocument ODT (ZIP)"
                        else -> "ZIP Archive"
                    }
                b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47 -> "PNG Image"
                b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF -> "JPEG Image"
                b0 == 0x25 && b1 == 0x50 && b2 == 0x44 && b3 == 0x46 -> "PDF Document"
                b0 == 0xCA && b1 == 0xFE && b2 == 0xBA && b3 == 0xBE -> "Java Bytecode (.class)"
                b0 == 0x37 && b1 == 0x7A && b2 == 0xBC && b3 == 0xAF -> "7-Zip Archive"
                b0 == 0x52 && b1 == 0x61 && b2 == 0x72 && b3 == 0x21 -> "RAR Archive"
                b0 == 0x4F && b1 == 0x67 && b2 == 0x67 && b3 == 0x53 -> "OGG Audio"
                b0 == 0x49 && b1 == 0x44 && b2 == 0x33 || (b0 == 0xFF && (b1 and 0xE0) == 0xE0) -> "MP3 Audio"
                b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 -> "RIFF (WAV / WEBP)"
                b0 == 0x1A && b1 == 0x45 && b2 == 0xDF && b3 == 0xA3 -> "WebM Video"
                b0 == 0x4D && b1 == 0x5A -> "Windows Executable (PE/EXE)"
                b0 == 0x7F && b1 == 0x45 && b2 == 0x4C && b3 == 0x46 -> "Linux Binary (ELF)"
                b0 == 0x64 && b1 == 0x65 && b2 == 0x78 && b3 == 0x0A -> "Android DEX Bytecode"
                header.size >= 8 &&
                    header[4].toInt() == 'f'.code &&
                    header[5].toInt() == 't'.code &&
                    header[6].toInt() == 'y'.code &&
                    header[7].toInt() == 'p'.code -> "MP4 Video Container"
                else -> if (isLikelyText(header)) "UTF-8 Text / Source ($ext)" else "Binary / Unknown ($ext)"
            }
        }
        return if (isLikelyText(header)) "Text / Source ($ext)" else "Binary ($ext)"
    }

    private fun isLikelyText(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val nonPrintable = bytes.count { b ->
            val v = b.toInt() and 0xFF
            v < 0x09 || (v in 0x0E..0x1F)
        }
        return nonPrintable.toDouble() / bytes.size.toDouble() < 0.08
    }

    fun inspectSuspiciousFlags(signature: String, fileName: String): List<String> {
        val flags = mutableListOf<String>()
        val lower = fileName.lowercase(Locale.US)
        if (signature.contains("PE/EXE") || signature.contains("ELF") || signature.contains("DEX")) {
            flags += "Executable binary detected — auto-execution disabled."
        }
        if (lower.endsWith(".bat") || lower.endsWith(".ps1") || lower.endsWith(".sh") || lower.endsWith(".vbs")) {
            flags += "Script file detected — inspection-only mode."
        }
        if (lower.contains("..")) {
            flags += "Suspicious path sequence in filename."
        }
        return flags
    }

    fun resolveUriMetadata(context: Context, uri: Uri): Triple<String, Long, String> {
        var name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "attachment_${System.currentTimeMillis()}"
        var size = 0L
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
            // Fall back to URI segment & guessed mime type on restricted providers
        }
        val mime = try {
            context.contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        } ?: guessMimeType(name)
        return Triple(name, size, mime)
    }

    fun validateUri(context: Context, uri: Uri): FileValidationResult {
        val (name, size, mime) = resolveUriMetadata(context, uri)
        val (sizeOk, sizeErr) = validateSizeOnly(name, size)
        if (!sizeOk) {
            return FileValidationResult(
                accepted = false,
                fileName = name,
                sizeBytes = size,
                detectedSignature = "Blocked before upload",
                mimeType = mime,
                riskFlags = listOf("EXCEEDS_500MB_LIMIT"),
                errorMessage = sizeErr,
            )
        }

        val header = ByteArray(32)
        var headerRead = 0
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                headerRead = stream.read(header)
            }
        } catch (_: Exception) {
            // Leave empty header on unreadable URI
        }
        val trimmedHeader = if (headerRead > 0) header.copyOf(headerRead) else ByteArray(0)
        val sig = detectSignature(trimmedHeader, name)
        val risks = inspectSuspiciousFlags(sig, name)
        return FileValidationResult(
            accepted = true,
            fileName = name,
            sizeBytes = size,
            detectedSignature = sig,
            mimeType = mime,
            riskFlags = risks,
            sha256 = "",
        )
    }

    fun sha256(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    fun sha256(stream: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(8192)
        var read = stream.read(buf)
        while (read > 0) {
            md.update(buf, 0, read)
            read = stream.read(buf)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun guessMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
        "json" -> "application/json"
        "xml" -> "application/xml"
        "yaml", "yml" -> "application/x-yaml"
        "csv" -> "text/csv"
        "txt", "md", "mcfunction", "toml", "properties" -> "text/plain"
        "rtf" -> "application/rtf"
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js" -> "application/javascript"
        "py" -> "text/x-python"
        "java" -> "text/x-java-source"
        "c", "cpp", "h" -> "text/x-c"
        "php" -> "application/x-httpd-php"
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        "ogg" -> "audio/ogg"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "zip", "mcpack", "mcaddon", "mcworld", "jar" -> "application/zip"
        "tar" -> "application/x-tar"
        "7z" -> "application/x-7z-compressed"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        else -> "application/octet-stream"
    }

    fun cleanupExpiredTempFiles(context: Context, retentionDays: Int): Pair<Int, Long> {
        val cutoff = System.currentTimeMillis() - (retentionDays.toLong().coerceAtLeast(1L) * 24L * 60L * 60L * 1000L)
        var deletedCount = 0
        var freedBytes = 0L
        listOf(
            File(context.cacheDir, "exports"),
            File(context.filesDir, "extracted_files"),
        ).forEach { dir ->
            if (dir.exists()) {
                dir.walkBottomUp().forEach { f ->
                    if (f != dir && f.isFile && f.lastModified() < cutoff) {
                        val len = f.length()
                        if (f.delete()) {
                            deletedCount++
                            freedBytes += len
                        }
                    }
                }
            }
        }
        return deletedCount to freedBytes
    }

    fun calculateWorkspaceBytes(context: Context): Long {
        var total = 0L
        listOf(
            File(context.filesDir, "generated_files"),
            File(context.filesDir, "extracted_files"),
            File(context.cacheDir, "exports"),
        ).forEach { dir ->
            if (dir.exists()) {
                dir.walkTopDown().filter { it.isFile }.forEach { total += it.length() }
            }
        }
        return total
    }
}
