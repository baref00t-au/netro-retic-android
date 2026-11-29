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
import com.netroretic.app.data.prefs.UserSettings
import java.time.LocalDate
import kotlinx.coroutines.async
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

        val infoRes = infoDeferred.await()
        val device = infoRes.data?.device
            ?: throw NetroException("Netro API returned no device details.")

        val schedulesResult = schedulesDeferred.await()
        val moisturesResult = moisturesDeferred.await()

        val schedulesRes = schedulesResult.getOrNull()
        val moisturesRes = moisturesResult.getOrNull()

        val latestMeta = listOfNotNull(infoRes.meta, schedulesRes?.meta, moisturesRes?.meta)
            .minByOrNull { it.tokenRemaining }

        ControllerSnapshot(
            device = device,
            schedules = schedulesRes?.data?.schedules.orEmpty(),
            moistures = moisturesRes?.data?.moistures.orEmpty(),
            meta = latestMeta,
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
