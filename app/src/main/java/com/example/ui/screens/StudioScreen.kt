package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppConfig
import com.example.engine.MinecraftPackEngine
import com.example.ui.MainViewModel
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DarkForestElevated
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.ForestBorder
import com.example.ui.theme.LimeBright
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.WarningAmber

private enum class StudioSection(val label: String) {
    CREATOR("Mod Creator"),
    CONVERTER("Converter"),
    MIGRATOR("Version Migrator"),
    REPAIR("Auto Repair"),
    MERGER("Pack Merger"),
    TEXTURE("Texture Studio"),
    ADVANCED("Models & Shaders"),
}

@Composable
fun StudioScreen(
    viewModel: MainViewModel,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var section by remember { mutableStateOf(StudioSection.CREATOR) }
    val busy by viewModel.studioBusy.collectAsStateWithLifecycle()
    val lastAiOutput by viewModel.lastStudioAiOutput.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = DarkForestElevated,
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MC Studio • 10 Advanced Tools", style = MaterialTheme.typography.headlineSmall, color = LimeBright)
                    Text(
                        "Real Java & Bedrock builders, converter, migrator, repair, merger, textures & scanners.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = LimeBright, strokeWidth = 2.dp)
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioSection.entries.forEach { sec ->
                val active = section == sec
                FilterChip(
                    selected = active,
                    onClick = { section = sec },
                    label = { Text(sec.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary.copy(alpha = 0.22f),
                        selectedLabelColor = EmeraldBright,
                    ),
                    modifier = Modifier.testTag("studio_tab_${sec.name.lowercase()}"),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                when (section) {
                    StudioSection.CREATOR -> CreatorPanel(viewModel, busy)
                    StudioSection.CONVERTER -> ConverterPanel(viewModel, busy)
                    StudioSection.MIGRATOR -> MigratorPanel(viewModel, busy)
                    StudioSection.REPAIR -> RepairPanel(viewModel)
                    StudioSection.MERGER -> MergerPanel(viewModel, busy)
                    StudioSection.TEXTURE -> TexturePanel(viewModel)
                    StudioSection.ADVANCED -> AdvancedToolsPanel(viewModel, busy)
                }
            }

            lastAiOutput?.let { out ->
                item {
                    CodeBlockCard(
                        language = "txt",
                        code = out,
                        fileName = "studio_output_${section.name.lowercase()}.txt",
                        onSaveFile = { name, code -> viewModel.saveCodeAsFile(name, code) },
                        onCopied = { onShowToast("Output disalin.") },
                    )
                }
            }
        }
    }
}

@Composable
private fun CreatorPanel(viewModel: MainViewModel, busy: Boolean) {
    var modName by remember { mutableStateOf("Emerald Expansion") }
    var namespace by remember { mutableStateOf("emerald_exp") }
    var edition by remember { mutableStateOf("BEDROCK") }
    var loader by remember { mutableStateOf("FABRIC") }
    var version by remember { mutableStateOf("1.26.71") }
    var itemName by remember { mutableStateOf("Emerald Katana") }
    var description by remember { mutableStateOf("Custom futuristic emerald weapon built by MINECRAFT AI ULTIMATE.") }
    val projects by viewModel.projects.collectAsStateWithLifecycle()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ForestBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Build, null, tint = LimeBright)
                Text("Real Mod & Addon Pack Builder", style = MaterialTheme.typography.titleMedium)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("BEDROCK", "JAVA").forEach { ed ->
                    FilterChip(
                        selected = edition == ed,
                        onClick = {
                            edition = ed
                            version = if (ed == "BEDROCK") "1.26.71" else "1.21.4"
                        },
                        label = { Text(ed) },
                    )
                }
            }

            if (edition == "JAVA") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("FABRIC", "FORGE", "NEOFORGE", "DATAPACK", "PLUGIN").forEach { l ->
                        FilterChip(selected = loader == l, onClick = { loader = l }, label = { Text(l) })
                    }
                }
            }

            OutlinedTextField(modName, { modName = it }, label = { Text("Mod / Addon Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(namespace, { namespace = it }, label = { Text("Namespace / ID") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(version, { version = it }, label = { Text("MC Version") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(itemName, { itemName = it }, label = { Text("Custom Item / Weapon Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(description, { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())

            Button(
                onClick = { viewModel.buildMinecraftPack(modName, namespace, edition, loader, version, itemName, description) },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("build_mc_pack_button"),
            ) {
                Text(if (edition == "BEDROCK") "Build Valid .MCADDON (BP + RP + PNG)" else "Build $loader Project .ZIP")
            }

            if (projects.isNotEmpty()) {
                Text("Project Tersimpan (${projects.size})", style = MaterialTheme.typography.titleSmall, color = EmeraldBright)
                projects.take(4).forEach { p ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.bodyMedium)
                            Text("${p.edition} • ${p.loader} • ${p.mcVersion}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusBadge(p.validationStatus, LimeBright)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConverterPanel(viewModel: MainViewModel, busy: Boolean) {
    var direction by remember { mutableStateOf("JAVA_TO_BEDROCK") }
    var sourceCode by remember {
        mutableStateOf(
            """
            // Sample Fabric Item Registration
            public static final Item EMERALD_BLADE = Registry.register(
                Registries.ITEM,
                Identifier.of("emerald_exp", "emerald_blade"),
                new SwordItem(ToolMaterials.NETHERITE, new Item.Settings().fireproof())
            );
            """.trimIndent()
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ForestBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.SwapHoriz, null, tint = LimeBright)
                Text("Universal Mod & Loader Converter", style = MaterialTheme.typography.titleMedium)
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "JAVA_TO_BEDROCK" to "Java → Bedrock",
                    "BEDROCK_TO_JAVA" to "Bedrock → Java",
                    "FABRIC_TO_FORGE" to "Fabric → Forge",
                    "FORGE_TO_NEOFORGE" to "Forge → NeoForge",
                ).forEach { (key, label) ->
                    FilterChip(selected = direction == key, onClick = { direction = key }, label = { Text(label) })
                }
            }

            OutlinedTextField(
                value = sourceCode,
                onValueChange = { sourceCode = it },
                label = { Text("Tempel Kode / JSON / Manifest Sumber") },
                minLines = 5,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    viewModel.runAiStudioTask(
                        taskTitle = "Konversi $direction",
                        prompt = "Convert this Minecraft implementation ($direction) accurately. Preserve behavior, resources, and textures. Include:\n1. Feature Detection & Missing Feature Report\n2. Exact Converted Code/JSON inside fenced code blocks\n3. Compatibility differences & closest alternatives\n\nSOURCE:\n$sourceCode",
                        systemRole = "You are a senior Minecraft Java & Bedrock porting engineer. Never just change file extensions; perform real API/JSON reconstruction.",
                    )
                },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text("Jalankan Konversi & Laporan Kompatibilitas")
            }
        }
    }
}

@Composable
private fun MigratorPanel(viewModel: MainViewModel, busy: Boolean) {
    var platform by remember { mutableStateOf("BEDROCK") }
    var srcVer by remember { mutableStateOf("1.26.71") }
    var dstVer by remember { mutableStateOf("1.26.0") }
    var rawJson by remember {
        mutableStateOf(MinecraftPackEngine.bedrockManifestJson("SamplePack", "Migration demo", "1.26.71", false))
    }
    val migration by viewModel.lastMigration.collectAsStateWithLifecycle()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ForestBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Update, null, tint = LimeBright)
                Text("Universal Version Converter", style = MaterialTheme.typography.titleMedium)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("BEDROCK", "JAVA").forEach { p ->
                    FilterChip(
                        selected = platform == p,
                        onClick = {
                            platform = p
                            if (p == "BEDROCK") {
                                srcVer = "1.26.71"
                                dstVer = "1.26.0"
                                rawJson = MinecraftPackEngine.bedrockManifestJson("SamplePack", "Migration demo", "1.26.71", false)
                            } else {
                                srcVer = "1.20.1"
                                dstVer = "1.21.4"
                                rawJson = """{"pack":{"pack_format":15,"description":"Java datapack"}}"""
                            }
                        },
                        label = { Text(p) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(srcVer, { srcVer = it }, label = { Text("Source Version") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(dstVer, { dstVer = it }, label = { Text("Target Version") }, singleLine = true, modifier = Modifier.weight(1f))
            }

            OutlinedTextField(
                value = rawJson,
                onValueChange = { rawJson = it },
                label = { Text("manifest.json / pack.mcmeta / fabric.mod.json") },
                minLines = 5,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = { viewModel.runVersionMigration(platform, srcVer, dstVer, rawJson) },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text("Migrasi $srcVer → $dstVer & Export JSON")
            }

            migration?.let { rep ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusBadge("MIGRATION REPORT • ${rep.sourceVersion} → ${rep.targetVersion}", EmeraldBright)
                    rep.changes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = LimeBright) }
                    rep.compatibilityWarnings.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = WarningAmber) }
                }
            }
        }
    }
}

