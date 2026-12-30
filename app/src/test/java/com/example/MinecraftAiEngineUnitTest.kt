package com.example

import com.example.core.AppConfig
import com.example.data.model.CapabilityCatalog
import com.example.data.model.CapabilityCategory
import com.example.engine.FileSecurityValidator
import com.example.engine.MinecraftPackEngine
import com.example.engine.UniversalFileEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MinecraftAiEngineUnitTest {

    @Test
    fun capabilitiesRegistryHasExact1000Across13Categories() {
        assertEquals(1000, CapabilityCatalog.totalCount)
        assertEquals(13, CapabilityCategory.entries.size)
        CapabilityCategory.entries.forEach { cat ->
            assertEquals(
                "Category ${cat.displayName} count mismatch",
                cat.targetCount,
                CapabilityCatalog.byCategory(cat).size,
            )
        }
    }

    @Test
    fun exact500MbBoundaryValidation() {
        val mb = 1024L * 1024L
        assertEquals(524_288_000L, AppConfig.MAX_FILE_SIZE_BYTES)
        assertTrue(FileSecurityValidator.validateSizeOnly("a.mcaddon", 100L * mb).first)
        assertTrue(FileSecurityValidator.validateSizeOnly("b.mcaddon", 400L * mb).first)
        assertTrue(FileSecurityValidator.validateSizeOnly("c.mcaddon", 500L * mb).first)
        assertFalse(FileSecurityValidator.validateSizeOnly("d.mcaddon", 501L * mb).first)
        assertFalse(FileSecurityValidator.validateSizeOnly("e.mcaddon", 500L * mb + 1L).first)
    }

    @Test
    fun pathTraversalAndZipBombProtection() {
        assertNull(FileSecurityValidator.sanitizeEntryPath("../secret.txt"))
        assertNull(FileSecurityValidator.sanitizeEntryPath("a/../../b"))
        assertEquals("behavior_pack/manifest.json", FileSecurityValidator.sanitizeEntryPath("/behavior_pack/manifest.json"))
        assertFalse(FileSecurityValidator.isSafeZipEntry("bomb.bin", 600L * 1024L * 1024L, 1024L).first)
        assertFalse(FileSecurityValidator.isSafeZipEntry("ratio.bin", 50L * 1024L * 1024L, 100L).first)
    }

    @Test
    fun jsonRepairFixesCommentsSingleQuotesTrailingCommaAndUuid() {
        val broken = "{ // comment\n 'format_version': 2, 'header': { 'name': 'Test', }, }"
        val res = MinecraftPackEngine.repairJsonText(broken)
        assertTrue(res.isValidAfter)
        assertTrue(res.changes.isNotEmpty())
        assertTrue(res.repairedText.contains("uuid"))
    }

    @Test
    fun magicByteSignatureDetection() {
        assertTrue(
            FileSecurityValidator.detectSignature(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47), "x.bin")
                .contains("PNG")
        )
        assertTrue(
            FileSecurityValidator.detectSignature(byteArrayOf(0x50, 0x4B, 0x03, 0x04), "addon.mcaddon")
                .contains("MCAddon")
        )
        assertTrue(
            FileSecurityValidator.detectSignature(byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte()), "A.class")
                .contains("Java Bytecode")
        )
    }

    @Test
    fun jsonToYamlAndBackMatches() {
        val yaml = UniversalFileEngine.jsonToYaml("""{"mod":"mcai","version":21}""")
        assertTrue(yaml.contains("mod: \"mcai\""))
        val back = UniversalFileEngine.yamlToJson(yaml)
        assertTrue(back.contains("\"mcai\""))
    }
}
