package com.example.engine

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.core.AppConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.sin

data class CreatedFileRecord(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val category: String,
    val sizeBytes: Long,
    val sha256: String,
)

data class ArchiveEntryInfo(
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val compressedBytes: Long,
    val previewSnippet: String = "",
    val javaClassVersion: String? = null,
)

data class ArchiveInspectionResult(
    val archiveName: String,
    val totalEntries: Int,
    val totalUncompressedBytes: Long,
    val entries: List<ArchiveEntryInfo>,
    val manifestSummary: String?,
    val suspiciousWarnings: List<String>,
    val extractedFolder: File?,
)

object UniversalFileEngine {

    private fun generatedDir(context: Context): File =
        File(context.filesDir, "generated_files").apply { mkdirs() }

    private fun extractedDir(context: Context, archiveName: String): File {
        val safe = archiveName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(48)
        return File(File(context.filesDir, "extracted_files"), "${safe}_${System.currentTimeMillis()}").apply { mkdirs() }
    }

    fun sanitizeFileName(raw: String): String {
        val clean = raw.trim()
            .replace(Regex("[/\\\\:*?\"<>|\\u0000]"), "_")
            .replace("..", "_")
        return clean.ifBlank { "mcai_output.txt" }.take(120)
    }

    fun saveTextFile(
        context: Context,
        fileName: String,
        content: String,
        category: String = "CODE",
    ): CreatedFileRecord {
        val safeName = sanitizeFileName(fileName)
        val outFile = File(generatedDir(context), safeName)
        val bytes = content.toByteArray(Charsets.UTF_8)
        outFile.writeBytes(bytes)
        return CreatedFileRecord(
            file = outFile,
            fileName = safeName,
            mimeType = FileSecurityValidator.guessMimeType(safeName),
            category = category,
            sizeBytes = outFile.length(),
            sha256 = FileSecurityValidator.sha256(bytes),
        )
    }

    fun saveBytesFile(
        context: Context,
        fileName: String,
        bytes: ByteArray,
        category: String = "ARCHIVE",
    ): CreatedFileRecord {
        val safeName = sanitizeFileName(fileName)
        val outFile = File(generatedDir(context), safeName)
        outFile.writeBytes(bytes)
        return CreatedFileRecord(
            file = outFile,
            fileName = safeName,
            mimeType = FileSecurityValidator.guessMimeType(safeName),
            category = category,
            sizeBytes = outFile.length(),
            sha256 = FileSecurityValidator.sha256(bytes),
        )
    }