@Composable
private fun RepairPanel(viewModel: MainViewModel) {
    var brokenInput by remember {
        mutableStateOf(
            """
            {
              // Broken Bedrock manifest example
              'format_version': 2,
              "header": {
                "name": "Damaged Addon",
                "description": "Missing UUID and trailing comma",
              },
            }
            """.trimIndent()
        )
    }
    val repair by viewModel.lastRepair.collectAsStateWithLifecycle()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ForestBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AutoFixHigh, null, tint = LimeBright)
                Text("Auto Repair Center (Backup + Diff)", style = MaterialTheme.typography.titleMedium)
            }

            OutlinedTextField(
                value = brokenInput,
                onValueChange = { brokenInput = it },
                label = { Text("Tempel JSON / Manifest Rusak") },
                minLines = 6,
                maxLines = 12,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = { viewModel.runRepairJson(brokenInput) },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text("Perbaiki Otomatis & Buat Backup")
            }

            repair?.let { res ->
                StatusBadge(if (res.isValidAfter) "PASSED • VALID JSON" else "WARNING • MANUAL CHECK", if (res.isValidAfter) EmeraldBright else WarningAmber)
                res.backupFileName?.let { Text("Backup tersimpan: $it", style = MaterialTheme.typography.labelSmall, color = LimeBright) }
                res.changes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                CodeBlockCard(
                    language = "json",
                    code = res.repairedText,
                    fileName = "repaired_manifest.json",
                    onSaveFile = { name, code -> viewModel.saveCodeAsFile(name, code) },
                    onCopied = {},
                )
            }
        }
    }
}

