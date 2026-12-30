package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppConfig
import com.example.core.ValidationStatus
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

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val aiStatus by viewModel.aiConnectionStatus.collectAsStateWithLifecycle()
    val validationRuns by viewModel.validationRuns.collectAsStateWithLifecycle()
    val workspaceBytes by viewModel.workspaceBytes.collectAsStateWithLifecycle()

    var selectedModel by remember(prefs.aiModel) { mutableStateOf(prefs.aiModel) }
    var temperature by remember(prefs.temperature) { mutableDoubleStateOf(prefs.temperature) }
    var maxTokens by remember(prefs.maxTokens) { mutableLongStateOf(prefs.maxTokens) }
    var language by remember(prefs.language) { mutableStateOf(prefs.language) }
    var defaultEdition by remember(prefs.defaultEdition) { mutableStateOf(prefs.defaultEdition) }
    var retentionDays by remember(prefs.retentionDays) { mutableLongStateOf(prefs.retentionDays) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Local Mode Status Card (no Gmail login required)
        item {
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
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Mode Lokal Aktif • Tanpa Login", style = MaterialTheme.typography.titleMedium, color = LimeBright)
                        Text(
                            "Riwayat chat, project, file, dan pengaturan tersimpan langsung di perangkat tanpa perlu akun Gmail.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusBadge("OFFLINE DB", EmeraldBright)
                }
            }
        }

        // AI Engine Settings
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, ForestBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Settings, null, tint = LimeBright)
                        Text("AI Engine Configuration", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusBadge("Firebase AI Logic • App Check Verified • No API Key Required", EmeraldBright)

                    Text("Model Gemini", style = MaterialTheme.typography.labelMedium, color = EmeraldBright)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppConfig.SUPPORTED_MODELS.forEach { m ->
                            val chipLabel = if (m == "auto") "Auto (Cepat & Pintar)" else m
                            FilterChip(selected = selectedModel == m, onClick = { selectedModel = m }, label = { Text(chipLabel) })
                        }
                    }

                    Text("Temperature: ${"%.2f".format(temperature)}", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = temperature.toFloat(),
                        onValueChange = { temperature = it.toDouble() },
                        valueRange = 0f..1.5f,
                        colors = SliderDefaults.colors(thumbColor = LimeBright, activeTrackColor = EmeraldPrimary),
                    )

                    Text("Max Output Tokens: $maxTokens", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = maxTokens.toFloat(),
                        onValueChange = { maxTokens = it.toLong() },
                        valueRange = 512f..8192f,
                        colors = SliderDefaults.colors(thumbColor = LimeBright, activeTrackColor = EmeraldPrimary),
                    )

                    Text("Bahasa AI", style = MaterialTheme.typography.labelMedium, color = EmeraldBright)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("auto" to "Auto (ID/EN)", "id" to "Indonesia", "en" to "English").forEach { (k, label) ->
                            FilterChip(selected = language == k, onClick = { language = k }, label = { Text(label) })
                        }
                    }

                    Text("Default Edition", style = MaterialTheme.typography.labelMedium, color = EmeraldBright)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("UNIVERSAL", "JAVA", "BEDROCK").forEach { ed ->
                            FilterChip(selected = defaultEdition == ed, onClick = { defaultEdition = ed }, label = { Text(ed) })
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                viewModel.saveUserPreferences(
                                    prefs.copy(
                                        aiModel = selectedModel,
                                        temperature = temperature,
                                        maxTokens = maxTokens,
                                        language = language,
                                        defaultEdition = defaultEdition,
                                        retentionDays = retentionDays,
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                            modifier = Modifier.weight(1f).testTag("save_settings_button"),
                        ) { Text("Simpan Pengaturan") }
                        OutlinedButton(
                            onClick = { viewModel.testAiConnection() },
                            modifier = Modifier.weight(1f).testTag("test_ai_connection_button"),
                        ) { Text("Test AI Ping", color = LimeBright) }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CloudDone, null, tint = if (aiStatus == "PASSED") EmeraldBright else WarningAmber, modifier = Modifier.size(18.dp))
                        Text("Connection Status: $aiStatus", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Storage & Retention
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, ForestBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Penyimpanan & Kebijakan Retensi", style = MaterialTheme.typography.titleMedium)
                    Text("Ukuran workspace lokal saat ini: ${AppConfig.formatBytes(workspaceBytes)}", style = MaterialTheme.typography.bodySmall, color = EmeraldBright)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7L, 30L, 90L).forEach { days ->
                            FilterChip(selected = retentionDays == days, onClick = { retentionDays = days }, label = { Text("${days} hari") })
                        }
                    }
                    OutlinedButton(onClick = { viewModel.cleanupTempFiles() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.CleaningServices, null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Bersihkan Cache & File Sementara", color = WarningAmber)
                    }
                }
            }
        }

        // Validation & Test Suite
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("System Validation & Tests", style = MaterialTheme.typography.titleMedium, color = LimeBright)
                            Text("Status jujur: PASSED / WARNING / FAILED / NOT TESTED", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = { viewModel.runValidationSuite() },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBlack),
                            modifier = Modifier.testTag("run_validation_suite_button"),
                        ) {
                            Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Run")
                        }
                    }
                }
            }
        }

        items(validationRuns, key = { it.testKey }) { run ->
            val tint = when (ValidationStatus.fromRaw(run.status)) {
                ValidationStatus.PASSED -> EmeraldBright
                ValidationStatus.WARNING -> WarningAmber
                ValidationStatus.FAILED -> ErrorCoral
                ValidationStatus.NOT_TESTED -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.CheckCircle, null, tint = tint, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text(run.title, style = MaterialTheme.typography.titleSmall)
                        Text(run.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusBadge(ValidationStatus.fromRaw(run.status).label, tint)
                }
            }
        }
    }
}
