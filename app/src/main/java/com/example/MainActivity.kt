package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.model.AccentPalette
import com.example.core.model.BackgroundPreset
import com.example.core.model.FontChoice
import com.example.core.model.ThemeMode
import com.example.ui.MainViewModel
import com.example.ui.screens.AccountManagerSheet
import com.example.ui.screens.ControlsEditorScreen
import com.example.ui.screens.GamePlayOverlay
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InstancesScreen
import com.example.ui.screens.LogConsoleDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MonolithTheme

private data class NavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navTabs = listOf(
    NavTab("Главная", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_home"),
    NavTab("Сборки", Icons.Rounded.Extension, Icons.Outlined.Extension, "nav_instances"),
    NavTab("HUD", Icons.Rounded.Gamepad, Icons.Outlined.Gamepad, "nav_controls"),
    NavTab("Движок", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_settings")
)

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MonolithApp(viewModel = viewModel)
        }
    }
}

@Composable
private fun MonolithApp(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val instances by viewModel.instances.collectAsStateWithLifecycle()
    val selectedInstance by viewModel.selectedInstance.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val allContent by viewModel.allContent.collectAsStateWithLifecycle()
    val controlLayouts by viewModel.controlLayouts.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val themeMode = runCatching { ThemeMode.valueOf(settings.themeMode) }.getOrDefault(ThemeMode.DARK)
    val accentPalette = runCatching { AccentPalette.valueOf(settings.accentPalette) }.getOrDefault(AccentPalette.JADE)
    val fontChoice = runCatching { FontChoice.valueOf(settings.fontChoice) }.getOrDefault(FontChoice.SPACE_GROTESK)
    val bgPreset = runCatching { BackgroundPreset.valueOf(settings.backgroundPreset) }.getOrDefault(BackgroundPreset.MONOLITH_NIGHT)

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAccountSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    MonolithTheme(
        themeMode = themeMode,
        accentPalette = accentPalette,
        fontChoice = fontChoice,
        dynamicColor = settings.dynamicColorEnabled
    ) {
        val activeInstance = selectedInstance ?: instances.firstOrNull()
        val activeAccount = accounts.firstOrNull { it.isActive } ?: accounts.firstOrNull()
        val installedModsCount = remember(allContent, activeInstance?.id) {
            allContent.count { it.instanceId == activeInstance?.id && it.isEnabled }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // Кастомизируемый фоновый слой (пресеты / фото из галереи + blur + dim)
            LauncherBackgroundLayer(
                preset = bgPreset,
                customUri = settings.customBackgroundUri,
                blurDp = settings.backgroundBlurDp,
                dimAlpha = settings.backgroundDimAlpha,
                isLight = themeMode == ThemeMode.LIGHT
            )

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                        tonalElevation = 0.dp
                    ) {
                        navTabs.forEachIndexed { index, tab ->
                            val isSelected = selectedTab == index
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { selectedTab = index },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Crossfade(
                    targetState = selectedTab,
                    label = "screen_crossfade",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) { tab ->
                    when (tab) {
                        0 -> HomeScreen(
                            instances = instances,
                            selectedInstance = activeInstance,
                            activeAccount = activeAccount,
                            uiState = uiState,
                            installedModsCount = installedModsCount,
                            onLaunchClick = { viewModel.launchActiveInstance() },
                            onSelectInstance = { viewModel.selectInstance(it) },
                            onOpenAccounts = { showAccountSheet = true },
                            onOpenLogs = { viewModel.setLogConsoleVisible(true) },
                            onNavigateToInstances = { selectedTab = 1 },
                            onNavigateToControls = { selectedTab = 2 },
                            onNavigateToSettings = { selectedTab = 3 }
                        )
                        1 -> InstancesScreen(
                            instances = instances,
                            selectedInstance = activeInstance,
                            allContent = allContent,
                            uiState = uiState,
                            onSelectInstance = { viewModel.selectInstance(it) },
                            onCreateInstance = viewModel::createInstance,
                            onDeleteInstance = viewModel::deleteInstance,
                            onToggleContent = viewModel::toggleInstalledContent,
                            onDeleteContent = viewModel::deleteInstalledContent,
                            onRefreshManifest = viewModel::refreshMojangManifest,
                            onChangeVersionFilter = viewModel::setVersionFilter,
                            onInstallMojangVersion = viewModel::installMojangVersionAsNewInstance,
                            onChangeModrinthType = viewModel::setModrinthContentType,
                            onSearchModrinth = viewModel::searchModrinth,
                            onInstallModrinth = viewModel::installModrinthProject
                        )
                        2 -> ControlsEditorScreen(
                            buttons = uiState.activeControlButtons,
                            presets = controlLayouts,
                            onUpdateButtons = viewModel::updateActiveControlButtons,
                            onSaveLayout = viewModel::saveControlLayout,
                            onApplyPreset = viewModel::applyLayoutPreset,
                            onExportJson = viewModel::exportActiveControlsJson,
                            onImportJson = viewModel::importControlsJson,
                            onTestOverlay = { viewModel.setPlayOverlayVisible(true) }
                        )
                        3 -> SettingsScreen(
                            settings = settings,
                            selectedInstance = activeInstance,
                            onUpdateSettings = viewModel::updateSettings,
                            onUpdateInstanceRuntime = viewModel::updateInstanceRuntime,
                            onImportJreArchive = viewModel::importJreArchiveNotice
                        )
                    }
                }
            }

            if (showAccountSheet) {
                AccountManagerSheet(
                    accounts = accounts,
                    msDeviceCode = uiState.msDeviceCode,
                    authBusy = uiState.authBusy,
                    authError = uiState.authError,
                    onAddOffline = { name, variant -> viewModel.addOfflineAccount(name, variant) },
                    onStartMicrosoft = viewModel::startMicrosoftDeviceCodeFlow,
                    onDismissDeviceCode = viewModel::dismissDeviceCode,
                    onSignInElyBy = viewModel::signInElyBy,
                    onSelectAccount = viewModel::setActiveAccount,
                    onDeleteAccount = viewModel::deleteAccount,
                    onDismiss = { showAccountSheet = false }
                )
            }

            if (uiState.showLogConsole) {
                LogConsoleDialog(
                    logLines = uiState.logLines,
                    onClear = viewModel::clearLogs,
                    onDismiss = { viewModel.setLogConsoleVisible(false) }
                )
            }

            if (uiState.showPlayOverlay) {
                GamePlayOverlay(
                    instance = activeInstance,
                    buttons = uiState.activeControlButtons,
                    touchSensitivity = settings.touchSensitivity,
                    onLogEvent = viewModel::appendLog,
                    onOpenLogs = { viewModel.setLogConsoleVisible(true) },
                    onClose = { viewModel.setPlayOverlayVisible(false) }
                )
            }
        }
    }
}