@Composable
private fun MergerPanel(viewModel: MainViewModel, busy: Boolean) {
    val mergePreview by viewModel.lastMergePreview.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.analyzeMergeUris(uris)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ForestBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Merge, null, tint = LimeBright)
                Text("Multi Mod / Addon Merger", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Deteksi konflik namespace, identifier, resource, dan manifest sebelum menggabungkan. Tidak pernah menimpa tanpa persetujuan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { picker.launch(arrayOf("application/zip", "*/*")) },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text("Pilih 2+ ZIP / MCPACK / MCADDON")
            }

            mergePreview?.let { preview ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBadge("${preview.totalInputArchives} Arsip", EmeraldBright)
                    StatusBadge("${preview.mergedEntries.size} File Unik", LimeBright)
                    StatusBadge("${preview.conflicts.size} Konflik", if (preview.conflicts.isEmpty()) EmeraldBright else WarningAmber)
                }
                preview.conflicts.take(10).forEach { c ->
                    Text("⚠ [${c.kind}] ${c.path} (${c.sourceA} vs ${c.sourceB})", style = MaterialTheme.typography.bodySmall, color = WarningAmber)
                }
                OutlinedButton(
                    onClick = { viewModel.exportMergedPack() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Setujui & Export Merged Pack (.ZIP)", color = LimeBright)
                }
            }
        }
    }
}

