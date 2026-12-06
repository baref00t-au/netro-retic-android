package com.netroretic.app.data.repository

import com.netroretic.app.data.api.MockNetroApiClient
import com.netroretic.app.data.api.NetroApi
import com.netroretic.app.data.api.NetroApiClient
import com.netroretic.app.data.model.ControllerSnapshot
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.NetroDevice
import com.netroretic.app.data.model.NetroException
import com.netroretic.app.data.model.NetroMeta
import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.data.model.WhispererProfile
import com.netroretic.app.data.model.WhispererSnapshot
import com.netroretic.app.data.prefs.UserSettings
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class NetroRepository(
    private val liveApi: NetroApi = NetroApiClient(),
    private val demoApi: NetroApi = MockNetroApiClient()
) {
    private fun apiFor(demoMode: Boolean): NetroApi = if (demoMode) demoApi else liveApi

    private fun requireKey(settings: UserSettings): String {
        if (settings.demoMode) return "DEMO"
        val key = settings.apiKey.trim()
        if (key.isEmpty()) {
            throw NetroException("No Netro API key or serial number configured. Open Settings to connect your Sprite.")
        }
        return key
    }

    suspend fun fetchSnapshot(settings: UserSettings): ControllerSnapshot = coroutineScope {
        val key = requireKey(settings)
        val api = apiFor(settings.demoMode)
        val version = settings.apiVersion

        val today = LocalDate.now()
        val scheduleStart = today.minusDays(14).toString()
        val scheduleEnd = today.plusDays(30).toString()
        val moistureStart = today.minusDays(7).toString()
        val moistureEnd = today.toString()

        val infoDeferred = async { api.getInfo(key, version) }
        val schedulesDeferred = async {
            runCatching { api.getSchedules(key, version, scheduleStart, scheduleEnd) }
        }
        val moisturesDeferred = async {
            runCatching { api.getMoistures(key, version, moistureStart, moistureEnd) }
        }

        val whispererTargets = if (settings.demoMode && settings.whisperers.isEmpty()) {
            listOf(WhispererProfile("demo_whisperer", "Front Lawn Sensor (Demo)", "DEMO", NetroApiVersion.V2))
        } else {
            settings.whisperers
        }

        val whispererDeferreds = whispererTargets.map { sensor ->
            async {
                runCatching {
                    val res = api.getSensorData(
                        key = if (settings.demoMode) "DEMO" else sensor.apiKey,
                        version = sensor.apiVersion,
                        startDate = today.minusDays(2).toString(),
                        endDate = today.toString()
                    )
                    val latest = res.data?.sensorData
                        ?.sortedWith(compareByDescending<com.netroretic.app.data.model.WhispererReading> { it.localDate }.thenByDescending { it.localTime })
                        ?.firstOrNull()
                    WhispererSnapshot(
                        profileId = sensor.id,
                        label = sensor.label,
                        latest = latest
                    )
                }.getOrElse { err ->
                    WhispererSnapshot(
                        profileId = sensor.id,
                        label = sensor.label,
                        error = err.message ?: "Unable to read sensor"
                    )
                }
            }
        }

        val infoRes = infoDeferred.await()
        val device = infoRes.data?.device
            ?: throw NetroException("Netro API returned no device details.")

        val schedulesResult = schedulesDeferred.await()
        val moisturesResult = moisturesDeferred.await()
        val whispererSnapshots = whispererDeferreds.awaitAll()

        val schedulesRes = schedulesResult.getOrNull()
        val moisturesRes = moisturesResult.getOrNull()

        val latestMeta = listOfNotNull(infoRes.meta, schedulesRes?.meta, moisturesRes?.meta)
            .minByOrNull { it.tokenRemaining }

        ControllerSnapshot(
            device = device,
            schedules = schedulesRes?.data?.schedules.orEmpty(),
            moistures = moisturesRes?.data?.moistures.orEmpty(),
            meta = latestMeta,
            whisperers = whispererSnapshots,
            schedulesError = schedulesResult.exceptionOrNull()?.message,
            moisturesError = moisturesResult.exceptionOrNull()?.message
        )
    }

    suspend fun testConnection(key: String, version: NetroApiVersion): Pair<NetroDevice, NetroMeta?> {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            throw NetroException("Please enter your Netro API key or serial number.")
        }
        val res = liveApi.getInfo(trimmed, version)
        val device = res.data?.device ?: throw NetroException("No controller found for this key.")
        return device to res.meta
    }

    suspend fun startWatering(
        settings: UserSettings,
        zones: List<Int>,
        durationMinutes: Int,
        delayMinutes: Int = 0
    ): NetroMeta? {
        val key = requireKey(settings)
        return apiFor(settings.demoMode)
            .startWatering(key, settings.apiVersion, zones, durationMinutes, delayMinutes)
            .meta
    }

    /**
     * Runs a sequential per-zone plan where each zone can have its own duration.
     * Uses a single API call if all durations match; otherwise chains delay offsets.
     */
    suspend fun startPerZoneWatering(
        settings: UserSettings,
        zoneDurationsOrdered: List<Pair<Int, Int>>,
        initialDelayMinutes: Int = 0
    ): NetroMeta? {
        if (zoneDurationsOrdered.isEmpty()) return null
        val key = requireKey(settings)
        val api = apiFor(settings.demoMode)
        val distinctDurations = zoneDurationsOrdered.map { it.second }.distinct()
        if (distinctDurations.size == 1) {
            return api.startWatering(
                key = key,
                version = settings.apiVersion,
                zones = zoneDurationsOrdered.map { it.first },
                durationMinutes = distinctDurations.first(),
                delayMinutes = initialDelayMinutes
            ).meta
        }

        var cumulativeDelay = initialDelayMinutes
        var lastMeta: NetroMeta? = null
        zoneDurationsOrdered.forEach { (zoneIth, mins) ->
            val res = api.startWatering(
                key = key,
                version = settings.apiVersion,
                zones = listOf(zoneIth),
                durationMinutes = mins,
                delayMinutes = cumulativeDelay
            )
            lastMeta = res.meta
            cumulativeDelay += mins
        }
        return lastMeta
    }

    suspend fun stopWatering(settings: UserSettings): NetroMeta? {
        val key = requireKey(settings)
        return apiFor(settings.demoMode)
            .stopWatering(key, settings.apiVersion)
            .meta
    }

    suspend fun setRainDelay(settings: UserSettings, days: Int): NetroMeta? {
        val key = requireKey(settings)
        return apiFor(settings.demoMode)
            .noWater(key, settings.apiVersion, days)
            .meta
    }

    suspend fun setControllerEnabled(settings: UserSettings, enabled: Boolean): NetroMeta? {
        val key = requireKey(settings)
        return apiFor(settings.demoMode)
            .setStatus(key, settings.apiVersion, enabled)
            .meta
    }

    suspend fun setZoneMoisture(
        settings: UserSettings,
        moisture: Int,
        zones: List<Int>
    ): NetroMeta? {
        val key = requireKey(settings)
        return apiFor(settings.demoMode)
            .setMoisture(key, settings.apiVersion, moisture, zones)
            .meta
    }

    suspend fun reportWeather(
        settings: UserSettings,
        date: String,
        condition: WeatherCondition,
        rainMm: Double?,
        tempMaxC: Double?,
        tempMinC: Double?
    ): NetroMeta? {
        val key = requireKey(settings)
        return apiFor(settings.demoMode)
            .reportWeather(key, settings.apiVersion, date, condition, rainMm, tempMaxC, tempMinC)
            .meta
    }
}
