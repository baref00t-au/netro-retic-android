package com.netroretic.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.netroretic.app.BuildConfig
import com.netroretic.app.data.model.AppThemeMode
import com.netroretic.app.data.model.ControllerProfile
import com.netroretic.app.data.model.ControllerSnapshot
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.QuickPreset
import com.netroretic.app.data.model.WeatherLocation
import com.netroretic.app.data.model.WhispererProfile
import com.netroretic.app.data.model.ZoneIconType
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.netroDataStore: DataStore<Preferences> by preferencesDataStore(name = "netro_retic_prefs")

data class UserSettings(
    val controllers: List<ControllerProfile> = defaultControllers(),
    val activeControllerId: String = "default_controller",
    val whisperers: List<WhispererProfile> = emptyList(),
    val demoMode: Boolean = BuildConfig.DEFAULT_NETRO_KEY.isBlank(),
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val confirmQuickRun: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val weatherLocation: WeatherLocation = WeatherLocation(),
    val customZoneNames: Map<Int, String> = emptyMap(),
    val zoneIcons: Map<Int, ZoneIconType> = emptyMap(),
    val zoneFlowRatesLpm: Map<Int, Double> = emptyMap(),
    val waterCostPerKl: Double = 2.90,
    val geminiApiKey: String = "",
    val waHouseLastDigit: Int? = null,
    val lastRainSyncedDate: String = "",
    val presets: List<QuickPreset> = defaultPresets()
) {
    val activeController: ControllerProfile
        get() = controllers.firstOrNull { it.id == activeControllerId }
            ?: controllers.firstOrNull()
            ?: ControllerProfile(
                id = "default_controller",
                label = "Netro Sprite",
                apiKey = BuildConfig.DEFAULT_NETRO_KEY,
                apiVersion = NetroApiVersion.fromName(BuildConfig.DEFAULT_NETRO_API_VERSION)
            )

    val apiKey: String get() = activeController.apiKey
    val apiVersion: NetroApiVersion get() = activeController.apiVersion

    fun displayZoneName(ith: Int, fallback: String): String {
        val custom = customZoneNames[ith]?.trim()
        return if (!custom.isNullOrEmpty()) custom else fallback.ifBlank { "Zone $ith" }
    }

    fun zoneIcon(ith: Int): ZoneIconType = zoneIcons[ith] ?: ZoneIconType.SPRINKLER

    /**
     * Flow rate in Litres/minute for a zone (defaults to typical 12 L/min residential zone).
     */
    fun flowRateLpm(ith: Int): Double = zoneFlowRatesLpm[ith] ?: DEFAULT_ZONE_FLOW_LPM

    companion object {
        const val DEFAULT_ZONE_FLOW_LPM = 12.0

        fun defaultControllers(): List<ControllerProfile> = listOf(
            ControllerProfile(
                id = "default_controller",
                label = "Netro Sprite",
                apiKey = BuildConfig.DEFAULT_NETRO_KEY,
                apiVersion = NetroApiVersion.fromName(BuildConfig.DEFAULT_NETRO_API_VERSION)
            )
        )

        fun defaultPresets(): List<QuickPreset> = listOf(
            QuickPreset(
                id = "preset_odd",
                name = "Odd Zones (1, 3, 5)",
                zoneIds = listOf(1, 3, 5),
                durationMinutes = 10
            ),
            QuickPreset(
                id = "preset_even",
                name = "Even Zones (2, 4, 6)",
                zoneIds = listOf(2, 4, 6),
                durationMinutes = 10
            ),
            QuickPreset(
                id = "preset_quick_check",
                name = "Quick Retic Test (All)",
                zoneIds = listOf(1, 2, 3, 4, 5, 6),
                durationMinutes = 2
            )
        )
    }
}