@Composable
private fun TexturePanel(viewModel: MainViewModel) {
    var preset by remember { mutableStateOf("emerald_sword") }
    var size by remember { mutableIntStateOf(16) }
    var primaryHex by remember { mutableStateOf(AndroidColor.parseColor("#10B981")) }
    var accentHex by remember { mutableStateOf(AndroidColor.parseColor("#84CC16")) }
    var upscale by remember { mutableIntStateOf(1) }

    val baseBmp = remember(preset, size, primaryHex, accentHex) {
        MinecraftPackEngine.generatePixelTextureBitmap(size, preset, primaryHex, accentHex)
    }
    val displayBmp: Bitmap = remember(baseBmp, upscale) {
        if (upscale > 1) MinecraftPackEngine.upscaleNearestNeighbor(baseBmp, upscale) else baseBmp
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ForestBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Palette, null, tint = LimeBright)
                Text("Procedural Pixel Texture Studio", style = MaterialTheme.typography.titleMedium)
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ObsidianBlack,
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                modifier = Modifier.size(160.dp),
            ) {
                Image(
                    bitmap = displayBmp.asImageBitmap(),
                    contentDescription = "Generated texture preview",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                )
            }
            Text("${displayBmp.width}x${displayBmp.height} px • Transparent RGBA", style = MaterialTheme.typography.labelSmall, color = EmeraldBright)

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("emerald_sword" to "Sword", "gem_item" to "Gem", "ore_block" to "Ore", "core_block" to "AI Core").forEach { (k, label) ->
                    FilterChip(selected = preset == k, onClick = { preset = k }, label = { Text(label) })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(16, 32, 64).forEach { s ->
                    FilterChip(selected = size == s, onClick = { size = s }, label = { Text("${s}px") })
                }
                FilterChip(selected = upscale == 2, onClick = { upscale = if (upscale == 2) 1 else 2 }, label = { Text("2x Upscale") })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Emerald" to (AndroidColor.parseColor("#10B981") to AndroidColor.parseColor("#84CC16")),
                    "Neon" to (AndroidColor.parseColor("#22C55E") to AndroidColor.parseColor("#4ADE80")),
                    "Crimson" to (AndroidColor.parseColor("#EF4444") to AndroidColor.parseColor("#F59E0B")),
                    "Abyss" to (AndroidColor.parseColor("#06B6D4") to AndroidColor.parseColor("#A78BFA")),
                ).forEach { (name, colors) ->
                    FilterChip(
                        selected = primaryHex == colors.first,
                        onClick = { primaryHex = colors.first; accentHex = colors.second },
                        label = { Text(name) },
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.exportTexturePng(displayBmp, "${preset}_${displayBmp.width}.png", "PNG") },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                    modifier = Modifier.weight(1f),
                ) { Text("Export PNG") }
                OutlinedButton(
                    onClick = { viewModel.exportTexturePng(displayBmp, "${preset}_${displayBmp.width}.webp", "WEBP") },
                    modifier = Modifier.weight(1f),
                ) { Text("Export WEBP", color = LimeBright) }
            }
        }
    }
}

@Composable
private fun AdvancedToolsPanel(viewModel: MainViewModel, busy: Boolean) {
    var topic by remember { mutableStateOf("Emerald Guardian Boss") }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ForestBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Layers, null, tint = LimeBright)
                Text("3D Model Preview, Shaders, Modpack & Security", style = MaterialTheme.typography.titleMedium)
            }

            // Live isometric voxel preview on Canvas
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianBlack,
                border = BorderStroke(1.dp, ForestBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val cube = minOf(size.width, size.height) * 0.38f
                    drawRect(
                        color = Color(0xFF10B981).copy(alpha = 0.2f),
                        topLeft = Offset(cx - cube / 2f, cy - cube / 2f),
                        size = Size(cube, cube),
                    )
                    drawRect(
                        color = Color(0xFF4ADE80),
                        topLeft = Offset(cx - cube / 2f, cy - cube / 2f),
                        size = Size(cube, cube),
                        style = Stroke(width = 3f),
                    )
                    drawRect(
                        color = Color(0xFF84CC16).copy(alpha = 0.25f),
                        topLeft = Offset(cx - cube * 0.28f, cy - cube * 0.78f),
                        size = Size(cube * 0.56f, cube * 0.42f),
                    )
                    drawRect(
                        color = Color(0xFFA3E635),
                        topLeft = Offset(cx - cube * 0.28f, cy - cube * 0.78f),
                        size = Size(cube * 0.56f, cube * 0.42f),
                        style = Stroke(width = 2.5f),
                    )
                }
            }

            OutlinedTextField(topic, { topic = it }, label = { Text("Subjek Model / Shader / Modpack / Audit") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            val actions = listOf(
                Triple("Generate Blockbench Model & Animation JSON", "model", Icons.Default.Layers),
                Triple("Generate & Optimize GLSL/Bedrock Shader", "shader", Icons.Default.AutoFixHigh),
                Triple("Build Modpack Dependency Matrix", "modpack", Icons.Default.Build),
                Triple("Run Security & Performance Audit Plan", "security", Icons.Default.Security),
            )
            actions.forEach { (label, key, icon) ->
                OutlinedButton(
                    onClick = {
                        viewModel.runAiStudioTask(
                            taskTitle = label,
                            prompt = "Perform [$label] for: $topic. Produce exact copy-ready JSON/GLSL/configs and honest performance/security observations without fabricating fake benchmarks.",
                            systemRole = "You are a senior Minecraft technical artist, shader engineer, and security auditor.",
                        )
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(icon, null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
