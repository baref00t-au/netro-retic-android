package com.netroretic.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netroretic.app.BuildConfig
import com.netroretic.app.data.advisor.GeminiAdvisorClient
import com.netroretic.app.data.advisor.WateringAdvisorEngine
import com.netroretic.app.data.advisor.WateringAdvisorPlan
import com.netroretic.app.data.model.AppThemeMode
import com.netroretic.app.data.model.ControllerSnapshot
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.NetroDevice
import com.netroretic.app.data.model.NetroMeta
import com.netroretic.app.data.model.NetroMoisture
import com.netroretic.app.data.model.NetroSchedule
import com.netroretic.app.data.model.QuickPreset
import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.data.model.WeatherLocation
import com.netroretic.app.data.model.WhispererSnapshot
import com.netroretic.app.data.model.ZoneIconType
import com.netroretic.app.data.prefs.NetroPreferences
import com.netroretic.app.data.prefs.UserSettings
import com.netroretic.app.data.repository.NetroRepository
import com.netroretic.app.data.update.AppReleaseInfo
import com.netroretic.app.data.update.GitHubUpdateManager
import com.netroretic.app.data.weather.DailyForecast
import com.netroretic.app.data.weather.LocalWeatherSummary
import com.netroretic.app.data.weather.OpenMeteoClient
import com.netroretic.app.notification.WateringNotificationManager
import com.netroretic.app.tile.NetroQuickTileService
import com.netroretic.app.ui.util.NetroTimeUtils
import com.netroretic.app.widget.NetroWidgetProvider
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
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

data class LocalWeatherUiState(
    val isLoading: Boolean = false,
    val summary: LocalWeatherSummary? = null,
    val errorMessage: String? = null,
    val isSearchingLocations: Boolean = false,
    val locationResults: List<WeatherLocation> = emptyList()
)

data class AdvisorUiState(
    val isLoading: Boolean = false,
    val plan: WateringAdvisorPlan? = null,
    val errorMessage: String? = null,
    val isGeneratingAiBriefing: Boolean = false,
    val aiErrorMessage: String? = null
)

data class NetroUiState(
    val settings: UserSettings = UserSettings(),
    val snapshot: ControllerSnapshot? = null,
    val optimisticExecuting: NetroSchedule? = null,
    val isShowingCachedData: Boolean = false,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isActionInProgress: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val nowEpochSeconds: Long = Instant.now().epochSecond,
    val connectionTest: ConnectionTestState = ConnectionTestState(),
    val updateState: AppUpdateUiState = AppUpdateUiState(),
    val weatherUi: LocalWeatherUiState = LocalWeatherUiState(),
    val advisorUi: AdvisorUiState = AdvisorUiState()
) {
    val device: NetroDevice? get() = snapshot?.device
    val meta: NetroMeta? get() = snapshot?.meta
    val schedules: List<NetroSchedule> get() = snapshot?.schedules.orEmpty()
    val moistures: List<NetroMoisture> get() = snapshot?.moistures.orEmpty()
    val whisperers: List<WhispererSnapshot> get() = snapshot?.whisperers.orEmpty()
    val schedulesError: String? get() = snapshot?.schedulesError

    val executingSchedule: NetroSchedule?
        get() = schedules.firstOrNull { it.isExecuting } ?: optimisticExecuting

    val isActivelyWatering: Boolean
        get() = device?.isWatering == true || executingSchedule != null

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

    /**
     * Today's local rain prompt (when Open-Meteo sees >= 2mm today and user hasn't synced today yet).
     */
    val todayRainSyncPrompt: DailyForecast?
        get() {
            val today = advisorUi.plan?.forecast?.firstOrNull() ?: return null
            if (today.rainMm < 2.0) return null
            if (settings.lastRainSyncedDate == today.date) return null
            return today
        }

    fun zoneDisplayName(ith: Int): String {
        val hwName = device?.zones?.firstOrNull { it.ith == ith }?.name ?: "Zone $ith"
        return settings.displayZoneName(ith, hwName)
    }

    fun zoneIcon(ith: Int): ZoneIconType = settings.zoneIcon(ith)
}

class NetroViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = NetroPreferences(appContext)
    private val repository = NetroRepository()
    private val updateManager = GitHubUpdateManager()
    private val openMeteo = OpenMeteoClient()
    private val geminiClient = GeminiAdvisorClient()

    private val _uiState = MutableStateFlow(NetroUiState())
    val uiState: StateFlow<NetroUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var scheduledStartTriggerJob: Job? = null
    private var optimisticConfirmJob: Job? = null

    private var lastLoadedKeySignature: String? = null
    private var lastActiveWateringZoneName: String? = null
    private var lastSuccessfulFetchMillis: Long = 0L
    private var optimisticExpiresAtMillis: Long = 0L

    private var cachedForecast: List<DailyForecast>? = null
    private var cachedForecastLocationKey: String? = null
    private var cachedForecastFetchedAtMillis: Long = 0L

    private val isoUtcFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    private val localTimeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")

    init {
        WateringNotificationManager.ensureChannels(appContext)
        observeSettings()
        checkForUpdates(manual = false)
    }

    private fun signatureFor(s: UserSettings): String =
        "${s.activeControllerId}|${s.apiKey}|${s.apiVersion}|${s.demoMode}|${s.whisperers.joinToString(",") { it.id }}"

    private fun observeSettings() {
        viewModelScope.launch {
            preferences.settingsFlow
                .distinctUntilChanged()
                .collect { newSettings ->
                    val signature = signatureFor(newSettings)
                    val sourceChanged = signature != lastLoadedKeySignature
                    val locKey = "${newSettings.weatherLocation.latitude},${newSettings.weatherLocation.longitude}"
                    val locChanged = cachedForecastLocationKey != null && locKey != cachedForecastLocationKey

                    _uiState.update { it.copy(settings = newSettings) }

                    if (sourceChanged) {
                        lastLoadedKeySignature = signature
                        val cached = preferences.loadCachedSnapshot(signature)
                        if (cached != null) {
                            _uiState.update {
                                it.copy(
                                    snapshot = cached,
                                    isShowingCachedData = true,
                                    isInitialLoading = false
                                )
                            }
                            refresh(isInitial = false)
                        } else {
                            refresh(isInitial = true)
                        }
                    } else if (locChanged) {
                        cachedForecast = null
                        refreshAdvisor(forceForecast = true)
                    } else {
                        // Recompute advisor locally if zone names/icons/roster changed
                        recomputeAdvisorFromCachedForecast()
                    }
                }
        }
    }

    /**
     * Automatically syncs when returning to the app from background so active scheduled
     * or external runs appear immediately without manual pull-to-refresh.
     */
    fun onAppResumed() {
        val elapsed = System.currentTimeMillis() - lastSuccessfulFetchMillis
        val currentlyWatering = _uiState.value.isActivelyWatering
        val minIntervalMs = if (currentlyWatering) 5_000L else 15_000L
        if (elapsed >= minIntervalMs && !_uiState.value.isRefreshing && !_uiState.value.isInitialLoading) {
            refresh(isInitial = false)
        }
    }

    fun refresh(isInitial: Boolean = false) {
        val settings = _uiState.value.settings
        val signature = signatureFor(settings)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInitialLoading = isInitial && it.snapshot == null,
                    isRefreshing = !isInitial || it.snapshot != null,
                    errorMessage = null
                )
            }
            runCatching { repository.fetchSnapshot(settings) }
                .onSuccess { snapshot ->
                    lastSuccessfulFetchMillis = System.currentTimeMillis()
                    preferences.saveCachedSnapshot(signature, snapshot)

                    val cloudConfirmedActive = snapshot.device.isWatering || snapshot.schedules.any { it.isExecuting }
                    val keepOptimistic = !cloudConfirmedActive &&
                        _uiState.value.optimisticExecuting != null &&
                        System.currentTimeMillis() < optimisticExpiresAtMillis

                    _uiState.update {
                        it.copy(
                            snapshot = snapshot,
                            optimisticExecuting = if (keepOptimistic) it.optimisticExecuting else null,
                            isShowingCachedData = false,
                            isInitialLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            nowEpochSeconds = Instant.now().epochSecond
                        )
                    }
                    syncActiveWateringTimersAndNotifications()
                    scheduleNextRunTrigger(snapshot)
                    NetroWidgetProvider.updateAllWidgets(appContext, settings, snapshot)
                    NetroQuickTileService.requestTileSync(appContext)
                    refreshAdvisor(forceForecast = false)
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

    private fun scheduleNextRunTrigger(snapshot: ControllerSnapshot) {
        scheduledStartTriggerJob?.cancel()
        scheduledStartTriggerJob = null

        val nowSec = Instant.now().epochSecond
        val nextUpcoming = snapshot.schedules
            .filter { it.isUpcoming }
            .mapNotNull { sch ->
                val startSec = NetroTimeUtils.parseUtcInstant(sch.startTime)?.epochSecond ?: return@mapNotNull null
                val endSec = NetroTimeUtils.parseUtcInstant(sch.endTime)?.epochSecond ?: startSec
                Triple(sch, startSec, endSec)
            }
            .filter { (_, startSec, endSec) ->
                // Either currently crossing start/end window, or starting within next 6 hours
                endSec > nowSec && startSec <= nowSec + 6 * 3600L
            }
            .minByOrNull { it.second } ?: return

        val delayMs = ((nextUpcoming.second - nowSec) * 1000L + 3_000L).coerceAtLeast(3_000L)
        scheduledStartTriggerJob = viewModelScope.launch {
            delay(delayMs)
            refresh(isInitial = false)
        }
    }

    private fun syncActiveWateringTimersAndNotifications() {
        val state = _uiState.value
        val settings = state.settings
        val snapshot = state.snapshot
        val executing = state.executingSchedule
        val active = state.isActivelyWatering

        if (active) {
            val zoneName = executing?.let { state.zoneDisplayName(it.zone) }
                ?: snapshot?.device?.name
                ?: "Netro Sprite"
            lastActiveWateringZoneName = zoneName

            if (settings.notificationsEnabled) {
                WateringNotificationManager.showWateringActive(
                    context = appContext,
                    zoneName = zoneName,
                    endTimeLabel = executing?.let { NetroTimeUtils.formatShortTime(it.localEndTime) },
                    source = executing?.source
                )
            }

            if (tickerJob?.isActive != true) {
                tickerJob = viewModelScope.launch {
                    while (isActive) {
                        val nowSec = Instant.now().epochSecond
                        _uiState.update { it.copy(nowEpochSeconds = nowSec) }
                        // Auto-clear expired optimistic schedule once its end time passes
                        val opt = _uiState.value.optimisticExecuting
                        if (opt != null) {
                            val endSec = NetroTimeUtils.parseUtcInstant(opt.endTime)?.epochSecond ?: 0L
                            if (nowSec >= endSec) {
                                _uiState.update { it.copy(optimisticExecuting = null) }
                                refresh(isInitial = false)
                            }
                        }
                        delay(1000L)
                    }
                }
            }
            if (autoRefreshJob?.isActive != true) {
                autoRefreshJob = viewModelScope.launch {
                    while (isActive) {
                        delay(25_000L)
                        refresh(isInitial = false)
                    }
                }
            }
        } else {
            val previouslyWatering = lastActiveWateringZoneName
            if (previouslyWatering != null) {
                lastActiveWateringZoneName = null
                if (settings.notificationsEnabled) {
                    WateringNotificationManager.showWateringFinished(appContext, previouslyWatering)
                } else {
                    WateringNotificationManager.cancelActive(appContext)
                }
            } else {
                WateringNotificationManager.cancelActive(appContext)
            }
            tickerJob?.cancel()
            tickerJob = null
            autoRefreshJob?.cancel()
            autoRefreshJob = null
        }
    }

    private fun setOptimisticWatering(firstZoneIth: Int, durationMinutes: Int) {
        val nowLocal = LocalDateTime.now()
        val endLocal = nowLocal.plusMinutes(durationMinutes.toLong())
        val nowUtc = LocalDateTime.now(ZoneOffset.UTC)
        val endUtc = nowUtc.plusMinutes(durationMinutes.toLong())

        val synthetic = NetroSchedule(
            id = "optimistic_${System.currentTimeMillis()}",
            zone = firstZoneIth,
            startTime = nowUtc.format(isoUtcFmt),
            endTime = endUtc.format(isoUtcFmt),
            localDate = nowLocal.toLocalDate().toString(),
            localStartTime = nowLocal.format(localTimeFmt),
            localEndTime = endLocal.format(localTimeFmt),
            source = "MANUAL",
            status = "EXECUTING"
        )
        optimisticExpiresAtMillis = System.currentTimeMillis() + 30_000L
        _uiState.update {
            it.copy(
                optimisticExecuting = synthetic,
                nowEpochSeconds = Instant.now().epochSecond
            )
        }
        syncActiveWateringTimersAndNotifications()

        // Follow-up syncs to catch Netro cloud transition (typically 2-6s after water.json)
        optimisticConfirmJob?.cancel()
        optimisticConfirmJob = viewModelScope.launch {
            delay(2_500L)
            refresh(isInitial = false)
            delay(4_500L)
            if (_uiState.value.optimisticExecuting != null) {
                refresh(isInitial = false)
            }
        }
    }

    // --- AI / Temperature Watering Advisor ---

    fun refreshAdvisor(forceForecast: Boolean = false) {
        val state = _uiState.value
        val device = state.device ?: return
        val location = state.settings.weatherLocation
        val locKey = "${location.latitude},${location.longitude}"
        val cacheFresh = !forceForecast &&
            cachedForecast != null &&
            cachedForecastLocationKey == locKey &&
            (System.currentTimeMillis() - cachedForecastFetchedAtMillis) < 30 * 60 * 1000L

        if (cacheFresh) {
            recomputeAdvisorFromCachedForecast()
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(advisorUi = it.advisorUi.copy(isLoading = true, errorMessage = null))
            }
            runCatching { openMeteo.fetchSevenDayForecast(location, forecastDays = 7) }
                .onSuccess { forecast ->
                    cachedForecast = forecast
                    cachedForecastLocationKey = locKey
                    cachedForecastFetchedAtMillis = System.currentTimeMillis()
                    recomputeAdvisorFromCachedForecast()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            advisorUi = it.advisorUi.copy(
                                isLoading = false,
                                errorMessage = err.message ?: "Unable to load 7-day forecast"
                            )
                        )
                    }
                }
        }
    }

    private fun recomputeAdvisorFromCachedForecast() {
        val forecast = cachedForecast ?: return
        val state = _uiState.value
        val device = state.device ?: return
        val existingBriefing = state.advisorUi.plan?.aiBriefing

        val plan = WateringAdvisorEngine.generatePlan(
            locationName = state.settings.weatherLocation.name,
            forecast = forecast,
            zones = device.zones,
            latestMoistureByZone = state.latestMoistureByZone,
            zoneNameResolver = { ith, fallback -> state.settings.displayZoneName(ith, fallback) },
            zoneIconResolver = { ith -> state.settings.zoneIcon(ith) },
            waHouseLastDigit = state.settings.waHouseLastDigit
        ).copy(aiBriefing = existingBriefing)

        _uiState.update {
            it.copy(
                advisorUi = it.advisorUi.copy(
                    isLoading = false,
                    plan = plan,
                    errorMessage = null
                )
            )
        }
    }

    fun generateGeminiBriefing() {
        val state = _uiState.value
        val plan = state.advisorUi.plan ?: return
        val key = state.settings.geminiApiKey.trim()
        if (key.isEmpty()) {
            _uiState.update {
                it.copy(
                    advisorUi = it.advisorUi.copy(
                        aiErrorMessage = "Add a free Gemini API key in Settings → AI Advisor to generate custom AI briefings."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(advisorUi = it.advisorUi.copy(isGeneratingAiBriefing = true, aiErrorMessage = null))
            }
            runCatching { geminiClient.generateGardenBriefing(key, plan) }
                .onSuccess { briefing ->
                    _uiState.update {
                        it.copy(
                            advisorUi = it.advisorUi.copy(
                                isGeneratingAiBriefing = false,
                                plan = it.advisorUi.plan?.copy(aiBriefing = briefing),
                                aiErrorMessage = null
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            advisorUi = it.advisorUi.copy(
                                isGeneratingAiBriefing = false,
                                aiErrorMessage = err.message ?: "Gemini briefing failed"
                            )
                        )
                    }
                }
        }
    }

    fun runRecommendedPlan() {
        val plan = _uiState.value.advisorUi.plan ?: return
        val needed = plan.zonesNeedingWaterToday
        if (needed.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "All zones look hydrated today!") }
            return
        }
        val ordered = needed.map { it.zoneIth to it.recommendedMinutes }
        startPerZoneWatering(
            zoneDurationsOrdered = ordered,
            successMessage = "Started AI recommended run (${ordered.size} zones, ${plan.totalRecommendedMinutesToday}m total)"
        )
    }

    fun saveRecommendedAsPreset() {
        val plan = _uiState.value.advisorUi.plan ?: return
        val targets = plan.zonesNeedingWaterToday.ifEmpty {
            plan.zoneAdvice.filter { it.recommendedMinutes > 0 }
        }
        if (targets.isEmpty()) return
        val durMap = targets.associate { it.zoneIth to it.recommendedMinutes }
        val avgMin = targets.map { it.recommendedMinutes }.average().toInt().coerceAtLeast(1)
        savePreset(
            name = "Smart ${plan.heatTier.label} Plan",
            zoneIds = targets.map { it.zoneIth },
            durationMinutes = avgMin,
            zoneDurations = durMap
        )
    }

    fun syncTodayRainToNetro() {
        val todayForecast = _uiState.value.todayRainSyncPrompt
            ?: _uiState.value.advisorUi.plan?.forecast?.firstOrNull()
            ?: return
        val settings = _uiState.value.settings
        runAction(
            successMessage = "Synced ${String.format("%.1f", todayForecast.rainMm)} mm local rain to Netro"
        ) {
            val meta = repository.reportWeather(
                settings = settings,
                date = todayForecast.date,
                condition = todayForecast.condition,
                rainMm = todayForecast.rainMm,
                tempMaxC = todayForecast.tempMaxC,
                tempMinC = todayForecast.tempMinC
            )
            preferences.markRainSynced(todayForecast.date)
            meta
        }
    }

    // --- Local Weather (Open-Meteo) ---

    fun fetchLocalWeather() {
        val location = _uiState.value.settings.weatherLocation
        viewModelScope.launch {
            _uiState.update {
                it.copy(weatherUi = it.weatherUi.copy(isLoading = true, errorMessage = null))
            }
            runCatching { openMeteo.fetchTodayWeather(location) }
                .onSuccess { summary ->
                    _uiState.update {
                        it.copy(
                            weatherUi = it.weatherUi.copy(
                                isLoading = false,
                                summary = summary,
                                errorMessage = null
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            weatherUi = it.weatherUi.copy(
                                isLoading = false,
                                errorMessage = err.message ?: "Unable to fetch local weather"
                            )
                        )
                    }
                }
        }
    }

    fun searchWeatherLocations(query: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(weatherUi = it.weatherUi.copy(isSearchingLocations = true, errorMessage = null))
            }
            runCatching { openMeteo.searchLocations(query) }
                .onSuccess { results ->
                    _uiState.update {
                        it.copy(
                            weatherUi = it.weatherUi.copy(
                                isSearchingLocations = false,
                                locationResults = results
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            weatherUi = it.weatherUi.copy(
                                isSearchingLocations = false,
                                errorMessage = err.message ?: "Location search failed"
                            )
                        )
                    }
                }
        }
    }

    fun selectWeatherLocation(location: WeatherLocation) {
        viewModelScope.launch {
            preferences.setWeatherLocation(location)
            _uiState.update {
                it.copy(weatherUi = it.weatherUi.copy(locationResults = emptyList(), summary = null))
            }
            fetchLocalWeather()
        }
    }

    fun clearWeatherUiError() {
        _uiState.update {
            it.copy(weatherUi = it.weatherUi.copy(errorMessage = null, locationResults = emptyList()))
        }
    }

    // --- GitHub Auto-Updater ---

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

    // --- Controller Controls ---

    fun startWatering(zones: List<Int>, durationMinutes: Int, delayMinutes: Int = 0) {
        val settings = _uiState.value.settings
        val zoneSummary = if (zones.size == 1) {
            _uiState.value.zoneDisplayName(zones.first())
        } else {
            "${zones.size} zones"
        }
        val delaySuffix = if (delayMinutes > 0) " (starts in ${delayMinutes}m)" else ""
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null) }
            runCatching { repository.startWatering(settings, zones, durationMinutes, delayMinutes) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isActionInProgress = false,
                            snackbarMessage = "Started $zoneSummary for ${durationMinutes} min$delaySuffix"
                        )
                    }
                    if (delayMinutes == 0 && zones.isNotEmpty()) {
                        setOptimisticWatering(zones.first(), durationMinutes)
                    } else {
                        delay(1_200L)
                        refresh(isInitial = false)
                    }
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

    fun startPerZoneWatering(
        zoneDurationsOrdered: List<Pair<Int, Int>>,
        successMessage: String = "Started ${zoneDurationsOrdered.size} zones"
    ) {
        if (zoneDurationsOrdered.isEmpty()) return
        val settings = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null) }
            runCatching { repository.startPerZoneWatering(settings, zoneDurationsOrdered, 0) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isActionInProgress = false,
                            snackbarMessage = successMessage
                        )
                    }
                    val first = zoneDurationsOrdered.first()
                    setOptimisticWatering(first.first, first.second)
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

    fun runPreset(preset: QuickPreset) {
        val ordered = preset.zoneIds.map { it to preset.durationFor(it) }
        val detail = if (preset.hasPerZoneDurations) "${preset.totalMinutes}m total" else "${preset.durationMinutes} min/zone"
        startPerZoneWatering(
            zoneDurationsOrdered = ordered,
            successMessage = "Started \"${preset.name}\" ($detail)"
        )
    }

    fun stopWatering() {
        val settings = _uiState.value.settings
        lastActiveWateringZoneName = null
        optimisticConfirmJob?.cancel()
        optimisticExpiresAtMillis = 0L
        _uiState.update { it.copy(optimisticExecuting = null) }
        WateringNotificationManager.cancelActive(appContext)
        runAction("Stopped all watering", postDelayMs = 1_500L) {
            repository.stopWatering(settings)
        }
    }

    fun setRainDelay(days: Int) {
        val settings = _uiState.value.settings
        val label = if (days == 1) "1 day" else "$days days"
        runAction("Watering paused for $label", postDelayMs = 1_200L) {
            repository.setRainDelay(settings, days)
        }
    }

    fun setControllerEnabled(enabled: Boolean) {
        val settings = _uiState.value.settings
        val message = if (enabled) "Controller resumed (Online)" else "Controller set to Standby"
        runAction(message, postDelayMs = 1_200L) {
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
            val meta = repository.reportWeather(settings, date, condition, rainMm, tempMaxC, tempMinC)
            if ((rainMm ?: 0.0) >= 2.0) {
                preferences.markRainSynced(date)
            }
            meta
        }
    }

    // --- Preferences & Profiles ---

    fun saveZoneCustomization(zoneIth: Int, customName: String, icon: ZoneIconType, flowRateLpm: Double?) {
        viewModelScope.launch {
            preferences.setZoneCustomization(zoneIth, customName, icon, flowRateLpm)
            val label = customName.trim().ifBlank { "Zone $zoneIth" }
            _uiState.update { it.copy(snackbarMessage = "Updated Zone $zoneIth ($label)") }
        }
    }

    fun clearCustomZoneNames() {
        viewModelScope.launch {
            preferences.clearCustomZoneNames()
            _uiState.update { it.copy(snackbarMessage = "Reset all zone names, icons, and flow rates") }
        }
    }

    fun savePreset(
        name: String,
        zoneIds: List<Int>,
        durationMinutes: Int,
        zoneDurations: Map<Int, Int> = emptyMap()
    ) {
        if (name.isBlank() || zoneIds.isEmpty()) return
        viewModelScope.launch {
            val sortedZones = zoneIds.sorted()
            val cleanedMap = zoneDurations
                .filterKeys { it in sortedZones }
                .mapValues { (_, v) -> v.coerceIn(1, 180) }
            val preset = QuickPreset(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                zoneIds = sortedZones,
                durationMinutes = durationMinutes.coerceIn(1, 180),
                zoneDurations = cleanedMap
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

    fun saveActiveCredentials(label: String, apiKey: String, version: NetroApiVersion, demoMode: Boolean) {
        viewModelScope.launch {
            preferences.saveActiveCredentials(label, apiKey, version, demoMode)
            _uiState.update {
                it.copy(
                    connectionTest = ConnectionTestState(),
                    snackbarMessage = if (demoMode) "Demo Mode enabled" else "Controller settings saved"
                )
            }
        }
    }

    fun addController(label: String, apiKey: String, version: NetroApiVersion) {
        if (apiKey.isBlank()) return
        viewModelScope.launch {
            preferences.addController(label, apiKey, version)
            _uiState.update { it.copy(snackbarMessage = "Added controller \"${label.ifBlank { "Controller" }}\"") }
        }
    }

    fun selectController(controllerId: String) {
        viewModelScope.launch { preferences.selectController(controllerId) }
    }

    fun deleteController(controllerId: String) {
        viewModelScope.launch {
            preferences.deleteController(controllerId)
            _uiState.update { it.copy(snackbarMessage = "Controller removed") }
        }
    }

    fun addWhisperer(label: String, apiKey: String, version: NetroApiVersion) {
        if (apiKey.isBlank()) return
        viewModelScope.launch {
            preferences.addWhisperer(label, apiKey, version)
            _uiState.update { it.copy(snackbarMessage = "Added Whisperer sensor") }
        }
    }

    fun deleteWhisperer(whispererId: String) {
        viewModelScope.launch {
            preferences.deleteWhisperer(whispererId)
            _uiState.update { it.copy(snackbarMessage = "Whisperer sensor removed") }
        }
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch { preferences.setDemoMode(enabled) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setConfirmQuickRun(enabled: Boolean) {
        viewModelScope.launch { preferences.setConfirmQuickRun(enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setNotificationsEnabled(enabled)
            if (!enabled) WateringNotificationManager.cancelActive(appContext)
        }
    }

    fun setWaterCostPerKl(cost: Double) {
        viewModelScope.launch { preferences.setWaterCostPerKl(cost) }
    }

    fun setGeminiApiKey(key: String) {
        viewModelScope.launch {
            preferences.setGeminiApiKey(key)
            _uiState.update {
                it.copy(
                    snackbarMessage = if (key.isBlank()) "Gemini API key cleared" else "Gemini AI key saved"
                )
            }
        }
    }

    fun setWaHouseLastDigit(digit: Int?) {
        viewModelScope.launch { preferences.setWaHouseLastDigit(digit) }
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
        scheduledStartTriggerJob?.cancel()
        optimisticConfirmJob?.cancel()
        super.onCleared()
    }
}
