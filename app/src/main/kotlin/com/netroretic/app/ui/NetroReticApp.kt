package com.netroretic.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netroretic.app.R
import com.netroretic.app.data.model.NetroZone
import com.netroretic.app.data.model.QuickPreset
import com.netroretic.app.notification.WateringNotificationManager
import com.netroretic.app.ui.screens.AdvisorBottomSheet
import com.netroretic.app.ui.screens.AppUpdateDialog
import com.netroretic.app.ui.screens.ConfirmPresetDialog
import com.netroretic.app.ui.screens.ConfirmQuickRunDialog
import com.netroretic.app.ui.screens.CustomizeZoneDialog
import com.netroretic.app.ui.screens.DashboardScreen
import com.netroretic.app.ui.screens.MoistureAdjustDialog
import com.netroretic.app.ui.screens.MoistureScreen
import com.netroretic.app.ui.screens.MultiZonePresetSheet
import com.netroretic.app.ui.screens.RainDelayBottomSheet
import com.netroretic.app.ui.screens.RunZoneBottomSheet
import com.netroretic.app.ui.screens.SchedulesScreen
import com.netroretic.app.ui.screens.SettingsBottomSheet
import com.netroretic.app.ui.screens.WeatherReportDialog
import com.netroretic.app.ui.screens.ZonesScreen

private enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Dashboard),
    ZONES("Zones", Icons.Rounded.WaterDrop),
    SCHEDULE("Schedule", Icons.Rounded.CalendarMonth),
    MOISTURE("Moisture", Icons.Rounded.Opacity)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetroReticApp(viewModel: NetroViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Auto-sync live watering status whenever the app returns to the foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun ensureNotificationPermissionIfNeeded() {
        if (uiState.settings.notificationsEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WateringNotificationManager.hasNotificationPermission(context)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var showControllerMenu by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showAdvisor by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showRainDelay by remember { mutableStateOf(false) }
    var showWeatherReport by remember { mutableStateOf(false) }
    var showMultiZoneSheet by remember { mutableStateOf(false) }
    var activeRunZone by remember { mutableStateOf<NetroZone?>(null) }
    var customizeZoneTarget by remember { mutableStateOf<NetroZone?>(null) }
    var adjustMoistureTarget by remember { mutableStateOf<Pair<NetroZone, Int>?>(null) }
    var confirmPresetTarget by remember { mutableStateOf<QuickPreset?>(null) }
    var confirmQuickRunTarget by remember { mutableStateOf<Pair<NetroZone, Int>?>(null) }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_background),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize()
                            )
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                contentDescription = "Netro Retic logo",
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        if (uiState.settings.controllers.size > 1) {
                            Box {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showControllerMenu = true }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = uiState.settings.activeController.label,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Switch controller")
                                }
                                DropdownMenu(
                                    expanded = showControllerMenu,
                                    onDismissRequest = { showControllerMenu = false }
                                ) {
                                    uiState.settings.controllers.forEach { ctrl ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = ctrl.label,
                                                    fontWeight = if (ctrl.id == uiState.settings.activeControllerId) {
                                                        FontWeight.Bold
                                                    } else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                showControllerMenu = false
                                                viewModel.selectController(ctrl.id)
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Netro Retic",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refresh(isInitial = false) },
                        enabled = !uiState.isRefreshing
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = {
                        viewModel.clearConnectionTest()
                        showSettings = true
                    }) {
                        BadgedBox(
                            badge = {
                                if (uiState.updateState.availableRelease != null) {
                                    Badge()
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                uiState.isInitialLoading && uiState.snapshot == null -> {
                    LoadingPlaceholder()
                }
                uiState.snapshot == null && uiState.errorMessage != null -> {
                    ErrorPlaceholder(
                        message = uiState.errorMessage ?: "Connection failed",
                        onRetry = { viewModel.refresh(isInitial = true) },
                        onOpenSettings = { showSettings = true },
                        onTryDemo = { viewModel.setDemoMode(true) }
                    )
                }
                else -> {
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = { viewModel.refresh(isInitial = false) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        when (currentTab) {
                            AppTab.HOME -> DashboardScreen(
                                uiState = uiState,
                                onStopWatering = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.stopWatering()
                                },
                                onToggleStandby = { enable ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.setControllerEnabled(enable)
                                },
                                onOpenRainDelay = { showRainDelay = true },
                                onOpenWeatherReport = {
                                    viewModel.clearWeatherUiError()
                                    showWeatherReport = true
                                },
                                onSelectPreset = { preset -> confirmPresetTarget = preset },
                                onQuickRunZone = { zone -> activeRunZone = zone },
                                onNavigateToZones = { currentTab = AppTab.ZONES },
                                onNavigateToSchedules = { currentTab = AppTab.SCHEDULE },
                                onExitDemoMode = {
                                    if (uiState.settings.apiKey.isBlank()) {
                                        showSettings = true
                                    } else {
                                        viewModel.setDemoMode(false)
                                    }
                                },
                                onOpenUpdateDialog = { showUpdateDialog = true },
                                onDismissUpdateBanner = { viewModel.dismissUpdateBanner() },
                                onOpenAdvisor = {
                                    viewModel.refreshAdvisor(forceForecast = false)
                                    showAdvisor = true
                                },
                                onSyncTodayRain = { viewModel.syncTodayRainToNetro() },
                                onRefresh = { viewModel.refresh(isInitial = false) }
                            )
                            AppTab.ZONES -> ZonesScreen(
                                uiState = uiState,
                                onQuickRun = { zone, minutes ->
                                    if (uiState.settings.confirmQuickRun) {
                                        confirmQuickRunTarget = zone to minutes
                                    } else {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        ensureNotificationPermissionIfNeeded()
                                        viewModel.startWatering(listOf(zone.ith), minutes)
                                    }
                                },
                                onOpenCustomRun = { zone -> activeRunZone = zone },
                                onOpenMultiZoneSheet = { showMultiZoneSheet = true },
                                onRenameZone = { zone -> customizeZoneTarget = zone },
                                onStopWatering = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.stopWatering()
                                }
                            )
                            AppTab.SCHEDULE -> SchedulesScreen(
                                uiState = uiState,
                                onOpenRainDelay = { showRainDelay = true },
                                onResumeController = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.setControllerEnabled(true)
                                },
                                onRetry = { viewModel.refresh(isInitial = false) }
                            )
                            AppTab.MOISTURE -> MoistureScreen(
                                uiState = uiState,
                                onAdjustMoisture = { zone, curr -> adjustMoistureTarget = zone to curr },
                                onOpenWeatherReport = {
                                    viewModel.clearWeatherUiError()
                                    showWeatherReport = true
                                }
                            )
                        }
                    }
                }
            }

            if (uiState.isActionInProgress) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                )
            }
        }
    }

    activeRunZone?.let { zone ->
        RunZoneBottomSheet(
            zone = zone,
            displayName = uiState.zoneDisplayName(zone.ith),
            onDismiss = { activeRunZone = null },
            onStart = { minutes, delay ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ensureNotificationPermissionIfNeeded()
                viewModel.startWatering(listOf(zone.ith), minutes, delay)
            }
        )
    }

    confirmQuickRunTarget?.let { (zone, minutes) ->
        ConfirmQuickRunDialog(
            zoneName = uiState.zoneDisplayName(zone.ith),
            minutes = minutes,
            onDismiss = { confirmQuickRunTarget = null },
            onConfirm = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ensureNotificationPermissionIfNeeded()
                viewModel.startWatering(listOf(zone.ith), minutes)
            }
        )
    }

    if (showMultiZoneSheet) {
        MultiZonePresetSheet(
            zones = uiState.device?.zones.orEmpty(),
            zoneNameResolver = { uiState.zoneDisplayName(it) },
            onDismiss = { showMultiZoneSheet = false },
            onRunNow = { zoneDurationsOrdered ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ensureNotificationPermissionIfNeeded()
                viewModel.startPerZoneWatering(zoneDurationsOrdered)
            },
            onSavePreset = { name, zoneIds, mins, durMap ->
                viewModel.savePreset(name, zoneIds, mins, durMap)
            }
        )
    }

    if (showRainDelay) {
        RainDelayBottomSheet(
            onDismiss = { showRainDelay = false },
            onApplyDelay = { days -> viewModel.setRainDelay(days) }
        )
    }

    if (showWeatherReport) {
        WeatherReportDialog(
            currentLocation = uiState.settings.weatherLocation,
            weatherUi = uiState.weatherUi,
            onFetchLocalWeather = { viewModel.fetchLocalWeather() },
            onSearchLocation = { query -> viewModel.searchWeatherLocations(query) },
            onSelectLocation = { loc -> viewModel.selectWeatherLocation(loc) },
            onDismiss = { showWeatherReport = false },
            onSubmit = { cond, rain, tMax, tMin ->
                viewModel.reportWeather(cond, rain, tMax, tMin)
            }
        )
    }

    customizeZoneTarget?.let { zone ->
        CustomizeZoneDialog(
            zoneIth = zone.ith,
            currentName = uiState.settings.customZoneNames[zone.ith].orEmpty(),
            currentIcon = uiState.zoneIcon(zone.ith),
            currentFlowRateLpm = uiState.settings.zoneFlowRatesLpm[zone.ith],
            onDismiss = { customizeZoneTarget = null },
            onSave = { newName, newIcon, flowRate ->
                viewModel.saveZoneCustomization(zone.ith, newName, newIcon, flowRate)
            }
        )
    }

    adjustMoistureTarget?.let { (zone, current) ->
        MoistureAdjustDialog(
            zoneName = uiState.zoneDisplayName(zone.ith),
            initialMoisture = current,
            onDismiss = { adjustMoistureTarget = null },
            onConfirm = { newVal -> viewModel.setZoneMoisture(zone.ith, newVal) }
        )
    }

    confirmPresetTarget?.let { preset ->
        ConfirmPresetDialog(
            preset = preset,
            zoneNameResolver = { uiState.zoneDisplayName(it) },
            onDismiss = { confirmPresetTarget = null },
            onConfirm = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ensureNotificationPermissionIfNeeded()
                viewModel.runPreset(preset)
            }
        )
    }

    if (showSettings) {
        SettingsBottomSheet(
            uiState = uiState,
            onDismiss = { showSettings = false },
            onSaveActiveCredentials = { label, key, ver, demo ->
                viewModel.saveActiveCredentials(label, key, ver, demo)
            },
            onAddController = { label, key, ver -> viewModel.addController(label, key, ver) },
            onSelectController = { id -> viewModel.selectController(id) },
            onDeleteController = { id -> viewModel.deleteController(id) },
            onAddWhisperer = { label, key, ver -> viewModel.addWhisperer(label, key, ver) },
            onDeleteWhisperer = { id -> viewModel.deleteWhisperer(id) },
            onTestConnection = { key, ver -> viewModel.testConnection(key, ver) },
            onThemeChange = { mode -> viewModel.setThemeMode(mode) },
            onConfirmQuickRunChange = { enabled -> viewModel.setConfirmQuickRun(enabled) },
            onNotificationsChange = { enabled ->
                viewModel.setNotificationsEnabled(enabled)
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !WateringNotificationManager.hasNotificationPermission(context)
                ) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onWaterCostChange = { cost -> viewModel.setWaterCostPerKl(cost) },
            onSaveGeminiKey = { key -> viewModel.setGeminiApiKey(key) },
            onWaDigitChange = { digit -> viewModel.setWaHouseLastDigit(digit) },
            onDeletePreset = { id -> viewModel.deletePreset(id) },
            onResetZoneNames = { viewModel.clearCustomZoneNames() },
            onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
            onOpenUpdateDialog = { showUpdateDialog = true }
        )
    }

    if (showAdvisor) {
        AdvisorBottomSheet(
            advisorUi = uiState.advisorUi,
            hasGeminiKey = uiState.settings.geminiApiKey.isNotBlank(),
            isActionBusy = uiState.isActionInProgress,
            onDismiss = { showAdvisor = false },
            onRefreshForecast = { viewModel.refreshAdvisor(forceForecast = true) },
            onGenerateAiBriefing = { viewModel.generateGeminiBriefing() },
            onRunRecommended = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ensureNotificationPermissionIfNeeded()
                viewModel.runRecommendedPlan()
            },
            onSaveAsPreset = { viewModel.saveRecommendedAsPreset() },
            onApplyRainDelay = { days -> viewModel.setRainDelay(days) },
            onSyncTodayRain = { viewModel.syncTodayRainToNetro() }
        )
    }

    if (showUpdateDialog && uiState.updateState.availableRelease != null) {
        AppUpdateDialog(
            updateState = uiState.updateState,
            onDismiss = { showUpdateDialog = false },
            onDownloadAndInstall = { viewModel.downloadAndInstallUpdate() },
            onOpenPermissionSettings = { viewModel.openInstallPermissionSettings() },
            onInstallDownloaded = { viewModel.installDownloadedApkIfPermitted() },
            onOpenReleasePage = { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            }
        )
    }
}

@Composable
private fun LoadingPlaceholder() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator()
            Text(
                text = "Connecting to your Netro Sprite...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ErrorPlaceholder(
    message: String,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onTryDemo: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = "Couldn't reach Netro Sprite",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(0.75f)
            ) {
                Text("Retry")
            }
            OutlinedButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(0.75f)
            ) {
                Text("Open Settings")
            }
            OutlinedButton(
                onClick = onTryDemo,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(0.75f)
            ) {
                Text("Try Demo Mode")
            }
        }
    }
}