@Composable
private fun LauncherBackgroundLayer(
    preset: BackgroundPreset,
    customUri: String,
    blurDp: Float,
    dimAlpha: Float,
    isLight: Boolean
) {
    val bgBase = MaterialTheme.colorScheme.background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBase)
    ) {
        val blurModifier = if (blurDp > 0f) Modifier.blur(blurDp.dp) else Modifier
        when (preset) {
            BackgroundPreset.MONOLITH_NIGHT -> Image(
                painter = painterResource(id = R.drawable.img_bg_monolith_night),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().then(blurModifier),
                contentScale = ContentScale.Crop
            )
            BackgroundPreset.HERO_CANYON -> Image(
                painter = painterResource(id = R.drawable.img_hero_monolith),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().then(blurModifier),
                contentScale = ContentScale.Crop
            )
            BackgroundPreset.NETHER_AMBER -> Image(
                painter = painterResource(id = R.drawable.img_bg_nether_amber),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().then(blurModifier),
                contentScale = ContentScale.Crop
            )
            BackgroundPreset.CUSTOM -> if (customUri.isNotBlank()) {
                AsyncImage(
                    model = Uri.parse(customUri),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().then(blurModifier),
                    contentScale = ContentScale.Crop
                )
            }
            BackgroundPreset.NONE -> Unit
        }
        if (preset != BackgroundPreset.NONE) {
            val scrimColor = if (isLight) Color.White else bgBase
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor.copy(alpha = dimAlpha.coerceIn(0.25f, 0.96f)))
            )
        }
    }
}
