package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppConfig
import com.example.ui.MainViewModel
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DarkForestElevated
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.ForestBorder
import com.example.ui.theme.LimeBright
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.WarningAmber

private enum class FileTab(val label: String) {
    CREATOR("File Creator"),
    EXTRACTOR("Extractor & Inspector"),
    CONVERTER("Format Converter"),
    WORKSPACE("Saved Files"),
}

@Composable
fun FilesScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableStateOf(FileTab.CREATOR) }
    val localFiles by viewModel.localFiles.collectAsStateWithLifecycle()
    val workspaceBytes by viewModel.workspaceBytes.collectAsStateWithLifecycle()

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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Universal File Engine", style = MaterialTheme.typography.headlineSmall, color = LimeBright)
                    Text(
                        "Limit ketat 500 MB / file • Signature + ZIP Bomb Guard • ${localFiles.size} file lokal (${AppConfig.formatBytes(workspaceBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusBadge("MAX 500 MB", EmeraldBright)
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FileTab.entries.forEach { t ->
                FilterChip(
                    selected = tab == t,
                    onClick = { tab = t },
                    label = { Text(t.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary.copy(alpha = 0.22f),
                        selectedLabelColor = EmeraldBright,
                    ),
                    modifier = Modifier.testTag("files_tab_${t.name.lowercase()}"),
                )
            }
        }

        when (tab) {
            FileTab.CREATOR -> FileCreatorPanel(viewModel)
            FileTab.EXTRACTOR -> FileExtractorPanel(viewModel)
            FileTab.CONVERTER -> FileConverterPanel(viewModel)
            FileTab.WORKSPACE -> SavedFilesPanel(viewModel)
        }
    }
}

@Composable
private fun FileCreatorPanel(viewModel: MainViewModel) {
    var format by remember { mutableStateOf("PDF") }
    var fileName by remember { mutableStateOf("minecraft_guide.pdf") }
    var content by remember {
        mutableStateOf(
            "MINECRAFT AI ULTIMATE — Universal File Report\n" +
                "Supported: PDF, TXT, RTF, HTML, CSS, JS, PY, JAVA, C, CPP, PHP, JSON, XML, YAML, CSV, ZIP, SVG, WAV, MCADDON.\n" +
                "Edit teks ini lalu tekan Buat & Simpan File!"
        )
    }

    val formats = listOf(
        "PDF" to "pdf", "TXT" to "txt", "JSON" to "json", "YAML" to "yaml", "XML" to "xml",
        "CSV" to "csv", "HTML" to "html", "PY" to "py", "JAVA" to "java", "JS" to "js",
        "CPP" to "cpp", "SVG" to "svg", "WAV" to "wav", "ZIP" to "zip",
    )

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, ForestBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Description, null, tint = LimeBright)
                        Text("Buat File Nyata Multi-Format", style = MaterialTheme.typography.titleMedium)
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        formats.forEach { (fmt, ext) ->
                            FilterChip(
                                selected = format == fmt,
                                onClick = {
                                    format = fmt
                                    val base = fileName.substringBeforeLast('.').ifBlank { "mcai_file" }
                                    fileName = "$base.$ext"
                                },
                                label = { Text(fmt) },
                            )
                        }
                    }

                    OutlinedTextField(fileName, { fileName = it }, label = { Text("Nama File") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(content, { content = it }, label = { Text("Isi File / Kode / Label SVG") }, minLines = 6, maxLines = 12, modifier = Modifier.fillMaxWidth())

                    Button(
                        onClick = { viewModel.createUniversalFile(fileName, content, format) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("create_universal_file_button"),
                    ) {
                        Text("Buat, Validasi SHA-256 & Simpan $format")
                    }
                }
            }
        }
    }
}

