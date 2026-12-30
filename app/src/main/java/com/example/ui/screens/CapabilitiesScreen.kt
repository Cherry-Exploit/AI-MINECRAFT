package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.data.model.AiCapability
import com.example.data.model.CapabilityCatalog
import com.example.data.model.CapabilityCategory
import com.example.ui.MainViewModel
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DarkForestElevated
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ForestBorder
import com.example.ui.theme.LimeBright
import com.example.ui.theme.ObsidianBlack

@Composable
fun CapabilitiesScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<CapabilityCategory?>(null) }
    var editionFilter by remember { mutableStateOf("ALL") }

    val results = remember(query, selectedCategory, editionFilter) {
        CapabilityCatalog.search(query, selectedCategory, editionFilter)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header summary card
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
                    Text(
                        text = "${CapabilityCatalog.totalCount} Kemampuan AI Nyata",
                        style = MaterialTheme.typography.headlineSmall,
                        color = LimeBright,
                    )
                    Text(
                        text = "13 kategori Minecraft — setiap item mengarahkan instruksi spesialis langsung ke AI Chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusBadge("${results.size} match", EmeraldBright)
            }
        }

        // Search input
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = EmeraldBright) },
            placeholder = { Text("Cari 1.000+ kemampuan (redstone, fabric, biome, bos…)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = EmeraldPrimary,
                unfocusedBorderColor = ForestBorder,
                focusedContainerColor = ObsidianBlack,
                unfocusedContainerColor = ObsidianBlack,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("capability_search_input"),
        )

        // Category chips
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                label = { Text("Semua (${CapabilityCatalog.totalCount})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldPrimary.copy(alpha = 0.22f),
                    selectedLabelColor = EmeraldBright,
                ),
            )
            CapabilityCategory.entries.forEach { cat ->
                val active = selectedCategory == cat
                FilterChip(
                    selected = active,
                    onClick = { selectedCategory = if (active) null else cat },
                    label = { Text("${cat.displayName} (${cat.targetCount})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary.copy(alpha = 0.22f),
                        selectedLabelColor = EmeraldBright,
                    ),
                )
            }
        }

        // Edition filter
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL", "Java", "Bedrock").forEach { ed ->
                FilterChip(
                    selected = editionFilter == ed,
                    onClick = { editionFilter = ed },
                    label = { Text(ed) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LimeBright.copy(alpha = 0.18f),
                        selectedLabelColor = LimeBright,
                    ),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(results, key = { it.id }) { cap ->
                CapabilityCard(
                    cap = cap,
                    onLaunch = { viewModel.launchCapabilityInChat(cap) },
                )
            }
        }
    }
}

@Composable
private fun CapabilityCard(
    cap: AiCapability,
    onLaunch: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ForestBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onLaunch)
            .testTag("cap_card_${cap.id}"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = EmeraldPrimary.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = EmeraldBright,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = cap.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = cap.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusBadge(cap.edition, EmeraldBright)
                    StatusBadge(cap.targetOutput, LimeBright)
                }
            }
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Launch in chat",
                tint = LimeBright,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
