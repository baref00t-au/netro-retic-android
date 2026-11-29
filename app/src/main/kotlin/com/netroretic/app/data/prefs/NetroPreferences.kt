package com.netroretic.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.netroretic.app.BuildConfig
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.QuickPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.netroDataStore: DataStore<Preferences> by preferencesDataStore(name = "netro_retic_prefs")

data class UserSettings(
    val apiKey: String = BuildConfig.DEFAULT_NETRO_KEY,
    val apiVersion: NetroApiVersion = NetroApiVersion.fromName(BuildConfig.DEFAULT_NETRO_API_VERSION),
    val demoMode: Boolean = BuildConfig.DEFAULT_NETRO_KEY.isBlank(),
    val customZoneNames: Map<Int, String> = emptyMap(),
    val presets: List<QuickPreset> = defaultPresets()
) {
    fun displayZoneName(ith: Int, fallback: String): String {
        val custom = customZoneNames[ith]?.trim()
        return if (!custom.isNullOrEmpty()) custom else fallback.ifBlank { "Zone $ith" }
    }

    companion object {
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
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    private object Keys {
        val API_KEY = stringPreferencesKey("api_key")
        val API_VERSION = stringPreferencesKey("api_version")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val CUSTOM_ZONE_NAMES = stringPreferencesKey("custom_zone_names_json")
        val PRESETS = stringPreferencesKey("presets_json")
    }

    private val zoneMapSerializer = MapSerializer(Int.serializer(), String.serializer())
    private val presetListSerializer = ListSerializer(QuickPreset.serializer())

    val settingsFlow: Flow<UserSettings> = context.netroDataStore.data.map { prefs ->
        val apiKey = prefs[Keys.API_KEY] ?: BuildConfig.DEFAULT_NETRO_KEY
        val apiVersion = NetroApiVersion.fromName(
            prefs[Keys.API_VERSION] ?: BuildConfig.DEFAULT_NETRO_API_VERSION
        )
        val demoMode = prefs[Keys.DEMO_MODE] ?: apiKey.isBlank()

        val zoneNames = prefs[Keys.CUSTOM_ZONE_NAMES]?.let { raw ->
            runCatching { json.decodeFromString(zoneMapSerializer, raw) }.getOrNull()
        } ?: emptyMap()

        val presets = prefs[Keys.PRESETS]?.let { raw ->
            runCatching { json.decodeFromString(presetListSerializer, raw) }.getOrNull()
        } ?: UserSettings.defaultPresets()

        UserSettings(
            apiKey = apiKey,
            apiVersion = apiVersion,
            demoMode = demoMode,
            customZoneNames = zoneNames,
            presets = presets
        )
    }

    suspend fun saveCredentials(apiKey: String, version: NetroApiVersion, demoMode: Boolean) {
        context.netroDataStore.edit { prefs ->
            prefs[Keys.API_KEY] = apiKey.trim()
            prefs[Keys.API_VERSION] = version.name
            prefs[Keys.DEMO_MODE] = demoMode
        }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.netroDataStore.edit { prefs ->
            prefs[Keys.DEMO_MODE] = enabled
        }
    }

    suspend fun setCustomZoneName(ith: Int, customName: String) {
        context.netroDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_ZONE_NAMES]?.let {
                runCatching { json.decodeFromString(zoneMapSerializer, it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()

            val cleaned = customName.trim()
            if (cleaned.isEmpty()) {
                current.remove(ith)
            } else {
                current[ith] = cleaned
            }
            prefs[Keys.CUSTOM_ZONE_NAMES] = json.encodeToString(zoneMapSerializer, current)
        }
    }

    suspend fun clearCustomZoneNames() {
        context.netroDataStore.edit { prefs ->
            prefs.remove(Keys.CUSTOM_ZONE_NAMES)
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
}
