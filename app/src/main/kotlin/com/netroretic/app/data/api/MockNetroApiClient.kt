package com.netroretic.app.data.api

import com.netroretic.app.data.model.EmptyData
import com.netroretic.app.data.model.InfoData
import com.netroretic.app.data.model.MoisturesData
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.NetroDevice
import com.netroretic.app.data.model.NetroMeta
import com.netroretic.app.data.model.NetroMoisture
import com.netroretic.app.data.model.NetroResponse
import com.netroretic.app.data.model.NetroSchedule
import com.netroretic.app.data.model.NetroZone
import com.netroretic.app.data.model.SchedulesData
import com.netroretic.app.data.model.SensorDataPayload
import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.data.model.WhispererReading
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * Interactive offline Demo Mode controller so users can test every control
 * without triggering real solenoid valves.
 */
class MockNetroApiClient : NetroApi {

    private val isoDateTime = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")

    private var status: String = "ONLINE"
    private var tokensRemaining: Int = 1984
    private var activeManualSchedules: MutableList<NetroSchedule> = mutableListOf()
    private var rainDelayUntil: LocalDate? = null
    private val moistureOverrides: MutableMap<Int, Int> = mutableMapOf(
        1 to 62,
        2 to 48,
        3 to 24,
        4 to 71,
        5 to 35,
        6 to 56
    )

    private val mockZones = listOf(
        NetroZone("Zone 1", 1, true, "ASSISTANT"),
        NetroZone("Zone 2", 2, true, "ASSISTANT"),
        NetroZone("Zone 3", 3, true, "SMART"),
        NetroZone("Zone 4", 4, true, "ASSISTANT"),
        NetroZone("Zone 5", 5, true, "SMART"),
        NetroZone("Zone 6", 6, true, "TIMER")
    )

    private fun nextMeta(): NetroMeta {
        tokensRemaining = (tokensRemaining - 1).coerceAtLeast(0)
        val nowUtc = LocalDateTime.now(ZoneOffset.UTC)
        return NetroMeta(
            time = nowUtc.format(isoDateTime),
            tid = "demo_${System.currentTimeMillis()}",
            version = "2.0",
            tokenLimit = 2000,
            tokenRemaining = tokensRemaining,
            lastActive = nowUtc.format(isoDateTime),
            tokenReset = nowUtc.toLocalDate().plusDays(1).atStartOfDay().format(isoDateTime)
        )
    }

    private fun refreshActiveState() {
        val nowUtc = LocalDateTime.now(ZoneOffset.UTC)
        var anyExecuting = false
        activeManualSchedules = activeManualSchedules.map { sch ->
            val start = runCatching { LocalDateTime.parse(sch.startTime, isoDateTime) }.getOrNull()
            val end = runCatching { LocalDateTime.parse(sch.endTime, isoDateTime) }.getOrNull()
            when {
                start != null && end != null && nowUtc.isAfter(end) -> sch.copy(status = "EXECUTED")
                start != null && end != null && !nowUtc.isBefore(start) -> {
                    anyExecuting = true
                    sch.copy(status = "EXECUTING")
                }
                else -> sch
            }
        }.toMutableList()

        if (anyExecuting && status != "STANDBY") {
            status = "WATERING"
        } else if (status == "WATERING" && !anyExecuting) {
            status = "ONLINE"
        }
    }

    override suspend fun getInfo(key: String, version: NetroApiVersion): NetroResponse<InfoData> {
        delay(180)
        refreshActiveState()
        val nowUtc = LocalDateTime.now(ZoneOffset.UTC).format(isoDateTime)
        return NetroResponse(
            status = "OK",
            meta = nextMeta(),
            data = InfoData(
                device = NetroDevice(
                    name = "Sprite (Demo)",
                    serial = "DEMO-SPRITE-01",
                    zoneNum = mockZones.size,
                    status = status,
                    version = "3.0",
                    swVersion = "3.2.3",
                    lastActive = nowUtc,
                    zones = mockZones
                )
            )
        )
    }

