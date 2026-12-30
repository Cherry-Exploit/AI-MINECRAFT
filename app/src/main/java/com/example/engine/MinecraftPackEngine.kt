package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.abs

data class RepairResult(
    val originalText: String,
    val repairedText: String,
    val backupFileName: String?,
    val changes: List<String>,
    val isValidAfter: Boolean,
)

data class MergeConflict(
    val path: String,
    val sourceA: String,
    val sourceB: String,
    val kind: String, // NAMESPACE, RESOURCE, IDENTIFIER, MANIFEST
)

data class MergePreview(
    val mergedEntries: Map<String, ByteArray>,
    val conflicts: List<MergeConflict>,
    val totalInputArchives: Int,
)

data class MigrationReport(
    val sourcePlatform: String,
    val targetPlatform: String,
    val sourceVersion: String,
    val targetVersion: String,
    val convertedJson: String,
    val changes: List<String>,
    val compatibilityWarnings: List<String>,
    val createdArchive: CreatedFileRecord?,
)

object MinecraftPackEngine {

    fun parseVersionTriple(version: String): List<Int> {
        val nums = Regex("\\d+").findAll(version).map { it.value.toIntOrNull() ?: 0 }.toList()
        return listOf(nums.getOrElse(0) { 1 }, nums.getOrElse(1) { 21 }, nums.getOrElse(2) { 0 })
    }

    fun javaPackFormatFor(mcVersion: String): Int = when {
        mcVersion.startsWith("1.21.4") -> 61
        mcVersion.startsWith("1.21.2") || mcVersion.startsWith("1.21.3") -> 57
        mcVersion.startsWith("1.21") -> 48
        mcVersion.startsWith("1.20.6") || mcVersion.startsWith("1.20.5") -> 41
        mcVersion.startsWith("1.20.4") || mcVersion.startsWith("1.20.3") -> 26
        mcVersion.startsWith("1.20.2") -> 18
        mcVersion.startsWith("1.20") -> 15
        else -> 12
    }

    fun bedrockManifestJson(
        packName: String,
        description: String,
        mcVersion: String,
        isResourcePack: Boolean,
        linkedBehaviorUuid: String? = null,
    ): String {
        val ver = parseVersionTriple(mcVersion)
        val headerUuid = UUID.randomUUID().toString()
        val moduleUuid = UUID.randomUUID().toString()
        val moduleType = if (isResourcePack) "resources" else "data"
        val deps = if (linkedBehaviorUuid != null) {
            JSONArray().put(
                JSONObject()
                    .put("uuid", linkedBehaviorUuid)
                    .put("version", JSONArray(listOf(1, 0, 0)))
            )
        } else null

        val root = JSONObject()
            .put("format_version", 2)
            .put(
                "header",
                JSONObject()
                    .put("name", packName)
                    .put("description", description)
                    .put("uuid", headerUuid)
                    .put("version", JSONArray(listOf(1, 0, 0)))
                    .put("min_engine_version", JSONArray(ver))
            )
            .put(
                "modules",
                JSONArray().put(
                    JSONObject()
                        .put("type", moduleType)
                        .put("uuid", moduleUuid)
                        .put("version", JSONArray(listOf(1, 0, 0)))
                )
            )
        if (deps != null) root.put("dependencies", deps)
        return root.toString(2)
    }

