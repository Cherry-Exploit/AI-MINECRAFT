package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.local.McAiLocalDatabase
import com.example.data.repository.AiCoreEngine
import com.example.data.repository.LocalDataRepository
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.screens.CapabilitiesScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LimeBright
import com.example.ui.theme.MinecraftAiTheme
import com.example.ui.theme.ObsidianBlack
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // CRITICAL: Configure App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase AI calls.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            MinecraftAiTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    // Direct entry with ZERO Gmail/Google login gate — local Room DB + live Firebase AI Logic!
    val mainViewModel: MainViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val localDb = McAiLocalDatabase.getInstance(app)
                MainViewModel(
                    app = app,
                    localRepo = LocalDataRepository(localDb.workspaceDao()),
                    localDb = localDb,
                    aiEngine = AiCoreEngine(),
                    currentUserId = "local",
                )
            }
        },
    )
    MainAppShell(mainViewModel)
}

private data class NavEntry(
    val tab: AppTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

private val navEntries = listOf(
    NavEntry(AppTab.CHAT, Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_chat"),
    NavEntry(AppTab.CAPABILITIES, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_capabilities"),
    NavEntry(AppTab.STUDIO, Icons.Filled.Build, Icons.Outlined.Build, "nav_studio"),
    NavEntry(AppTab.FILES, Icons.Filled.FolderOpen, Icons.Outlined.FolderOpen, "nav_files"),
    NavEntry(AppTab.SETTINGS, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
)

@Composable
private fun MainAppShell(viewModel: MainViewModel) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val rejectedAlert by viewModel.rejectedFileAlert.collectAsStateWithLifecycle()
    val firestoreError by viewModel.firestoreError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(firestoreError) {
        firestoreError?.let { msg ->
            snackbarHostState.showSnackbar("Sync warning: $msg")
            viewModel.clearFirestoreError()
        }
    }

    if (activeTab != AppTab.CHAT) {
        BackHandler { viewModel.selectTab(AppTab.CHAT) }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        navEntries.forEach { entry ->
                            val selected = activeTab == entry.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(entry.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) entry.selectedIcon else entry.unselectedIcon,
                                        contentDescription = entry.tab.label,
                                    )
                                },
                                label = { Text(entry.tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ObsidianBlack,
                                    selectedTextColor = EmeraldBright,
                                    indicatorColor = EmeraldPrimary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(entry.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        navEntries.forEach { entry ->
                            val selected = activeTab == entry.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(entry.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) entry.selectedIcon else entry.unselectedIcon,
                                        contentDescription = entry.tab.label,
                                    )
                                },
                                label = { Text(entry.tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ObsidianBlack,
                                    selectedTextColor = EmeraldBright,
                                    indicatorColor = EmeraldPrimary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(entry.tag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeTab) {
                        AppTab.CHAT -> ChatScreen(
                            viewModel = viewModel,
                            onShowToast = { msg ->
                                uiScope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                        )
                        AppTab.CAPABILITIES -> CapabilitiesScreen(viewModel = viewModel)
                        AppTab.STUDIO -> StudioScreen(
                            viewModel = viewModel,
                            onShowToast = { msg ->
                                uiScope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                        )
                        AppTab.FILES -> FilesScreen(viewModel = viewModel)
                        AppTab.SETTINGS -> SettingsScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }

    // Strict 500 MB Rejection Dialog
    rejectedAlert?.let { alertMsg ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissRejectedFileAlert() },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Upload Ditolak (Batas 500 MB)", color = ErrorCoral) },
            text = { Text(alertMsg, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissRejectedFileAlert() }) {
                    Text("Pilih File Lain", color = LimeBright)
                }
            },
        )
    }
}