    override suspend fun getSchedules(
        key: String,
        version: NetroApiVersion,
        startDate: String?,
        endDate: String?
    ): NetroResponse<SchedulesData> {
        delay(160)
        refreshActiveState()
        val today = LocalDate.now()
        val localZone = ZoneId.systemDefault()
        val generated = mutableListOf<NetroSchedule>()

        for (dayOffset in -3L..6L) {
            val date = today.plusDays(dayOffset)
            if (rainDelayUntil != null && !date.isBefore(today) && date.isBefore(rainDelayUntil)) {
                continue
            }
            val zoneSet = if ((date.dayOfMonth % 2) == 1) listOf(1, 3, 5) else listOf(2, 4, 6)
            zoneSet.forEachIndexed { idx, z ->
                val localStart = date.atTime(22, idx * 10)
                val localEnd = localStart.plusMinutes(10)
                val utcStart = localStart.atZone(localZone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
                val utcEnd = localEnd.atZone(localZone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
                val schStatus = if (dayOffset < 0) "EXECUTED" else "VALID"
                generated += NetroSchedule(
                    id = "demo_${date}_$z",
                    zone = z,
                    startTime = utcStart.format(isoDateTime),
                    endTime = utcEnd.format(isoDateTime),
                    localDate = date.toString(),
                    localStartTime = localStart.format(timeFmt),
                    localEndTime = localEnd.format(timeFmt),
                    source = if (z in listOf(3, 5)) "SMART" else "FIX",
                    status = schStatus
                )
            }
        }

        val combined = (activeManualSchedules + generated)
            .sortedWith(compareByDescending<NetroSchedule> { it.localDate }.thenByDescending { it.localStartTime })
        return NetroResponse(
            status = "OK",
            meta = nextMeta(),
            data = SchedulesData(schedules = combined)
        )
    }

    override suspend fun getMoistures(
        key: String,
        version: NetroApiVersion,
        startDate: String?,
        endDate: String?
    ): NetroResponse<MoisturesData> {
        delay(140)
        val today = LocalDate.now()
        val items = mutableListOf<NetroMoisture>()
        for (daysBack in 0L..6L) {
            val date = today.minusDays(daysBack)
            mockZones.forEach { zone ->
                val base = moistureOverrides[zone.ith] ?: 50
                val delta = ((daysBack * 5 + zone.ith * 3) % 21) - 10
                val value = if (daysBack == 0L) base else (base + delta.toInt()).coerceIn(8, 98)
                items += NetroMoisture(
                    id = "m_${date}_${zone.ith}",
                    zone = zone.ith,
                    date = date.toString(),
                    moisture = value
                )
            }
        }
        return NetroResponse(
            status = "OK",
            meta = nextMeta(),
            data = MoisturesData(moistures = items)
        )
    }

    override suspend fun getSensorData(
        key: String,
        version: NetroApiVersion,
        startDate: String?,
        endDate: String?
    ): NetroResponse<SensorDataPayload> {
        delay(120)
        val nowLocal = LocalDateTime.now()
        val nowUtc = LocalDateTime.now(ZoneOffset.UTC)
        return NetroResponse(
            status = "OK",
            meta = nextMeta(),
            data = SensorDataPayload(
                sensorData = listOf(
                    WhispererReading(
                        id = "demo_sensor_1",
                        time = nowUtc.format(isoDateTime),
                        localDate = nowLocal.toLocalDate().toString(),
                        localTime = nowLocal.format(timeFmt),
                        moisture = 58,
                        sunlight = 44.2,
                        celsius = 23.5,
                        fahrenheit = 74.3,
                        batteryLevel = 92
                    )
                )
            )
        )
    }

    override suspend fun startWatering(
        key: String,
        version: NetroApiVersion,
        zones: List<Int>,
        durationMinutes: Int,
        delayMinutes: Int
    ): NetroResponse<EmptyData> {
        delay(200)
        val targetZones = if (zones.isEmpty()) mockZones.map { it.ith } else zones
        val localZone = ZoneId.systemDefault()
        var cursorLocal = LocalDateTime.now().plusMinutes(delayMinutes.toLong())

        targetZones.forEachIndexed { idx, z ->
            val endLocal = cursorLocal.plusMinutes(durationMinutes.toLong())
            val utcStart = cursorLocal.atZone(localZone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
            val utcEnd = endLocal.atZone(localZone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
            activeManualSchedules.add(
                0,
                NetroSchedule(
                    id = "manual_${System.currentTimeMillis()}_$idx",
                    zone = z,
                    startTime = utcStart.format(isoDateTime),
                    endTime = utcEnd.format(isoDateTime),
                    localDate = cursorLocal.toLocalDate().toString(),
                    localStartTime = cursorLocal.format(timeFmt),
                    localEndTime = endLocal.format(timeFmt),
                    source = "MANUAL",
                    status = if (delayMinutes == 0 && idx == 0) "EXECUTING" else "VALID"
                )
            )
            cursorLocal = endLocal
        }
        if (delayMinutes == 0) status = "WATERING"
        return NetroResponse(status = "OK", meta = nextMeta(), data = EmptyData())
    }

    override suspend fun stopWatering(key: String, version: NetroApiVersion): NetroResponse<EmptyData> {
        delay(180)
        activeManualSchedules = activeManualSchedules
            .filterNot { it.isExecuting || it.isUpcoming }
            .toMutableList()
        if (status == "WATERING") status = "ONLINE"
        return NetroResponse(status = "OK", meta = nextMeta(), data = EmptyData())
    }

    override suspend fun noWater(key: String, version: NetroApiVersion, days: Int): NetroResponse<EmptyData> {
        delay(180)
        rainDelayUntil = LocalDate.now().plusDays(days.toLong())
        return NetroResponse(status = "OK", meta = nextMeta(), data = EmptyData())
    }

    override suspend fun setStatus(
        key: String,
        version: NetroApiVersion,
        enabled: Boolean
    ): NetroResponse<EmptyData> {
        delay(180)
        status = if (enabled) "ONLINE" else "STANDBY"
        if (!enabled) {
            activeManualSchedules = activeManualSchedules.filterNot { it.isExecuting }.toMutableList()
        }
        return NetroResponse(status = "OK", meta = nextMeta(), data = EmptyData())
    }

    override suspend fun setMoisture(
        key: String,
        version: NetroApiVersion,
        moisture: Int,
        zones: List<Int>
    ): NetroResponse<EmptyData> {
        delay(160)
        val targets = if (zones.isEmpty()) mockZones.map { it.ith } else zones
        targets.forEach { moistureOverrides[it] = moisture.coerceIn(0, 100) }
        return NetroResponse(status = "OK", meta = nextMeta(), data = EmptyData())
    }

    override suspend fun reportWeather(
        key: String,
        version: NetroApiVersion,
        date: String,
        condition: WeatherCondition,
        rainMm: Double?,
        tempMaxC: Double?,
        tempMinC: Double?
    ): NetroResponse<EmptyData> {
        delay(160)
        if (condition == WeatherCondition.RAIN && (rainMm ?: 0.0) > 2.0) {
            mockZones.forEach { z ->
                val curr = moistureOverrides[z.ith] ?: 50
                moistureOverrides[z.ith] = (curr + 25).coerceAtMost(100)
            }
        }
        return NetroResponse(status = "OK", meta = nextMeta(), data = EmptyData())
    }
}