    fun buildBedrockMcAddon(
        context: Context,
        modName: String,
        namespace: String,
        mcVersion: String,
        itemName: String,
        description: String,
    ): CreatedFileRecord {
        val ns = namespace.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "_").ifBlank { "mcai" }
        val itemId = itemName.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "_").ifBlank { "emerald_blade" }
        val bpUuid = UUID.randomUUID().toString()
        val verTriple = parseVersionTriple(mcVersion)

        val bpManifest = JSONObject()
            .put("format_version", 2)
            .put(
                "header",
                JSONObject()
                    .put("name", "$modName BP")
                    .put("description", description)
                    .put("uuid", bpUuid)
                    .put("version", JSONArray(listOf(1, 0, 0)))
                    .put("min_engine_version", JSONArray(verTriple))
            )
            .put(
                "modules",
                JSONArray().put(
                    JSONObject()
                        .put("type", "data")
                        .put("uuid", UUID.randomUUID().toString())
                        .put("version", JSONArray(listOf(1, 0, 0)))
                )
            )
            .toString(2)

        val rpManifest = bedrockManifestJson("$modName RP", "$description (Resources)", mcVersion, true, bpUuid)
        val itemJson = JSONObject()
            .put("format_version", if (verTriple[1] >= 21) "1.21.40" else "1.20.80")
            .put(
                "minecraft:item",
                JSONObject()
                    .put(
                        "description",
                        JSONObject()
                            .put("identifier", "$ns:$itemId")
                            .put("menu_category", JSONObject().put("category", "equipment"))
                    )
                    .put(
                        "components",
                        JSONObject()
                            .put("minecraft:icon", itemId)
                            .put("minecraft:max_stack_size", 1)
                            .put("minecraft:damage", 10)
                            .put("minecraft:hand_equipped", true)
                            .put("minecraft:display_name", JSONObject().put("value", itemName))
                    )
            )
            .toString(2)

        val recipeJson = JSONObject()
            .put("format_version", "1.20.10")
            .put(
                "minecraft:recipe_shaped",
                JSONObject()
                    .put("description", JSONObject().put("identifier", "$ns:${itemId}_recipe"))
                    .put("tags", JSONArray().put("crafting_table"))
                    .put("pattern", JSONArray().put(" E ").put(" E ").put(" S "))
                    .put(
                        "key",
                        JSONObject()
                            .put("E", JSONObject().put("item", "minecraft:emerald"))
                            .put("S", JSONObject().put("item", "minecraft:stick"))
                    )
                    .put("result", JSONObject().put("item", "$ns:$itemId"))
            )
            .toString(2)

        val itemTexAtlas = JSONObject()
            .put("resource_pack_name", ns)
            .put("texture_name", "atlas.items")
            .put(
                "texture_data",
                JSONObject().put(
                    itemId,
                    JSONObject().put("textures", "textures/items/$itemId")
                )
            )
            .toString(2)

        val texturePng = generatePixelTexturePng(16, "emerald_sword", Color.parseColor("#10B981"), Color.parseColor("#84CC16"))
        val packIconPng = generatePixelTexturePng(64, "core_block", Color.parseColor("#10B981"), Color.parseColor("#4ADE80"))

        val files = linkedMapOf(
            "behavior_pack/manifest.json" to bpManifest.toByteArray(),
            "behavior_pack/pack_icon.png" to packIconPng,
            "behavior_pack/items/$itemId.json" to itemJson.toByteArray(),
            "behavior_pack/recipes/${itemId}_recipe.json" to recipeJson.toByteArray(),
            "resource_pack/manifest.json" to rpManifest.toByteArray(),
            "resource_pack/pack_icon.png" to packIconPng,
            "resource_pack/textures/item_texture.json" to itemTexAtlas.toByteArray(),
            "resource_pack/textures/items/$itemId.png" to texturePng,
            "resource_pack/texts/en_US.lang" to "item.$ns:$itemId=$itemName\n".toByteArray(),
        )
        return UniversalFileEngine.createZipArchive(context, "${ns}_${itemId}.mcaddon", files, category = "MINECRAFT")
    }

    fun buildJavaModProjectZip(
        context: Context,
        modName: String,
        modIdRaw: String,
        loader: String,
        mcVersion: String,
        itemName: String,
    ): CreatedFileRecord {
        val modId = modIdRaw.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "_").ifBlank { "mcai_mod" }
        val itemId = itemName.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "_").ifBlank { "emerald_blade" }
        val className = modId.split('_').joinToString("") { it.replaceFirstChar { c -> c.uppercase() } } + "Mod"
        val packFormat = javaPackFormatFor(mcVersion)
        val pkg = "com.mcai.$modId"

        val files = linkedMapOf<String, ByteArray>()
        when (loader.uppercase(Locale.US)) {
            "DATAPACK" -> {
                files["pack.mcmeta"] = JSONObject()
                    .put("pack", JSONObject().put("pack_format", packFormat).put("description", modName))
                    .toString(2).toByteArray()
                files["data/$modId/function/give_$itemId.mcfunction"] =
                    "give @s minecraft:emerald[minecraft:custom_name='\"$itemName\"'] 1\n".toByteArray()
                files["data/$modId/recipe/$itemId.json"] = JSONObject()
                    .put("type", "minecraft:crafting_shaped")
                    .put("pattern", JSONArray().put(" E ").put(" E ").put(" S "))
                    .put(
                        "key",
                        JSONObject()
                            .put("E", JSONObject().put("item", "minecraft:emerald"))
                            .put("S", JSONObject().put("item", "minecraft:stick"))
                    )
                    .put("result", JSONObject().put("id", "minecraft:emerald").put("count", 1))
                    .toString(2).toByteArray()
            }
            "PLUGIN" -> {
                files["src/main/resources/plugin.yml"] = """
                    name: $className
                    version: 1.0.0
                    main: $pkg.$className
                    api-version: '${mcVersion.substringBeforeLast('.')}'
                    description: Generated by MINECRAFT AI ULTIMATE
                """.trimIndent().toByteArray()
                files["src/main/java/${pkg.replace('.', '/')}/$className.java"] = """
                    package $pkg;
                    import org.bukkit.plugin.java.JavaPlugin;

                    public class $className extends JavaPlugin {
                        @Override
                        public void onEnable() {
                            getLogger().info("$modName enabled for $mcVersion!");
                        }
                    }
                """.trimIndent().toByteArray()
            }
            else -> {
                // Fabric / Forge / NeoForge Gradle project skeleton
                val metaPath = when (loader.uppercase(Locale.US)) {
                    "FORGE", "NEOFORGE" -> "src/main/resources/META-INF/mods.toml"
                    else -> "src/main/resources/fabric.mod.json"
                }
                val metaBody = if (loader.uppercase(Locale.US) == "FABRIC") {
                    JSONObject()
                        .put("schemaVersion", 1)
                        .put("id", modId)
                        .put("version", "1.0.0")
                        .put("name", modName)
                        .put("environment", "*")
                        .put("entrypoints", JSONObject().put("main", JSONArray().put("$pkg.$className")))
                        .put("depends", JSONObject().put("fabricloader", ">=0.16.0").put("minecraft", "~$mcVersion"))
                        .toString(2)
                } else {
                    """
                    modLoader="javafml"
                    loaderVersion="[4,)"
                    license="MIT"
                    [[mods]]
                    modId="$modId"
                    version="1.0.0"
                    displayName="$modName"
                    description='''Generated by MINECRAFT AI ULTIMATE ($loader $mcVersion)'''
                    """.trimIndent()
                }
                val javaMain = when (loader.uppercase(Locale.US)) {
                    "FORGE" -> """
                        package $pkg;
                        import net.minecraftforge.fml.common.Mod;
                        @Mod("$modId")
                        public class $className {
                            public static final String MOD_ID = "$modId";
                            public $className() {
                                // Register $itemName ($modId:$itemId) via DeferredRegister
                            }
                        }
                    """.trimIndent()
                    "NEOFORGE" -> """
                        package $pkg;
                        import net.neoforged.fml.common.Mod;
                        @Mod("$modId")
                        public class $className {
                            public static final String MOD_ID = "$modId";
                            public $className() {
                                // Register $itemName ($modId:$itemId) via DeferredRegister.Items
                            }
                        }
                    """.trimIndent()
                    else -> """
                        package $pkg;
                        import net.fabricmc.api.ModInitializer;
                        import net.minecraft.item.Item;
                        import net.minecraft.registry.Registries;
                        import net.minecraft.registry.Registry;
                        import net.minecraft.util.Identifier;

                        public class $className implements ModInitializer {
                            public static final String MOD_ID = "$modId";
                            public static final Item CUSTOM_ITEM = Registry.register(
                                Registries.ITEM,
                                Identifier.of(MOD_ID, "$itemId"),
                                new Item(new Item.Settings())
                            );

                            @Override
                            public void onInitialize() {
                                System.out.println("$modName initialized ($mcVersion)");
                            }
                        }
                    """.trimIndent()
                }

                files[metaPath] = metaBody.toByteArray()
                files["build.gradle"] = """
                    plugins { id 'java' }
                    group = '$pkg'
                    version = '1.0.0'
                    // Target Loader: $loader | Minecraft: $mcVersion
                    java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
                """.trimIndent().toByteArray()
                files["settings.gradle"] = "rootProject.name = '$modId'\n".toByteArray()
                files["src/main/java/${pkg.replace('.', '/')}/$className.java"] = javaMain.toByteArray()
                files["src/main/resources/assets/$modId/textures/item/$itemId.png"] =
                    generatePixelTexturePng(16, "emerald_sword", Color.parseColor("#10B981"), Color.parseColor("#84CC16"))
                files["src/main/resources/assets/$modId/models/item/$itemId.json"] = JSONObject()
                    .put("parent", "minecraft:item/handheld")
                    .put("textures", JSONObject().put("layer0", "$modId:item/$itemId"))
                    .toString(2).toByteArray()
                files["src/main/resources/assets/$modId/lang/en_us.json"] = JSONObject()
                    .put("item.$modId.$itemId", itemName)
                    .toString(2).toByteArray()
            }
        }
        return UniversalFileEngine.createZipArchive(
            context,
            "${modId}_${loader.lowercase(Locale.US)}_$mcVersion.zip",
            files,
            category = "MINECRAFT",
        )
    }

    fun migrateVersion(
        context: Context,
        platform: String,
        sourceVersion: String,
        targetVersion: String,
        rawJson: String,
    ): MigrationReport {
        val changes = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val convertedText: String
        var archive: CreatedFileRecord? = null

        if (platform.equals("BEDROCK", true)) {
            val targetTriple = parseVersionTriple(targetVersion)
            val srcTriple = parseVersionTriple(sourceVersion)
            val repaired = repairJsonText(rawJson)
            val obj = try { JSONObject(repaired.repairedText) } catch (_: Exception) {
                JSONObject().put("format_version", 2)
            }
            if (obj.has("header")) {
                obj.getJSONObject("header").put("min_engine_version", JSONArray(targetTriple))
                changes += "Updated header.min_engine_version: $sourceVersion -> $targetVersion"
            } else if (obj.has("format_version")) {
                val targetFmt = if (targetTriple[1] >= 26) "1.26.0" else targetVersion
                obj.put("format_version", targetFmt)
                changes += "Updated format_version -> $targetFmt"
            }
            if (targetTriple[1] < srcTriple[1]) {
                warnings += "Downgrade detected ($sourceVersion -> $targetVersion): verify newer item/block components are supported."
            }
            if (srcTriple[1] < 21 && targetTriple[1] >= 21) {
                warnings += "Upgrade note: minecraft:creative_category moved to menu_category in modern Bedrock."
            }
            convertedText = obj.toString(2)
            archive = UniversalFileEngine.saveTextFile(
                context,
                "migrated_bedrock_${sourceVersion}_to_${targetVersion}.json",
                convertedText,
                category = "MINECRAFT",
            )
        } else {
            val srcFmt = javaPackFormatFor(sourceVersion)
            val dstFmt = javaPackFormatFor(targetVersion)
            val repaired = repairJsonText(rawJson)
            val obj = try { JSONObject(repaired.repairedText) } catch (_: Exception) {
                JSONObject().put("pack", JSONObject().put("pack_format", srcFmt).put("description", "Migrated pack"))
            }
            if (obj.has("pack")) {
                obj.getJSONObject("pack").put("pack_format", dstFmt)
                changes += "Updated pack.pack_format: $srcFmt ($sourceVersion) -> $dstFmt ($targetVersion)"
            }
            if (obj.has("depends")) {
                obj.getJSONObject("depends").put("minecraft", "~$targetVersion")
                changes += "Updated fabric.mod.json depends.minecraft -> ~$targetVersion"
            }
            if (sourceVersion.startsWith("1.20") && targetVersion.startsWith("1.21")) {
                warnings += "Java 1.20.x -> 1.21: folders renamed singular (functions->function, recipes->recipe, loot_tables->loot_table) & NBT replaced by Data Components."
            } else if (sourceVersion.startsWith("1.21") && targetVersion.startsWith("1.20")) {
                warnings += "Java 1.21 -> 1.20.x: revert Data Components to legacy NBT tags and plural datapack folders."
            }
            convertedText = obj.toString(2)
            archive = UniversalFileEngine.saveTextFile(
                context,
                "migrated_java_${sourceVersion}_to_${targetVersion}.json",
                convertedText,
                category = "MINECRAFT",
            )
        }

        return MigrationReport(
            sourcePlatform = platform,
            targetPlatform = platform,
            sourceVersion = sourceVersion,
            targetVersion = targetVersion,
            convertedJson = convertedText,
            changes = changes,
            compatibilityWarnings = warnings,
            createdArchive = archive,
        )
    }

    fun repairJsonText(raw: String, createBackup: Boolean = false, context: Context? = null): RepairResult {
        val changes = mutableListOf<String>()
        var backupName: String? = null
        if (createBackup && context != null) {
            val backup = UniversalFileEngine.saveTextFile(
                context,
                "backup_${System.currentTimeMillis()}.json",
                raw,
                category = "BACKUP",
            )
            backupName = backup.fileName
        }

        var text = raw.trim()
        if (text.contains("//") || text.contains("/*")) {
            text = text.replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
                .replace(Regex("(?m)^\\s*//.*$"), "")
            changes += "Removed JSON comments (// or /* */)."
        }
        val withoutTrailingCommas = text.replace(Regex(",\\s*([}\\]])"), "$1")
        if (withoutTrailingCommas != text) {
            text = withoutTrailingCommas
            changes += "Removed trailing commas before } or ]."
        }
        if (text.contains('\'')) {
            text = text.replace('\'', '"')
            changes += "Normalized single quotes to double quotes."
        }

        var valid = false
        var formatted = text
        try {
            val obj = JSONObject(text)
            if (obj.has("header")) {
                val hdr = obj.getJSONObject("header")
                if (!hdr.has("uuid") || hdr.optString("uuid").length < 30) {
                    hdr.put("uuid", UUID.randomUUID().toString())
                    changes += "Generated missing/invalid Bedrock manifest header UUID v4."
                }
                if (!hdr.has("version")) {
                    hdr.put("version", JSONArray(listOf(1, 0, 0)))
                    changes += "Added missing header.version [1, 0, 0]."
                }
            }
            formatted = obj.toString(2)
            valid = true
        } catch (_: Exception) {
            try {
                formatted = JSONArray(text).toString(2)
                valid = true
            } catch (_: Exception) {
                changes += "Manual syntax inspection still needed (unbalanced braces or invalid token)."
            }
        }
        if (valid && changes.isEmpty()) changes += "JSON validated cleanly — no syntax repairs needed."

        return RepairResult(
            originalText = raw,
            repairedText = formatted,
            backupFileName = backupName,
            changes = changes,
            isValidAfter = valid,
        )
    }

    fun analyzeMergeArchives(sources: List<Pair<String, InputStream>>): MergePreview {
        val merged = linkedMapOf<String, ByteArray>()
        val ownerMap = mutableMapOf<String, String>()
        val conflicts = mutableListOf<MergeConflict>()

        sources.forEach { (archiveName, stream) ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                var count = 0
                while (entry != null && count < 1000) {
                    val clean = FileSecurityValidator.sanitizeEntryPath(entry.name)
                    if (!entry.isDirectory && clean != null) {
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(4096)
                        var read = zis.read(buf)
                        while (read > 0 && out.size() < 20 * 1024 * 1024) {
                            out.write(buf, 0, read)
                            read = zis.read(buf)
                        }
                        val existingOwner = ownerMap[clean]
                        if (existingOwner != null) {
                            val kind = when {
                                clean.endsWith("manifest.json", true) || clean.endsWith("fabric.mod.json", true) -> "MANIFEST"
                                clean.contains("textures/") || clean.contains("models/") -> "RESOURCE"
                                clean.contains("items/") || clean.contains("blocks/") || clean.contains("entities/") -> "IDENTIFIER"
                                else -> "NAMESPACE"
                            }
                            conflicts += MergeConflict(clean, existingOwner, archiveName, kind)
                        } else {
                            merged[clean] = out.toByteArray()
                            ownerMap[clean] = archiveName
                        }
                        count++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        return MergePreview(merged, conflicts, sources.size)
    }

    fun generatePixelTextureBitmap(
        size: Int,
        preset: String,
        primaryColor: Int,
        accentColor: Int,
    ): Bitmap {
        val dim = size.coerceIn(8, 128)
        val bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
        val dark = darken(primaryColor, 0.45f)
        val light = lighten(accentColor, 0.25f)

        for (y in 0 until dim) {
            for (x in 0 until dim) {
                val u = x.toFloat() / dim
                val v = y.toFloat() / dim
                val noise = ((x * 37 + y * 17) % 11) - 5
                val pixel = when (preset) {
                    "emerald_sword" -> {
                        val diag = abs((dim - 1 - y) - x)
                        when {
                            diag <= dim / 10 && u in 0.25f..0.85f && v in 0.1f..0.72f ->
                                if (diag == 0) light else if (noise > 1) accentColor else primaryColor
                            x in (dim / 5)..(dim / 2) && y in (dim / 2)..(dim * 4 / 5) && abs(x + y - dim) <= dim / 7 ->
                                dark
                            x <= dim / 4 && y >= dim * 3 / 4 && abs((dim - 1 - y) - x) <= dim / 12 ->
                                Color.rgb(120, 82, 42)
                            else -> Color.TRANSPARENT
                        }
                    }
                    "gem_item" -> {
                        val cx = abs(u - 0.5f)
                        val cy = abs(v - 0.5f)
                        val dist = cx + cy
                        when {
                            dist < 0.24f -> if (noise > 0) light else accentColor
                            dist < 0.42f -> if (u + v < 1.0f) primaryColor else dark
                            else -> Color.TRANSPARENT
                        }
                    }
                    "ore_block" -> {
                        val isBorder = x == 0 || y == 0 || x == dim - 1 || y == dim - 1
                        val isVein = ((x * 13 + y * 29) % 19) < 4 && !isBorder
                        when {
                            isVein -> if (noise > 0) accentColor else primaryColor
                            isBorder -> Color.rgb(34, 40, 38)
                            else -> Color.rgb((68 + noise * 2).coerceIn(0, 255), (76 + noise * 2).coerceIn(0, 255), (72 + noise * 2).coerceIn(0, 255))
                        }
                    }
                    else -> {
                        // core_block futuristic voxel block
                        val border = x == 0 || y == 0 || x == dim - 1 || y == dim - 1
                        val inner = abs(u - 0.5f) < 0.22f && abs(v - 0.5f) < 0.22f
                        when {
                            inner -> if (abs(u - 0.5f) < 0.1f && abs(v - 0.5f) < 0.1f) light else accentColor
                            border -> dark
                            ((x + y) % 4 == 0) -> primaryColor
                            else -> Color.rgb(12, 32, 22)
                        }
                    }
                }
                bmp.setPixel(x, y, pixel)
            }
        }
        return bmp
    }

    fun generatePixelTexturePng(size: Int, preset: String, primaryColor: Int, accentColor: Int): ByteArray {
        val bmp = generatePixelTextureBitmap(size, preset, primaryColor, accentColor)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    fun upscaleNearestNeighbor(src: Bitmap, factor: Int): Bitmap {
        val f = factor.coerceIn(2, 4)
        return Bitmap.createScaledBitmap(src, src.width * f, src.height * f, false)
    }

    private fun darken(color: Int, factor: Float): Int = Color.argb(
        Color.alpha(color),
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255),
    )

    private fun lighten(color: Int, factor: Float): Int = Color.argb(
        Color.alpha(color),
        (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255),
    )
}
