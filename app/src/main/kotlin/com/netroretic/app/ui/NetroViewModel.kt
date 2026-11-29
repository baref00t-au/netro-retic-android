package com.netroretic.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netroretic.app.BuildConfig
import com.netroretic.app.data.model.ControllerSnapshot
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.NetroDevice
import com.netroretic.app.data.model.NetroMeta
import com.netroretic.app.data.model.NetroMoisture
import com.netroretic.app.data.model.NetroSchedule
import com.netroretic.app.data.model.QuickPreset
import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.data.prefs.NetroPreferences
import com.netroretic.app.data.prefs.UserSettings
import com.netroretic.app.data.repository.NetroRepository
import com.netroretic.app.data.update.AppReleaseInfo
import com.netroretic.app.data.update.GitHubUpdateManager
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ConnectionTestState(
    val isTesting: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

data class AppUpdateUiState(
    val isChecking: Boolean = false,
    val availableRelease: AppReleaseInfo? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedApk: File? = null,
    val needsInstallPermission: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val bannerDismissed: Boolean = false
)

data class NetroUiState(
    val settings: UserSettings = UserSettings(),
    val snapshot: ControllerSnapshot? = null,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isActionInProgress: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val nowEpochSeconds: Long = Instant.now().epochSecond,
    val connectionTest: ConnectionTestState = ConnectionTestState(),
    val updateState: AppUpdateUiState = AppUpdateUiState()
) {
    val device: NetroDevice? get() = snapshot?.device
    val meta: NetroMeta? get() = snapshot?.meta
    val schedules: List<NetroSchedule> get() = snapshot?.schedules.orEmpty()
    val moistures: List<NetroMoisture> get() = snapshot?.moistures.orEmpty()
    val schedulesError: String? get() = snapshot?.schedulesError

    val executingSchedule: NetroSchedule?
        get() = schedules.firstOrNull { it.isExecuting }

    val upcomingSchedules: List<NetroSchedule>
        get() = schedules
            .filter { it.isUpcoming || it.isExecuting }
            .sortedWith(compareBy<NetroSchedule> { it.localDate }.thenBy { it.localStartTime })

    val historySchedules: List<NetroSchedule>
        get() = schedules
            .filter { it.isExecuted }
            .sortedWith(compareByDescending<NetroSchedule> { it.localDate }.thenByDescending { it.localStartTime })

    val latestMoistureByZone: Map<Int, NetroMoisture>
        get() = moistures
            .groupBy { it.zone }
            .mapValues { (_, list) -> list.maxBy { it.date } }

    fun zoneDisplayName(ith: Int): String {
        val hwName = device?.zones?.firstOrNull { it.ith == ith }?.name ?: "Zone $ith"
        return settings.displayZoneName(ith, hwName)
    }
}

class NetroViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = NetroPreferences(appContext)
    private val repository = NetroRepository()
    private val updateManager = GitHubUpdateManager()

    private val _uiState = MutableStateFlow(NetroUiState())
    val uiState: StateFlow<NetroUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var lastLoadedKeySignature: String? = null

    init {
        observeSettings()
        checkForUpdates(manual = false)
    }

    private fun observeSettings() {
        viewModelScope.launch {
            preferences.settingsFlow
                .distinctUntilChanged()
                .collect { newSettings ->
                    val signature = "${newSettings.apiKey}|${newSettings.apiVersion}|${newSettings.demoMode}"
                    val credentialsChanged = signature != lastLoadedKeySignature
                    _uiState.update { it.copy(settings = newSettings) }
                    if (credentialsChanged) {
                        lastLoadedKeySignature = signature
                        refresh(isInitial = _uiState.value.snapshot == null)
                    }
                }
        }
    }

    fun checkForUpdates(manual: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        isChecking = true,
                        errorMessage = null,
                        statusMessage = if (manual) "Checking GitHub Releases..." else it.updateState.statusMessage
                    )
                )
            }
            runCatching { updateManager.checkForUpdate(BuildConfig.VERSION_NAME) }
                .onSuccess { release ->
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                isChecking = false,
                                availableRelease = release,
                                bannerDismissed = if (manual) false else it.updateState.bannerDismissed,
                                statusMessage = when {
                                    release != null -> "Update available: v${release.versionName}"
                                    manual -> "You're up to date (v${BuildConfig.VERSION_NAME})"
                                    else -> null
                                },
                                errorMessage = null
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                isChecking = false,
                                statusMessage = null,
                                errorMessage = if (manual) (err.message ?: "Update check failed") else null
                            )
                        )
                    }
                }
        }
    }

    fun downloadAndInstallUpdate() {
        val release = _uiState.value.updateState.availableRelease ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        isDownloading = true,
                        downloadProgress = 0f,
                        errorMessage = null,
                        needsInstallPermission = false
                    )
                )
            }
            runCatching {
                updateManager.downloadApk(appContext, release) { progress ->
                    _uiState.update {
                        it.copy(updateState = it.updateState.copy(downloadProgress = progress))
                    }
                }
            }.onSuccess { apkFile ->
                if (GitHubUpdateManager.canInstallPackages(appContext)) {
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                isDownloading = false,
                                downloadedApk = apkFile,
                                needsInstallPermission = false
                            )
                        )
                    }
                    GitHubUpdateManager.launchApkInstaller(appContext, apkFile)
                } else {
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                isDownloading = false,
                                downloadedApk = apkFile,
                                needsInstallPermission = true
                            )
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            isDownloading = false,
                            errorMessage = err.message ?: "Download failed"
                        )
                    )
                }
            }
        }
    }

    fun openInstallPermissionSettings() {
        GitHubUpdateManager.openInstallPermissionSettings(appContext)
    }

    fun installDownloadedApkIfPermitted() {
        val apk = _uiState.value.updateState.downloadedApk ?: return
        if (!apk.exists()) {
            downloadAndInstallUpdate()
            return
        }
        if (GitHubUpdateManager.canInstallPackages(appContext)) {
            _uiState.update {
                it.copy(updateState = it.updateState.copy(needsInstallPermission = false))
            }
            GitHubUpdateManager.launchApkInstaller(appContext, apk)
        } else {
            GitHubUpdateManager.openInstallPermissionSettings(appContext)
        }
    }

    fun dismissUpdateBanner() {
        _uiState.update {
            it.copy(updateState = it.updateState.copy(bannerDismissed = true))
        }
    }

    fun refresh(isInitial: Boolean = false) {
        val settings = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInitialLoading = isInitial && it.snapshot == null,
                    isRefreshing = !isInitial,
                    errorMessage = null
                )
            }
            runCatching { repository.fetchSnapshot(settings) }
                .onSuccess { snapshot ->
                    _uiState.update {
                        it.copy(
                            snapshot = snapshot,
                            isInitialLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            nowEpochSeconds = Instant.now().epochSecond
                        )
                    }
                    syncActiveWateringTimers(snapshot)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isInitialLoading = false,
                            isRefreshing = false,
                            errorMessage = error.message ?: "Unable to connect to Netro"
                        )
                    }
                }
        }
    }

    private fun syncActiveWateringTimers(snapshot: ControllerSnapshot) {
        val active = snapshot.device.isWatering || snapshot.schedules.any { it.isExecuting }
        if (active) {
            if (tickerJob?.isActive != true) {
                tickerJob = viewModelScope.launch {
                    while (isActive) {
                        _uiState.update { it.copy(nowEpochSeconds = Instant.now().epochSecond) }
                        delay(1000L)
                    }
                }
            }
            if (autoRefreshJob?.isActive != true) {
                autoRefreshJob = viewModelScope.launch {
                    while (isActive) {
                        delay(30_000L)
                        refresh(isInitial = false)
                    }
                }
            }
        } else {
            tickerJob?.cancel()
            tickerJob = null
            autoRefreshJob?.cancel()
            autoRefreshJob = null
        }
    }

    fun startWatering(zones: List<Int>, durationMinutes: Int, delayMinutes: Int = 0) {
        val settings = _uiState.value.settings
        val zoneSummary = if (zones.size == 1) {
            _uiState.value.zoneDisplayName(zones.first())
        } else {
            "${zones.size} zones"
        }
        val delaySuffix = if (delayMinutes > 0) " (starts in ${delayMinutes}m)" else ""
        runAction("Started $zoneSummary for ${durationMinutes} min$delaySuffix") {
            repository.startWatering(settings, zones, durationMinutes, delayMinutes)
        }
    }

    fun runPreset(preset: QuickPreset) {
        val settings = _uiState.value.settings
        runAction("Started \"${preset.name}\" (${preset.durationMinutes} min/zone)") {
            repository.startWatering(settings, preset.zoneIds, preset.durationMinutes, 0)
        }
    }

    fun stopWatering() {
        val settings = _uiState.value.settings
        runAction("Stopped all watering") {
            repository.stopWatering(settings)
        }
    }

    fun setRainDelay(days: Int) {
        val settings = _uiState.value.settings
        val label = if (days == 1) "1 day" else "$days days"
        runAction("Watering paused for $label", postDelayMs = 1200L) {
            repository.setRainDelay(settings, days)
        }
    }

    fun setControllerEnabled(enabled: Boolean) {
        val settings = _uiState.value.settings
        val message = if (enabled) "Controller resumed (Online)" else "Controller set to Standby"
        runAction(message, postDelayMs = 1200L) {
            repository.setControllerEnabled(settings, enabled)
        }
    }

    fun setZoneMoisture(zoneIth: Int, moisturePercent: Int) {
        val settings = _uiState.value.settings
        val name = _uiState.value.zoneDisplayName(zoneIth)
        runAction("Set $name moisture to $moisturePercent%") {
            repository.setZoneMoisture(settings, moisturePercent, listOf(zoneIth))
        }
    }

    fun reportWeather(
        condition: WeatherCondition,
        rainMm: Double?,
        tempMaxC: Double?,
        tempMinC: Double?,
        date: String = LocalDate.now().toString()
    ) {
        val settings = _uiState.value.settings
        val rainNote = if (rainMm != null && rainMm > 0) " (${rainMm}mm rain)" else ""
        runAction("Reported ${condition.label}$rainNote to Netro") {
            repository.reportWeather(settings, date, condition, rainMm, tempMaxC, tempMinC)
        }
    }

    fun saveCustomZoneName(zoneIth: Int, customName: String) {
        viewModelScope.launch {
            preferences.setCustomZoneName(zoneIth, customName)
            val msg = if (customName.isBlank()) {
                "Reset Zone $zoneIth to default name"
            } else {
                "Renamed Zone $zoneIth to \"${customName.trim()}\""
            }
            _uiState.update { it.copy(snackbarMessage = msg) }
        }
    }

    fun clearCustomZoneNames() {
        viewModelScope.launch {
            preferences.clearCustomZoneNames()
            _uiState.update { it.copy(snackbarMessage = "Reset all custom zone names") }
        }
    }

    fun savePreset(name: String, zoneIds: List<Int>, durationMinutes: Int) {
        if (name.isBlank() || zoneIds.isEmpty()) return
        viewModelScope.launch {
            val preset = QuickPreset(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                zoneIds = zoneIds.sorted(),
                durationMinutes = durationMinutes.coerceIn(1, 180)
            )
            preferences.savePreset(preset)
            _uiState.update { it.copy(snackbarMessage = "Saved preset \"${preset.name}\"") }
        }
    }

    fun deletePreset(presetId: String) {
        viewModelScope.launch {
            preferences.deletePreset(presetId)
            _uiState.update { it.copy(snackbarMessage = "Preset removed") }
        }
    }

    fun saveCredentials(apiKey: String, version: NetroApiVersion, demoMode: Boolean) {
        viewModelScope.launch {
            preferences.saveCredentials(apiKey, version, demoMode)
            _uiState.update {
                it.copy(
                    connectionTest = ConnectionTestState(),
                    snackbarMessage = if (demoMode) "Demo Mode enabled" else "Connection settings saved"
                )
            }
        }
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDemoMode(enabled)
        }
    }

    fun testConnection(apiKey: String, version: NetroApiVersion) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(connectionTest = ConnectionTestState(isTesting = true))
            }
            runCatching { repository.testConnection(apiKey, version) }
                .onSuccess { (device, meta) ->
                    val tokens = meta?.let { " · ${it.tokenRemaining}/${it.tokenLimit} calls left" }.orEmpty()
                    _uiState.update {
                        it.copy(
                            connectionTest = ConnectionTestState(
                                isTesting = false,
                                successMessage = "Connected to ${device.name} (${device.zoneNum} zones, ${device.status})$tokens"
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            connectionTest = ConnectionTestState(
                                isTesting = false,
                                errorMessage = err.message ?: "Connection failed"
                            )
                        )
                    }
                }
        }
    }

    fun clearConnectionTest() {
        _uiState.update { it.copy(connectionTest = ConnectionTestState()) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun runAction(
        successMessage: String,
        postDelayMs: Long = 500L,
        block: suspend () -> NetroMeta?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null) }
            runCatching { block() }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isActionInProgress = false,
                            snackbarMessage = successMessage
                        )
                    }
                    delay(postDelayMs)
                    refresh(isInitial = false)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isActionInProgress = false,
                            snackbarMessage = err.message ?: "Action failed"
                        )
                    }
                }
        }
    }

    override fun onCleared() {
        tickerJob?.cancel()
        autoRefreshJob?.cancel()
        super.onCleared()
    }
}
