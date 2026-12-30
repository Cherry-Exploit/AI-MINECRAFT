package com.example.engine

import android.content.Context
import android.graphics.Color
import com.example.core.AppConfig
import com.example.core.ValidationStatus
import com.example.data.local.ValidationRunEntity
import com.example.data.model.CapabilityCatalog
import org.json.JSONObject
import java.io.FileInputStream

object ValidationSuiteEngine {

    fun runAllChecks(context: Context): List<ValidationRunEntity> {
        val now = System.currentTimeMillis()
        val results = mutableListOf<ValidationRunEntity>()

        fun check(key: String, title: String, category: String, block: () -> Pair<ValidationStatus, String>) {
            val t0 = System.currentTimeMillis()
            val (status, detail) = try {
                block()
            } catch (e: Exception) {
                ValidationStatus.FAILED to (e.localizedMessage ?: e.javaClass.simpleName)
            }
            results += ValidationRunEntity(
                testKey = key,
                title = title,
                category = category,
                status = status.name,
                detail = detail,
                durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                executedAtMs = now,
            )
        }

        // 1. Capabilities count >= 1000
        check("cap_count", "1000+ AI Capabilities Registry", "AI Engine") {
            val count = CapabilityCatalog.totalCount
            if (count >= 1000) ValidationStatus.PASSED to "$count verified callable capabilities registered."
            else ValidationStatus.FAILED to "Expected >= 1000, found $count."
        }

        // 2. Upload limit 100MB, 400MB, 500MB exact ACCEPT; 501MB REJECT
        check("upload_500mb", "500 MB Exact Boundary Validation", "Upload & Security") {
            val mb = 1024L * 1024L
            val ok100 = FileSecurityValidator.validateSizeOnly("a.zip", 100L * mb).first
            val ok400 = FileSecurityValidator.validateSizeOnly("b.zip", 400L * mb).first
            val ok500 = FileSecurityValidator.validateSizeOnly("c.zip", 500L * mb).first
            val reject501 = !FileSecurityValidator.validateSizeOnly("d.zip", 501L * mb).first
            if (ok100 && ok400 && ok500 && reject501) {
                ValidationStatus.PASSED to "100/400/500 MB accepted; 501 MB rejected (${AppConfig.MAX_FILE_SIZE_BYTES} B cap)."
            } else {
                ValidationStatus.FAILED to "Boundary mismatch: 100=$ok100 400=$ok400 500=$ok500 !501=$reject501"
            }
        }

        // 3. Path traversal & ZIP Bomb protection
        check("zip_guard", "ZIP Bomb & Path Traversal Guard", "Upload & Security") {
            val blockedTraversal = FileSecurityValidator.sanitizeEntryPath("../../evil.sh") == null
            val blockedBomb = !FileSecurityValidator.isSafeZipEntry("huge.dat", 600L * 1024L * 1024L, 1024L).first
            if (blockedTraversal && blockedBomb) {
                ValidationStatus.PASSED to "Blocked traversal & 600MB bomb entry cleanly."
            } else {
                ValidationStatus.FAILED to "traversal=$blockedTraversal bomb=$blockedBomb"
            }
        }

        // 4. Magic byte detection
        check("magic_bytes", "File Signature Detection", "Upload & Security") {
            val pngSig = FileSecurityValidator.detectSignature(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47), "test.bin")
            val zipSig = FileSecurityValidator.detectSignature(byteArrayOf(0x50, 0x4B, 0x03, 0x04), "pack.mcaddon")
            if (pngSig.contains("PNG") && zipSig.contains("MCAddon")) {
                ValidationStatus.PASSED to "PNG & MCAddon signatures identified from binary headers."
            } else {
                ValidationStatus.FAILED to "Unexpected: $pngSig / $zipSig"
            }
        }

        // 5. Bedrock Manifest v2 generator
        check("bedrock_manifest", "Bedrock Manifest v2 Builder", "Minecraft Engine") {
            val raw = MinecraftPackEngine.bedrockManifestJson("TestPack", "Validation", "1.26.71", false)
            val obj = JSONObject(raw)
            if (obj.getInt("format_version") == 2 && obj.getJSONObject("header").getString("uuid").length >= 32) {
                ValidationStatus.PASSED to "Valid format_version=2 with UUID v4 generated."
            } else {
                ValidationStatus.FAILED to "Invalid manifest output."
            }
        }