class NetroPreferences(
    private val context: Context,
    private val json: Json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
) {
    private object Keys {
        val API_KEY = stringPreferencesKey("api_key")
        val API_VERSION = stringPreferencesKey("api_version")

        val CONTROLLERS = stringPreferencesKey("controllers_json")
        val ACTIVE_CONTROLLER_ID = stringPreferencesKey("active_controller_id")
        val WHISPERERS = stringPreferencesKey("whisperers_json")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CONFIRM_QUICK_RUN = booleanPreferencesKey("confirm_quick_run")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val WEATHER_LOCATION = stringPreferencesKey("weather_location_json")
        val CUSTOM_ZONE_NAMES = stringPreferencesKey("custom_zone_names_json")
        val ZONE_ICONS = stringPreferencesKey("zone_icons_json")
        val ZONE_FLOW_RATES = stringPreferencesKey("zone_flow_rates_json")
        val WATER_COST_PER_KL = doublePreferencesKey("water_cost_per_kl")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val WA_HOUSE_LAST_DIGIT = intPreferencesKey("wa_house_last_digit")
        val LAST_RAIN_SYNCED_DATE = stringPreferencesKey("last_rain_synced_date")
        val PRESETS = stringPreferencesKey("presets_json")
        val CACHED_SNAPSHOT = stringPreferencesKey("cached_snapshot_json")
        val CACHED_SNAPSHOT_OWNER = stringPreferencesKey("cached_snapshot_owner")
    }

    private val zoneNameMapSerializer = MapSerializer(Int.serializer(), String.serializer())
    private val zoneIconMapSerializer = MapSerializer(Int.serializer(), ZoneIconType.serializer())
    private val zoneFlowMapSerializer = MapSerializer(Int.serializer(), Double.serializer())
    private val presetListSerializer = ListSerializer(QuickPreset.serializer())
    private val controllerListSerializer = ListSerializer(ControllerProfile.serializer())
    private val whispererListSerializer = ListSerializer(WhispererProfile.serializer())

    val settingsFlow: Flow<UserSettings> = context.netroDataStore.data.map { prefs ->
        val legacyKey = prefs[Keys.API_KEY] ?: BuildConfig.DEFAULT_NETRO_KEY
        val legacyVersion = NetroApiVersion.fromName(
            prefs[Keys.API_VERSION] ?: BuildConfig.DEFAULT_NETRO_API_VERSION
        )

        val controllers = prefs[Keys.CONTROLLERS]?.let { raw ->
            runCatching { json.decodeFromString(controllerListSerializer, raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: listOf(
            ControllerProfile(
                id = "default_controller",
                label = "Netro Sprite",
                apiKey = legacyKey,
                apiVersion = legacyVersion
            )
        )

        val activeId = prefs[Keys.ACTIVE_CONTROLLER_ID]
            ?.takeIf { id -> controllers.any { it.id == id } }
            ?: controllers.first().id

        val activeController = controllers.first { it.id == activeId }

        val whisperers = prefs[Keys.WHISPERERS]?.let { raw ->
            runCatching { json.decodeFromString(whispererListSerializer, raw) }.getOrNull()
        } ?: emptyList()

        val demoMode = prefs[Keys.DEMO_MODE] ?: activeController.apiKey.isBlank()
        val themeMode = AppThemeMode.fromName(prefs[Keys.THEME_MODE])
        val confirmQuickRun = prefs[Keys.CONFIRM_QUICK_RUN] ?: true
        val notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true

        val weatherLocation = prefs[Keys.WEATHER_LOCATION]?.let { raw ->
            runCatching { json.decodeFromString(WeatherLocation.serializer(), raw) }.getOrNull()
        } ?: WeatherLocation()

        val zoneNames = prefs[Keys.CUSTOM_ZONE_NAMES]?.let { raw ->
            runCatching { json.decodeFromString(zoneNameMapSerializer, raw) }.getOrNull()
        } ?: emptyMap()

        val zoneIcons = prefs[Keys.ZONE_ICONS]?.let { raw ->
            runCatching { json.decodeFromString(zoneIconMapSerializer, raw) }.getOrNull()
        } ?: emptyMap()

        val zoneFlows = prefs[Keys.ZONE_FLOW_RATES]?.let { raw ->
            runCatching { json.decodeFromString(zoneFlowMapSerializer, raw) }.getOrNull()
        } ?: emptyMap()

        val waterCostPerKl = prefs[Keys.WATER_COST_PER_KL] ?: 2.90
        val geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: ""
        val waDigit = prefs[Keys.WA_HOUSE_LAST_DIGIT]?.takeIf { it in 0..9 }
        val lastRainSynced = prefs[Keys.LAST_RAIN_SYNCED_DATE] ?: ""

        val presets = prefs[Keys.PRESETS]?.let { raw ->
            runCatching { json.decodeFromString(presetListSerializer, raw) }.getOrNull()
        } ?: UserSettings.defaultPresets()

        UserSettings(
            controllers = controllers,
            activeControllerId = activeId,
            whisperers = whisperers,
            demoMode = demoMode,
            themeMode = themeMode,
            confirmQuickRun = confirmQuickRun,
            notificationsEnabled = notificationsEnabled,
            weatherLocation = weatherLocation,
            customZoneNames = zoneNames,
            zoneIcons = zoneIcons,
            zoneFlowRatesLpm = zoneFlows,
            waterCostPerKl = waterCostPerKl,
            geminiApiKey = geminiApiKey,
            waHouseLastDigit = waDigit,
            lastRainSyncedDate = lastRainSynced,
            presets = presets
        )
    }

    suspend fun getCurrentSettings(): UserSettings = settingsFlow.first()

    suspend fun loadCachedSnapshot(ownerSignature: String): ControllerSnapshot? {
        val prefs = context.netroDataStore.data.first()
        if (prefs[Keys.CACHED_SNAPSHOT_OWNER] != ownerSignature) return null
        val raw = prefs[Keys.CACHED_SNAPSHOT] ?: return null
        return runCatching { json.decodeFromString(ControllerSnapshot.serializer(), raw) }.getOrNull()
    }

    suspend fun saveCachedSnapshot(ownerSignature: String, snapshot: ControllerSnapshot) {
        context.netroDataStore.edit { prefs ->
            prefs[Keys.CACHED_SNAPSHOT_OWNER] = ownerSignature
            prefs[Keys.CACHED_SNAPSHOT] = json.encodeToString(ControllerSnapshot.serializer(), snapshot)
        }
    }

    suspend fun saveActiveCredentials(
        label: String,
        apiKey: String,
        version: NetroApiVersion,
        demoMode: Boolean
    ) {
        context.netroDataStore.edit { prefs ->
            val currentList = readControllers(prefs).toMutableList()
            val activeId = prefs[Keys.ACTIVE_CONTROLLER_ID] ?: currentList.first().id
            val idx = currentList.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
            val existing = currentList[idx]
            currentList[idx] = existing.copy(
                label = label.trim().ifBlank { existing.label },
                apiKey = apiKey.trim(),
                apiVersion = version
            )
            prefs[Keys.CONTROLLERS] = json.encodeToString(controllerListSerializer, currentList)
            prefs[Keys.ACTIVE_CONTROLLER_ID] = currentList[idx].id
            prefs[Keys.API_KEY] = apiKey.trim()
            prefs[Keys.API_VERSION] = version.name
            prefs[Keys.DEMO_MODE] = demoMode
        }
    }

    suspend fun addController(label: String, apiKey: String, version: NetroApiVersion) {
        context.netroDataStore.edit { prefs ->
            val currentList = readControllers(prefs).toMutableList()
            val created = ControllerProfile(
                id = UUID.randomUUID().toString(),
                label = label.trim().ifBlank { "Controller ${currentList.size + 1}" },
                apiKey = apiKey.trim(),
                apiVersion = version
            )
            currentList.add(created)
            prefs[Keys.CONTROLLERS] = json.encodeToString(controllerListSerializer, currentList)
            prefs[Keys.ACTIVE_CONTROLLER_ID] = created.id
            prefs[Keys.DEMO_MODE] = false
        }
    }

    suspend fun selectController(controllerId: String) {
        context.netroDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_CONTROLLER_ID] = controllerId
            prefs[Keys.DEMO_MODE] = false
        }
    }

    suspend fun deleteController(controllerId: String) {
        context.netroDataStore.edit { prefs ->
            val currentList = readControllers(prefs).toMutableList()
            if (currentList.size <= 1) return@edit
            currentList.removeAll { it.id == controllerId }
            prefs[Keys.CONTROLLERS] = json.encodeToString(controllerListSerializer, currentList)
            if (prefs[Keys.ACTIVE_CONTROLLER_ID] == controllerId) {
                prefs[Keys.ACTIVE_CONTROLLER_ID] = currentList.first().id
            }
        }
    }

    suspend fun addWhisperer(label: String, apiKey: String, version: NetroApiVersion) {
        if (apiKey.isBlank()) return
        context.netroDataStore.edit { prefs ->
            val current = prefs[Keys.WHISPERERS]?.let {
                runCatching { json.decodeFromString(whispererListSerializer, it) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()
            current.add(
                WhispererProfile(
                    id = UUID.randomUUID().toString(),
                    label = label.trim().ifBlank { "Whisperer ${current.size + 1}" },
                    apiKey = apiKey.trim(),
                    apiVersion = version
                )
            )
            prefs[Keys.WHISPERERS] = json.encodeToString(whispererListSerializer, current)
        }
    }

    suspend fun deleteWhisperer(whispererId: String) {
        context.netroDataStore.edit { prefs ->
            val current = prefs[Keys.WHISPERERS]?.let {
                runCatching { json.decodeFromString(whispererListSerializer, it) }.getOrNull()
            }?.toMutableList() ?: return@edit
            current.removeAll { it.id == whispererId }
            prefs[Keys.WHISPERERS] = json.encodeToString(whispererListSerializer, current)
        }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.netroDataStore.edit { prefs -> prefs[Keys.DEMO_MODE] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.netroDataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setConfirmQuickRun(enabled: Boolean) {
        context.netroDataStore.edit { prefs -> prefs[Keys.CONFIRM_QUICK_RUN] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.netroDataStore.edit { prefs -> prefs[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setWeatherLocation(location: WeatherLocation) {
        context.netroDataStore.edit { prefs ->
            prefs[Keys.WEATHER_LOCATION] = json.encodeToString(WeatherLocation.serializer(), location)
        }
    }

    suspend fun setWaterCostPerKl(cost: Double) {
        context.netroDataStore.edit { prefs ->
            prefs[Keys.WATER_COST_PER_KL] = cost.coerceIn(0.0, 50.0)
        }
    }

    suspend fun setGeminiApiKey(key: String) {
        context.netroDataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY] = key.trim()
        }
    }

    suspend fun setWaHouseLastDigit(digit: Int?) {
        context.netroDataStore.edit { prefs ->
            if (digit == null || digit !in 0..9) {
                prefs.remove(Keys.WA_HOUSE_LAST_DIGIT)
            } else {
                prefs[Keys.WA_HOUSE_LAST_DIGIT] = digit
            }
        }
    }

    suspend fun markRainSynced(isoDate: String) {
        context.netroDataStore.edit { prefs ->
            prefs[Keys.LAST_RAIN_SYNCED_DATE] = isoDate
        }
    }

    suspend fun setZoneCustomization(
        ith: Int,
        customName: String,
        icon: ZoneIconType,
        flowRateLpm: Double?
    ) {
        context.netroDataStore.edit { prefs ->
            val names = prefs[Keys.CUSTOM_ZONE_NAMES]?.let {
                runCatching { json.decodeFromString(zoneNameMapSerializer, it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            val cleaned = customName.trim()
            if (cleaned.isEmpty()) names.remove(ith) else names[ith] = cleaned
            prefs[Keys.CUSTOM_ZONE_NAMES] = json.encodeToString(zoneNameMapSerializer, names)

            val icons = prefs[Keys.ZONE_ICONS]?.let {
                runCatching { json.decodeFromString(zoneIconMapSerializer, it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            icons[ith] = icon
            prefs[Keys.ZONE_ICONS] = json.encodeToString(zoneIconMapSerializer, icons)

            val flows = prefs[Keys.ZONE_FLOW_RATES]?.let {
                runCatching { json.decodeFromString(zoneFlowMapSerializer, it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            if (flowRateLpm == null || flowRateLpm <= 0.0) {
                flows.remove(ith)
            } else {
                flows[ith] = flowRateLpm.coerceIn(0.5, 200.0)
            }
            prefs[Keys.ZONE_FLOW_RATES] = json.encodeToString(zoneFlowMapSerializer, flows)
        }
    }

    suspend fun clearCustomZoneNames() {
        context.netroDataStore.edit { prefs ->
            prefs.remove(Keys.CUSTOM_ZONE_NAMES)
            prefs.remove(Keys.ZONE_ICONS)
            prefs.remove(Keys.ZONE_FLOW_RATES)
        }
    }

    suspend fun savePreset(preset: QuickPreset) {
        context.netroDataStore.edit { prefs ->
            val current = prefs[Keys.PRESETS]?.let {
                runCatching { json.decodeFromString(presetListSerializer, it) }.getOrNull()
            }?.toMutableList() ?: UserSettings.defaultPresets().toMutableList()

            val idx = current.indexOfFirst { it.id == preset.id }
            if (idx >= 0) current[idx] = preset else current.add(0, preset)
            prefs[Keys.PRESETS] = json.encodeToString(presetListSerializer, current)
        }
    }

    suspend fun deletePreset(presetId: String) {
        context.netroDataStore.edit { prefs ->
            val current = prefs[Keys.PRESETS]?.let {
                runCatching { json.decodeFromString(presetListSerializer, it) }.getOrNull()
            }?.toMutableList() ?: UserSettings.defaultPresets().toMutableList()

            current.removeAll { it.id == presetId }
            prefs[Keys.PRESETS] = json.encodeToString(presetListSerializer, current)
        }
    }

    private fun readControllers(prefs: Preferences): List<ControllerProfile> {
        val legacyKey = prefs[Keys.API_KEY] ?: BuildConfig.DEFAULT_NETRO_KEY
        val legacyVersion = NetroApiVersion.fromName(
            prefs[Keys.API_VERSION] ?: BuildConfig.DEFAULT_NETRO_API_VERSION
        )
        return prefs[Keys.CONTROLLERS]?.let { raw ->
            runCatching { json.decodeFromString(controllerListSerializer, raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: listOf(
            ControllerProfile(
                id = "default_controller",
                label = "Netro Sprite",
                apiKey = legacyKey,
                apiVersion = legacyVersion
            )
        )
    }
}