    fun createPdfFromText(
        context: Context,
        fileName: String,
        title: String,
        body: String,
    ): CreatedFileRecord {
        val safeName = sanitizeFileName(if (fileName.endsWith(".pdf", true)) fileName else "$fileName.pdf")
        val outFile = File(generatedDir(context), safeName)
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val lineHeight = 15f
        val paintTitle = Paint().apply {
            color = Color.rgb(6, 95, 70)
            textSize = 16f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val paintBody = Paint().apply {
            color = Color.rgb(20, 24, 22)
            textSize = 10f
            isAntiAlias = true
        }

        val wrappedLines = wrapLines(body, maxChars = 84)
        var lineIndex = 0
        var pageNumber = 1
        do {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas
            var y = margin + 12f
            if (pageNumber == 1) {
                canvas.drawText(title.take(60), margin, y, paintTitle)
                y += 26f
            }
            while (lineIndex < wrappedLines.size && y < pageHeight - margin) {
                canvas.drawText(wrappedLines[lineIndex], margin, y, paintBody)
                y += lineHeight
                lineIndex++
            }
            doc.finishPage(page)
            pageNumber++
        } while (lineIndex < wrappedLines.size && pageNumber <= 20)

        FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
        doc.close()
        val hash = FileInputStream(outFile).use { FileSecurityValidator.sha256(it) }
        return CreatedFileRecord(
            file = outFile,
            fileName = safeName,
            mimeType = "application/pdf",
            category = "DOCUMENT",
            sizeBytes = outFile.length(),
            sha256 = hash,
        )
    }

    private fun wrapLines(text: String, maxChars: Int): List<String> {
        val result = mutableListOf<String>()
        text.lines().forEach { line ->
            if (line.length <= maxChars) {
                result.add(line)
            } else {
                var remaining = line
                while (remaining.length > maxChars) {
                    val cut = remaining.lastIndexOf(' ', maxChars).takeIf { it > 0 } ?: maxChars
                    result.add(remaining.substring(0, cut))
                    remaining = remaining.substring(cut).trimStart()
                }
                if (remaining.isNotEmpty()) result.add(remaining)
            }
        }
        return result.ifEmpty { listOf("") }
    }

    fun createWavTone(
        context: Context,
        fileName: String,
        freqHz: Double = 523.25,
        durationSec: Double = 1.0,
    ): CreatedFileRecord {
        val safeName = sanitizeFileName(if (fileName.endsWith(".wav", true)) fileName else "$fileName.wav")
        val sampleRate = 22050
        val numSamples = (sampleRate * durationSec.coerceIn(0.2, 4.0)).toInt()
        val dataSize = numSamples * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray())
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray())
        buffer.putInt(16)
        buffer.putShort(1) // PCM
        buffer.putShort(1) // Mono
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray())
        buffer.putInt(dataSize)
        for (i in 0 until numSamples) {
            val env = if (i < 400) i / 400.0 else if (i > numSamples - 800) (numSamples - i) / 800.0 else 1.0
            val sample = (sin(2.0 * Math.PI * freqHz * i / sampleRate) * 0.45 * env * Short.MAX_VALUE).toInt()
            buffer.putShort(sample.toShort())
        }
        return saveBytesFile(context, safeName, buffer.array(), category = "AUDIO")
    }

    fun createSvgBadge(context: Context, fileName: String, label: String): CreatedFileRecord {
        val safeName = sanitizeFileName(if (fileName.endsWith(".svg", true)) fileName else "$fileName.svg")
        val safeLabel = label.replace("<", "").replace(">", "").take(24)
        val svg = """
            <svg xmlns="http://www.w3.org/2000/svg" width="512" height="256" viewBox="0 0 512 256">
              <defs>
                <linearGradient id="bg" x1="0" y1="0" x2="1" y2="1">
                  <stop offset="0%" stop-color="#050A07"/>
                  <stop offset="100%" stop-color="#0C2217"/>
                </linearGradient>
              </defs>
              <rect width="512" height="256" rx="20" fill="url(#bg)" stroke="#10B981" stroke-width="3"/>
              <polygon points="96,76 144,104 144,160 96,188 48,160 48,104" fill="#10B981" fill-opacity="0.25" stroke="#84CC16" stroke-width="3"/>
              <text x="176" y="124" fill="#ECFDF5" font-family="sans-serif" font-size="28" font-weight="bold">$safeLabel</text>
              <text x="176" y="156" fill="#4ADE80" font-family="monospace" font-size="14">MINECRAFT AI ULTIMATE</text>
            </svg>
        """.trimIndent()
        return saveTextFile(context, safeName, svg, category = "IMAGE")
    }

    fun createZipArchive(
        context: Context,
        archiveName: String,
        files: Map<String, ByteArray>,
        category: String = "ARCHIVE",
    ): CreatedFileRecord {
        val safeName = sanitizeFileName(archiveName)
        val outFile = File(generatedDir(context), safeName)
        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            files.forEach { (path, data) ->
                val clean = FileSecurityValidator.sanitizeEntryPath(path) ?: return@forEach
                zos.putNextEntry(ZipEntry(clean))
                zos.write(data)
                zos.closeEntry()
            }
        }
        val hash = FileInputStream(outFile).use { FileSecurityValidator.sha256(it) }
        return CreatedFileRecord(
            file = outFile,
            fileName = safeName,
            mimeType = FileSecurityValidator.guessMimeType(safeName),
            category = category,
            sizeBytes = outFile.length(),
            sha256 = hash,
        )
    }

    fun inspectAndExtractArchive(
        context: Context,
        archiveName: String,
        inputStream: InputStream,
        extractToDisk: Boolean,
    ): ArchiveInspectionResult {
        val entries = mutableListOf<ArchiveEntryInfo>()
        val warnings = mutableListOf<String>()
        var totalUncompressed = 0L
        var manifestSummary: String? = null
        val targetFolder = if (extractToDisk) extractedDir(context, archiveName) else null

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null && entries.size < AppConfig.MAX_ZIP_ENTRIES) {
                val rawName = entry.name
                val cleanPath = FileSecurityValidator.sanitizeEntryPath(rawName)
                if (cleanPath == null) {
                    warnings += "BLOCKED path traversal entry: $rawName"
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                if (entry.isDirectory) {
                    entries += ArchiveEntryInfo(cleanPath, true, 0L, entry.compressedSize.coerceAtLeast(0L))
                    if (targetFolder != null) File(targetFolder, cleanPath).mkdirs()
                } else {
                    val buf = ByteArray(8192)
                    val previewOut = ByteArrayOutputStream()
                    var entryBytes = 0L
                    var read = zis.read(buf)
                    val outFile = if (targetFolder != null) {
                        File(targetFolder, cleanPath).also { it.parentFile?.mkdirs() }
                    } else null
                    val fos = outFile?.let { FileOutputStream(it) }
                    try {
                        while (read > 0) {
                            entryBytes += read
                            totalUncompressed += read
                            if (totalUncompressed > AppConfig.MAX_ZIP_UNCOMPRESSED_BYTES) {
                                warnings += "ZIP Bomb guard stopped extraction at 500 MB cap."
                                break
                            }
                            if (previewOut.size() < 4096) {
                                val toCopy = minOf(read, 4096 - previewOut.size())
                                previewOut.write(buf, 0, toCopy)
                            }
                            fos?.write(buf, 0, read)
                            read = zis.read(buf)
                        }
                    } finally {
                        fos?.close()
                    }

                    val (safeEntry, err) = FileSecurityValidator.isSafeZipEntry(
                        cleanPath,
                        entryBytes,
                        entry.compressedSize.coerceAtLeast(0L),
                    )
                    if (!safeEntry && err != null) warnings += err

                    val previewBytes = previewOut.toByteArray()
                    val classVer = parseJavaClassVersion(cleanPath, previewBytes)
                    val snippet = if (classVer != null) {
                        "Java bytecode ($classVer)"
                    } else if (cleanPath.endsWith(".json", true) ||
                        cleanPath.endsWith(".mcmeta", true) ||
                        cleanPath.endsWith(".toml", true) ||
                        cleanPath.endsWith(".java", true) ||
                        cleanPath.endsWith(".js", true) ||
                        cleanPath.endsWith(".yml", true) ||
                        cleanPath.endsWith(".txt", true) ||
                        cleanPath.endsWith(".properties", true)
                    ) {
                        previewBytes.toString(Charsets.UTF_8).take(1200)
                    } else {
                        "Binary (${AppConfig.formatBytes(entryBytes)})"
                    }

                    if (cleanPath.endsWith("manifest.json", true) ||
                        cleanPath.endsWith("fabric.mod.json", true) ||
                        cleanPath.endsWith("mods.toml", true) ||
                        cleanPath.endsWith("pack.mcmeta", true) ||
                        cleanPath.endsWith("plugin.yml", true)
                    ) {
                        manifestSummary = "[$cleanPath]\n${previewBytes.toString(Charsets.UTF_8).take(1400)}"
                    }

                    entries += ArchiveEntryInfo(
                        path = cleanPath,
                        isDirectory = false,
                        sizeBytes = entryBytes,
                        compressedBytes = entry.compressedSize.coerceAtLeast(0L),
                        previewSnippet = snippet,
                        javaClassVersion = classVer,
                    )
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        return ArchiveInspectionResult(
            archiveName = archiveName,
            totalEntries = entries.size,
            totalUncompressedBytes = totalUncompressed,
            entries = entries,
            manifestSummary = manifestSummary,
            suspiciousWarnings = warnings,
            extractedFolder = targetFolder,
        )
    }

    private fun parseJavaClassVersion(path: String, header: ByteArray): String? {
        if (!path.endsWith(".class", true) || header.size < 8) return null
        val isCafeBabe = (header[0].toInt() and 0xFF) == 0xCA &&
            (header[1].toInt() and 0xFF) == 0xFE &&
            (header[2].toInt() and 0xFF) == 0xBA &&
            (header[3].toInt() and 0xFF) == 0xBE
        if (!isCafeBabe) return null
        val major = ((header[6].toInt() and 0xFF) shl 8) or (header[7].toInt() and 0xFF)
        val javaVer = when (major) {
            52 -> "Java 8"
            55 -> "Java 11"
            61 -> "Java 17"
            65 -> "Java 21"
            66 -> "Java 22"
            67 -> "Java 23"
            else -> "Major $major"
        }
        return "$javaVer (class v$major)"
    }

    // --- Real Format Conversions ---

    fun convertImageBytes(
        context: Context,
        sourceBytes: ByteArray,
        targetName: String,
        targetFormat: String,
    ): CreatedFileRecord {
        val bitmap = BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size)
            ?: throw IllegalArgumentException("Tidak dapat mendekode gambar sumber.")
        return convertBitmap(context, bitmap, targetName, targetFormat)
    }

    fun convertBitmap(
        context: Context,
        bitmap: Bitmap,
        targetName: String,
        targetFormat: String,
    ): CreatedFileRecord {
        val fmt = targetFormat.uppercase(Locale.US)
        val compressFormat = when (fmt) {
            "JPG", "JPEG" -> Bitmap.CompressFormat.JPEG
            "WEBP" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            else -> Bitmap.CompressFormat.PNG
        }
        val ext = when (fmt) {
            "JPG", "JPEG" -> "jpg"
            "WEBP" -> "webp"
            else -> "png"
        }
        val base = targetName.substringBeforeLast('.')
        val out = ByteArrayOutputStream()
        bitmap.compress(compressFormat, 92, out)
        return saveBytesFile(context, "$base.$ext", out.toByteArray(), category = "IMAGE")
    }

    fun jsonToYaml(jsonText: String): String {
        val trimmed = jsonText.trim()
        return when {
            trimmed.startsWith("{") -> jsonObjectToYaml(JSONObject(trimmed), 0)
            trimmed.startsWith("[") -> jsonArrayToYaml(JSONArray(trimmed), 0)
            else -> throw IllegalArgumentException("Input bukan JSON valid.")
        }
    }

    private fun jsonObjectToYaml(obj: JSONObject, indent: Int): String {
        val sb = StringBuilder()
        val pad = "  ".repeat(indent)
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.get(k)
            when (v) {
                is JSONObject -> sb.append("$pad$k:\n").append(jsonObjectToYaml(v, indent + 1))
                is JSONArray -> sb.append("$pad$k:\n").append(jsonArrayToYaml(v, indent + 1))
                is String -> sb.append("$pad$k: \"${v.replace("\"", "\\\"")}\"\n")
                else -> sb.append("$pad$k: $v\n")
            }
        }
        return sb.toString()
    }

    private fun jsonArrayToYaml(arr: JSONArray, indent: Int): String {
        val sb = StringBuilder()
        val pad = "  ".repeat(indent)
        for (i in 0 until arr.length()) {
            val v = arr.get(i)
            when (v) {
                is JSONObject -> {
                    val nested = jsonObjectToYaml(v, indent + 1).trimStart()
                    sb.append("$pad- $nested")
                }
                is JSONArray -> sb.append("$pad-\n").append(jsonArrayToYaml(v, indent + 1))
                is String -> sb.append("$pad- \"${v.replace("\"", "\\\"")}\"\n")
                else -> sb.append("$pad- $v\n")
            }
        }
        return sb.toString()
    }

    fun yamlToJson(yamlText: String): String {
        val obj = JSONObject()
        yamlText.lines().forEach { line ->
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) return@forEach
            val sep = clean.indexOf(':')
            if (sep > 0) {
                val key = clean.substring(0, sep).trim()
                val rawVal = clean.substring(sep + 1).trim().trim('"')
                val parsed: Any = when {
                    rawVal.equals("true", true) -> true
                    rawVal.equals("false", true) -> false
                    rawVal.toLongOrNull() != null -> rawVal.toLong()
                    rawVal.toDoubleOrNull() != null -> rawVal.toDouble()
                    else -> rawVal
                }
                obj.put(key, parsed)
            }
        }
        return obj.toString(2)
    }

    fun jsonArrayToCsv(jsonText: String): String {
        val arr = JSONArray(jsonText.trim())
        if (arr.length() == 0) return ""
        val first = arr.optJSONObject(0)
        if (first == null) {
            val sb = StringBuilder("value\n")
            for (i in 0 until arr.length()) {
                sb.append(escapeCsv(arr.opt(i)?.toString().orEmpty())).append('\n')
            }
            return sb.toString()
        }
        val headers = first.keys().asSequence().toList()
        val sb = StringBuilder()
        sb.append(headers.joinToString(",") { escapeCsv(it) }).append('\n')
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            sb.append(headers.joinToString(",") { escapeCsv(row.opt(it)?.toString().orEmpty()) }).append('\n')
        }
        return sb.toString()
    }

    fun csvToJson(csvText: String): String {
        val lines = csvText.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return "[]"
        val headers = lines.first().split(',').map { it.trim().trim('"') }
        val arr = JSONArray()
        lines.drop(1).forEach { line ->
            val vals = line.split(',').map { it.trim().trim('"') }
            val obj = JSONObject()
            headers.forEachIndexed { idx, h ->
                obj.put(h, vals.getOrElse(idx) { "" })
            }
            arr.put(obj)
        }
        return arr.toString(2)
    }

    private fun escapeCsv(s: String): String =
        if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"${s.replace("\"", "\"\"")}\"" else s

    fun jsonToXml(jsonText: String, rootTag: String = "root"): String {
        val obj = JSONObject(jsonText.trim())
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<$rootTag>\n${toXmlBody(obj, 1)}</$rootTag>\n"
    }

    private fun toXmlBody(obj: JSONObject, indent: Int): String {
        val sb = StringBuilder()
        val pad = "  ".repeat(indent)
        obj.keys().forEach { key ->
            val safeTag = key.replace(Regex("[^a-zA-Z0-9_.-]"), "_")
            when (val v = obj.get(key)) {
                is JSONObject -> sb.append("$pad<$safeTag>\n${toXmlBody(v, indent + 1)}$pad</$safeTag>\n")
                is JSONArray -> {
                    for (i in 0 until v.length()) {
                        val item = v.get(i)
                        if (item is JSONObject) {
                            sb.append("$pad<$safeTag>\n${toXmlBody(item, indent + 1)}$pad</$safeTag>\n")
                        } else {
                            sb.append("$pad<$safeTag>${xmlEscape(item.toString())}</$safeTag>\n")
                        }
                    }
                }
                else -> sb.append("$pad<$safeTag>${xmlEscape(v.toString())}</$safeTag>\n")
            }
        }
        return sb.toString()
    }

    private fun xmlEscape(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun shareFile(context: Context, file: File) {
        if (!file.exists()) return
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = FileSecurityValidator.guessMimeType(file.name)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Export ${file.name}")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun listLocalGeneratedFiles(context: Context): List<File> {
        val dir = generatedDir(context)
        return dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }
}