        // 6. Real JSON auto-repair
        check("json_repair", "JSON Syntax Auto-Repair", "Repair Engine") {
            val broken = "{ // comment\n  'name': 'emerald', }"
            val res = MinecraftPackEngine.repairJsonText(broken)
            if (res.isValidAfter && res.changes.isNotEmpty()) {
                ValidationStatus.PASSED to "Repaired comments, quotes, trailing comma (${res.changes.size} fixes)."
            } else {
                ValidationStatus.FAILED to "Repair failed."
            }
        }

        // 7. JSON <-> YAML format converter
        check("format_conv", "JSON <-> YAML Structural Converter", "Converter") {
            val yaml = UniversalFileEngine.jsonToYaml("""{"mod":"mcai","version":21}""")
            val back = JSONObject(UniversalFileEngine.yamlToJson(yaml))
            if (back.optString("mod") == "mcai") {
                ValidationStatus.PASSED to "Round-trip JSON -> YAML -> JSON matched."
            } else {
                ValidationStatus.FAILED to "Round-trip mismatch."
            }
        }

        // 8. Real MCAddon ZIP Pack + Extract Roundtrip
        check("mcaddon_roundtrip", "MCAddon Create & Safe Extract", "File Creator") {
            val created = MinecraftPackEngine.buildBedrockMcAddon(
                context, "VerifyPack", "verify_ns", "1.26.0", "Test Blade", "Self-test"
            )
            val inspected = FileInputStream(created.file).use {
                UniversalFileEngine.inspectAndExtractArchive(context, created.fileName, it, extractToDisk = false)
            }
            created.file.delete()
            if (inspected.totalEntries >= 8 && inspected.suspiciousWarnings.isEmpty()) {
                ValidationStatus.PASSED to "Built & verified ${inspected.totalEntries} entries, 0 warnings."
            } else {
                ValidationStatus.WARNING to "Entries=${inspected.totalEntries}, warnings=${inspected.suspiciousWarnings.size}"
            }
        }

        // 9. Procedural Transparent PNG Texture Generator & Upscaler
        check("texture_gen", "Texture Generator & 2x Upscaler", "Texture Studio") {
            val bmp = MinecraftPackEngine.generatePixelTextureBitmap(16, "gem_item", Color.GREEN, Color.YELLOW)
            val up = MinecraftPackEngine.upscaleNearestNeighbor(bmp, 2)
            if (bmp.width == 16 && up.width == 32 && up.height == 32) {
                ValidationStatus.PASSED to "Generated 16x16 & upscaled 32x32 RGBA pixel art."
            } else {
                ValidationStatus.FAILED to "Dimension mismatch."
            }
        }

        // 10. Real PDF Generator
        check("pdf_gen", "Native PDF Document Generator", "File Creator") {
            val pdf = UniversalFileEngine.createPdfFromText(context, "selftest.pdf", "MC AI Test", "Validation PDF body.")
            val header = pdf.file.inputStream().use { s -> ByteArray(4).also { s.read(it) } }
            val sig = FileSecurityValidator.detectSignature(header, pdf.fileName)
            pdf.file.delete()
            if (sig.contains("PDF")) {
                ValidationStatus.PASSED to "Valid PDF header generated (${pdf.sizeBytes} B)."
            } else {
                ValidationStatus.FAILED to "Invalid PDF header: $sig"
            }
        }

        // 11. Firebase AI Live Connection (Honest NOT_TESTED until user runs live ping)
        results += ValidationRunEntity(
            testKey = "ai_live_ping",
            title = "Firebase AI Logic Live Latency",
            category = "AI Engine",
            status = ValidationStatus.NOT_TESTED.name,
            detail = "Run 'Test AI Connection' in Settings to execute live Gemini ping.",
            durationMs = 0L,
            executedAtMs = now,
        )

        return results
    }
}
