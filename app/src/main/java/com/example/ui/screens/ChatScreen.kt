package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.AppConfig
import com.example.data.model.CapabilityCatalog
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.PendingAttachment
import com.example.ui.StreamUiState
import com.example.ui.components.BrandHeader
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.MessageSegment
import com.example.ui.components.StatusBadge
import com.example.ui.components.copyToClipboard
import com.example.ui.components.parseMessageSegments
import com.example.ui.theme.DarkForestElevated
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.ForestBorder
import com.example.ui.theme.LimeBright
import com.example.ui.theme.NeonGreenGlow
import com.example.ui.theme.ObsidianBlack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: MainViewModel,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamState by viewModel.streamState.collectAsStateWithLifecycle()
    val selectedEdition by viewModel.selectedEdition.collectAsStateWithLifecycle()
    val activeCapability by viewModel.activeCapability.collectAsStateWithLifecycle()
    val draftPrompt by viewModel.draftPrompt.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val activeConvId by viewModel.activeConversationId.collectAsStateWithLifecycle()

    var showHistorySheet by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editedText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.attachUris(uris)
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.attachUris(uris)
    }

    LaunchedEffect(messages.size, streamState) {
        val total = messages.size + if (streamState is StreamUiState.Streaming || streamState is StreamUiState.Thinking) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // Top Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BrandHeader(
                        subtitle = "${CapabilityCatalog.totalCount} capabilities • Single AI Hub",
                        modifier = Modifier.weight(1f),
                    )
                    Row {
                        IconButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier.testTag("chat_history_button"),
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = "Chat history",
                                tint = EmeraldBright,
                            )
                        }
                        IconButton(
                            onClick = { viewModel.startNewChat() },
                            modifier = Modifier.testTag("new_chat_button"),
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "New chat",
                                tint = LimeBright,
                            )
                        }
                    }
                }

                // Edition Switcher Chips
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("UNIVERSAL" to "Auto / All", "JAVA" to "Java Ed.", "BEDROCK" to "Bedrock Ed.").forEach { (key, label) ->
                        val active = selectedEdition == key
                        FilterChip(
                            selected = active,
                            onClick = { viewModel.selectEdition(key) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = EmeraldBright,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = ForestBorder,
                                selectedBorderColor = EmeraldPrimary,
                            ),
                            modifier = Modifier.testTag("edition_chip_${key.lowercase()}"),
                        )
                    }
                }
            }
        }

        // Main Messages Feed / Hero Empty State
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (messages.isEmpty() && streamState is StreamUiState.Idle) {
                ChatEmptyHeroState(
                    onPromptClick = { prompt -> viewModel.updateDraftPrompt(prompt) },
                    onOpenCapabilities = { viewModel.selectTab(AppTab.CAPABILITIES) },
                    onOpenStudio = { viewModel.selectTab(AppTab.STUDIO) },
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(messages, key = { it.id }) { message ->
                        ChatMessageBubble(
                            message = message,
                            onCopy = {
                                copyToClipboard(context, "AI Response", message.content)
                                onShowToast("Teks disalin.")
                            },
                            onEdit = {
                                editingMessage = message
                                editedText = message.content
                            },
                            onRegenerate = { viewModel.regenerateLastResponse() },
                            onSaveCode = { name, code -> viewModel.saveCodeAsFile(name, code) },
                            onCodeCopied = { onShowToast("Kode disalin!") },
                            isLastModel = message == messages.lastOrNull { it.role == "model" },
                        )
                    }

                    when (val st = streamState) {
                        is StreamUiState.Thinking -> {
                            item(key = "thinking_row") {
                                StreamingIndicatorCard(routeLabel = "Routing AI Core Engine…", partial = "")
                            }
                        }
                        is StreamUiState.Streaming -> {
                            item(key = "streaming_row") {
                                StreamingIndicatorCard(routeLabel = st.routeLabel, partial = st.partialText)
                            }
                        }
                        is StreamUiState.Error -> {
                            item(key = "error_row") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = st.message,
                                            color = ErrorCoral,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = { viewModel.regenerateLastResponse() }) {
                                            Text("Retry", color = LimeBright)
                                        }
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Composer Section
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, ForestBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Active capability pill
                AnimatedVisibility(visible = activeCapability != null) {
                    activeCapability?.let { cap ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldPrimary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.AutoAwesome, null, tint = LimeBright, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${cap.category.displayName} • ${cap.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { viewModel.clearActiveCapability() }) {
                                    Icon(Icons.Default.Close, "Clear capability", tint = EmeraldBright, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Pending Attachments strip
                if (pendingAttachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pendingAttachments.forEach { att ->
                            PendingAttachmentChip(
                                attachment = att,
                                onRemove = { viewModel.removePendingAttachment(att.id) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("attach_image_button"),
                    ) {
                        Icon(Icons.Default.Image, contentDescription = "Upload image", tint = EmeraldBright)
                    }
                    IconButton(
                        onClick = { filePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("attach_file_button"),
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = "Upload file (max 500 MB)", tint = LimeBright)
                    }

                    OutlinedTextField(
                        value = draftPrompt,
                        onValueChange = { viewModel.updateDraftPrompt(it) },
                        placeholder = {
                            Text(
                                "Tanya apa saja, buat mod, konversi, analisis file…",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = ForestBorder,
                            focusedContainerColor = ObsidianBlack,
                            unfocusedContainerColor = ObsidianBlack,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("chat_input_field"),
                    )

                    val isBusy = streamState is StreamUiState.Thinking || streamState is StreamUiState.Streaming
                    Surface(
                        shape = CircleShape,
                        color = if (isBusy) ErrorCoral else EmeraldPrimary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(if (isBusy) "stop_stream_button" else "send_chat_button")
                            .clickable {
                                if (isBusy) viewModel.stopStreaming()
                                else viewModel.sendChatMessage()
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isBusy) Icons.Default.Stop else Icons.AutoMirrored.Filled.Send,
                                contentDescription = if (isBusy) "Stop streaming" else "Send message",
                                tint = ObsidianBlack,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Chat History Sheet
    if (showHistorySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var searchQuery by remember { mutableStateOf("") }
        val filtered = remember(conversations, searchQuery) {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) conversations
            else conversations.filter {
                it.title.lowercase().contains(q) || it.lastMessagePreview.lowercase().contains(q)
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Riwayat Chat (${conversations.size})", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        viewModel.startNewChat()
                        showHistorySheet = false
                    }) {
                        Icon(Icons.Default.Add, null, tint = LimeBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Chat", color = LimeBright)
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = EmeraldBright) },
                    placeholder = { Text("Cari percakapan…") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_chat_input"),
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = "Belum ada percakapan tersimpan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(filtered, key = { it.id }) { conv ->
                            HistoryRow(
                                conv = conv,
                                isActive = conv.id == activeConvId,
                                onOpen = {
                                    viewModel.openConversation(conv)
                                    showHistorySheet = false
                                },
                                onDelete = { viewModel.deleteConversation(conv.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Edit Message Dialog
    editingMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Edit Pesan & Kirim Ulang") },
            text = {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (editedText.isNotBlank()) viewModel.editUserMessage(msg, editedText)
                    editingMessage = null
                }) {
                    Text("Simpan & Kirim", color = EmeraldBright)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
private fun ChatEmptyHeroState(
    onPromptClick: (String) -> Unit,
    onOpenCapabilities: () -> Unit,
    onOpenStudio: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_mcai_hero) else null
    val starterPrompts = listOf(
        "Buatkan custom sword Emerald Katana untuk Fabric 1.21.4 lengkap dengan JSON & Java class",
        "Buat addon Bedrock 1.26.71 berisi manifest.json v2, item custom, dan resep shaped",
        "Konversi konsep Java mod blok bercahaya menjadi alternatif Bedrock Resource & Behavior Pack",
        "Rancang farm Iron Golem otomatis + timing redstone tick dan daftar blok",
        "Migrasi pack.mcmeta & datapack dari Java 1.20.1 ke 1.21 dan jelaskan perubahan Data Components",
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 8.5f),
                ) {
                    AsyncImage(
                        model = R.drawable.img_mcai_hero,
                        contentDescription = "Minecraft AI Ultimate emerald voxel world banner",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        ObsidianBlack.copy(alpha = 0.15f),
                                        ObsidianBlack.copy(alpha = 0.85f),
                                    )
                                )
                            )
                            .padding(16.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusBadge("${CapabilityCatalog.totalCount}+ REAL AI CAPABILITIES", LimeBright)
                            Text(
                                text = "Pusat AI Minecraft Java, Bedrock & Universal Files",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickNavCard(
                    title = "1.000+ Tools",
                    subtitle = "13 kategori lengkap",
                    onClick = onOpenCapabilities,
                    modifier = Modifier.weight(1f),
                )
                QuickNavCard(
                    title = "MC Studio",
                    subtitle = "Build, Convert, Repair",
                    onClick = onOpenStudio,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Text(
                text = "Coba Prompt Cepat",
                style = MaterialTheme.typography.titleMedium,
                color = EmeraldBright,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        items(starterPrompts) { prompt ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, ForestBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPromptClick(prompt) },
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.AutoAwesome, null, tint = LimeBright, modifier = Modifier.size(18.dp))
                    Text(prompt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun QuickNavCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DarkForestElevated,
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = LimeBright)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PendingAttachmentChip(
    attachment: PendingAttachment,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = DarkForestElevated,
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val bmp: Bitmap? = attachment.previewBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = attachment.validation.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            } else {
                Icon(Icons.Outlined.Description, null, tint = LimeBright, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(
                    attachment.validation.fileName,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
                Text(
                    AppConfig.formatBytes(attachment.validation.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldBright,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, "Remove attachment", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onSaveCode: (String, String) -> Unit,
    onCodeCopied: () -> Unit,
    isLastModel: Boolean,
) {
    val isUser = message.role == "user"
    val segments = remember(message.content) {
        if (isUser) listOf(MessageSegment.TextSegment(message.content))
        else parseMessageSegments(message.content)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
            color = if (isUser) EmeraldPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                1.dp,
                if (isUser) EmeraldPrimary.copy(alpha = 0.55f) else ForestBorder,
            ),
            modifier = Modifier.widthIn(max = 620.dp),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (message.capabilityUsed.isNotBlank() && !isUser) {
                    StatusBadge(message.capabilityUsed, NeonGreenGlow)
                }

                if (message.attachmentNames.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        message.attachmentNames.forEach { fileName ->
                            StatusBadge(fileName, LimeBright)
                        }
                    }
                }

                segments.forEach { seg ->
                    when (seg) {
                        is MessageSegment.TextSegment -> Text(
                            text = seg.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        is MessageSegment.CodeSegment -> CodeBlockCard(
                            language = seg.language,
                            code = seg.code,
                            fileName = seg.suggestedFileName,
                            onSaveFile = onSaveCode,
                            onCopied = onCodeCopied,
                        )
                    }
                }

                // Action Row (48.dp touch targets preserved on IconButtons)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Outlined.ContentCopy, "Copy message", tint = EmeraldBright, modifier = Modifier.size(18.dp))
                    }
                    if (isUser) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Default.Edit, "Edit message", tint = LimeBright, modifier = Modifier.size(18.dp))
                        }
                    } else if (isLastModel) {
                        IconButton(onClick = onRegenerate) {
                            Icon(Icons.Default.Refresh, "Regenerate response", tint = LimeBright, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingIndicatorCard(
    routeLabel: String,
    partial: String,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = LimeBright,
                    strokeWidth = 2.dp,
                )
                Text(routeLabel, style = MaterialTheme.typography.labelMedium, color = LimeBright)
            }
            if (partial.isNotBlank()) {
                Text(
                    text = partial,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(
    conv: ChatConversation,
    isActive: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) EmeraldPrimary.copy(alpha = 0.14f) else DarkForestElevated,
        border = BorderStroke(1.dp, if (isActive) EmeraldPrimary else ForestBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = conv.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${conv.edition} • ${conv.messageCount} msgs • ${conv.lastMessagePreview}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, "Delete conversation", tint = ErrorCoral, modifier = Modifier.size(20.dp))
            }
        }
    }
}