@Composable
private fun FileExtractorPanel(viewModel: MainViewModel) {
    val inspection by viewModel.lastInspection.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    var extractDisk by remember { mutableStateOf(true) }

    val archivePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.inspectArchiveUri(uri, extractToDisk = extractDisk)
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, ForestBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Archive, null, tint = LimeBright)
                        Text("Extractor & Bytecode Inspector", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Mendukung ZIP, JAR, MCPACK, MCADDON, MCWORLD, APK, DOCX, XLSX, PPTX, ODT. Memindai magic byte Java .class (0xCAFEBABE), manifest.json, dan risiko path traversal / ZIP bomb.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = extractDisk, onClick = { extractDisk = true }, label = { Text("Extract All") })
                        FilterChip(selected = !extractDisk, onClick = { extractDisk = false }, label = { Text("Inspect Only") })
                    }
                    Button(
                        onClick = { archivePicker.launch(arrayOf("*/*")) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pick_archive_button"),
                    ) {
                        Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pilih Arsip (Maks. 500 MB)")
                    }
                }
            }
        }

        inspection?.let { res ->
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DarkForestElevated,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(res.archiveName, style = MaterialTheme.typography.titleSmall, color = LimeBright)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge("${res.totalEntries} entries", EmeraldBright)
                            StatusBadge(AppConfig.formatBytes(res.totalUncompressedBytes), LimeBright)
                        }
                        res.suspiciousWarnings.forEach { Text("⚠ $it", color = WarningAmber, style = MaterialTheme.typography.bodySmall) }
                        res.manifestSummary?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedTextField(search, { search = it }, label = { Text("Cari file dalam arsip…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            val filtered = res.entries.filter { search.isBlank() || it.path.contains(search, ignoreCase = true) }
            items(filtered.take(150), key = { it.path }) { entry ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, ForestBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(entry.path, style = MaterialTheme.typography.labelMedium, color = EmeraldBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${if (entry.isDirectory) "DIR" else AppConfig.formatBytes(entry.sizeBytes)}" +
                                (entry.javaClassVersion?.let { " • $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileConverterPanel(viewModel: MainViewModel) {
    var mode by remember { mutableStateOf("JSON_TO_YAML") }
    var fileName by remember { mutableStateOf("data.json") }
    var textInput by remember { mutableStateOf("""{"pack":"emerald","version":2,"author":"mcai"}""") }

    val imgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val target = if (mode == "IMG_TO_WEBP") "WEBP" else if (mode == "IMG_TO_JPG") "JPG" else "PNG"
            viewModel.convertImageUri(uri, target)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, ForestBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.SwapHoriz, null, tint = LimeBright)
                        Text("Konversi Format Nyata", style = MaterialTheme.typography.titleMedium)
                    }

                    Text("Konversi Data Terstruktur", style = MaterialTheme.typography.labelMedium, color = EmeraldBright)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "JSON_TO_YAML" to "JSON → YAML",
                            "YAML_TO_JSON" to "YAML → JSON",
                            "JSON_TO_CSV" to "JSON[] → CSV",
                            "CSV_TO_JSON" to "CSV → JSON",
                            "JSON_TO_XML" to "JSON → XML",
                        ).forEach { (k, label) ->
                            FilterChip(selected = mode == k, onClick = { mode = k }, label = { Text(label) })
                        }
                    }

                    OutlinedTextField(fileName, { fileName = it }, label = { Text("Nama Output") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(textInput, { textInput = it }, label = { Text("Data Input") }, minLines = 5, maxLines = 10, modifier = Modifier.fillMaxWidth())

                    Button(
                        onClick = { viewModel.convertStructuredText(fileName, textInput, mode) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Text("Konversi & Simpan")
                    }

                    Text("Konversi Gambar (PNG / JPG / WEBP)", style = MaterialTheme.typography.labelMedium, color = EmeraldBright, modifier = Modifier.padding(top = 6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { mode = "IMG_TO_WEBP"; imgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) { Text("→ WEBP", color = LimeBright) }
                        OutlinedButton(onClick = { mode = "IMG_TO_PNG"; imgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) { Text("→ PNG", color = LimeBright) }
                        OutlinedButton(onClick = { mode = "IMG_TO_JPG"; imgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) { Text("→ JPG", color = LimeBright) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedFilesPanel(viewModel: MainViewModel) {
    val files by viewModel.localFiles.collectAsStateWithLifecycle()

    if (files.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, ForestBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.FolderOpen, null, tint = EmeraldBright, modifier = Modifier.size(36.dp))
                Text("Belum ada file tersimpan", style = MaterialTheme.typography.titleMedium)
                Text("Buat mod, addon, PDF, tekstur, atau hasil konversi untuk mengekspornya di sini.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(files, key = { it.absolutePath }) { file ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, ForestBorder),
                    modifier = Modifier.fillMaxWidth().clickable { viewModel.shareLocalFile(file) },
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Description, null, tint = LimeBright, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(AppConfig.formatBytes(file.length()), style = MaterialTheme.typography.labelSmall, color = EmeraldBright)
                        }
                        IconButton(onClick = { viewModel.shareLocalFile(file) }) {
                            Icon(Icons.Default.Share, "Export file", tint = EmeraldBright)
                        }
                        IconButton(onClick = { viewModel.deleteLocalFile(file) }) {
                            Icon(Icons.Default.Delete, "Delete file", tint = ErrorCoral)
                        }
                    }
                }
            }
        }
    }
}
