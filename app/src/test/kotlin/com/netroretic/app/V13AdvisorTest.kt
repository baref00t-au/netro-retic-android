package com.netroretic.app

import com.netroretic.app.data.advisor.HeatTier
import com.netroretic.app.data.advisor.WateringAdvisorEngine
import com.netroretic.app.data.model.NetroMoisture
import com.netroretic.app.data.model.NetroSchedule
import com.netroretic.app.data.model.NetroZone
import com.netroretic.app.data.model.QuickPreset
import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.data.model.WeatherLocation
import com.netroretic.app.data.model.ZoneIconType
import com.netroretic.app.data.weather.DailyForecast
import com.netroretic.app.data.weather.OpenMeteoClient
import com.netroretic.app.ui.util.WateringAnalyticsCalculator
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class V13AdvisorTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun advisor_heatwaveBoostsDryZonesAndComputesPreSunriseWindow() {
        val zones = listOf(
            NetroZone("Zone 1", 1, true, "ASSISTANT"),
            NetroZone("Zone 2", 2, true, "ASSISTANT")
        )
        val forecast = listOf(
            DailyForecast("2026-12-06", WeatherCondition.CLEAR, "Clear sky", 38.0, 22.0, 0.0, 0, 24.0, 7.2, "05:05"),
            DailyForecast("2026-12-07", WeatherCondition.CLEAR, "Clear sky", 37.0, 21.0, 0.0, 5, 20.0, 6.8, "05:05"),
            DailyForecast("2026-12-08", WeatherCondition.CLEAR, "Clear sky", 35.0, 20.0, 0.0, 5, 18.0, 6.5, "05:05")
        )
        val moistures = mapOf(
            1 to NetroMoisture("m1", 1, "2026-12-06", 18),
            2 to NetroMoisture("m2", 2, "2026-12-06", 75)
        )

        val plan = WateringAdvisorEngine.generatePlan(
            locationName = "Perth, WA",
            forecast = forecast,
            zones = zones,
            latestMoistureByZone = moistures,
            zoneNameResolver = { ith, _ -> if (ith == 1) "Front Lawn" else "Trees" },
            zoneIconResolver = { ith -> if (ith == 1) ZoneIconType.LAWN else ZoneIconType.TREES },
            waHouseLastDigit = 4, // Sunday & Wednesday
            today = LocalDate.of(2026, 12, 6) // Sunday
        )

        assertEquals(HeatTier.EXTREME, plan.heatTier)
        assertNull(plan.suggestedRainDelayDays)
        assertEquals("04:40 – 05:50", plan.bestWindowLabel)
        assertEquals(true, plan.isTodayRosteredDay)
        assertEquals(listOf(DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY), plan.rosteredDays)

        val lawn = plan.zoneAdvice.first { it.zoneIth == 1 }
        val trees = plan.zoneAdvice.first { it.zoneIth == 2 }
        assertTrue(lawn.needsWaterToday)
        assertTrue(lawn.recommendedMinutes > trees.recommendedMinutes)
        assertEquals(2, lawn.recommendedRunsPerWeek) // WA roster cap
    }

    @Test
    fun advisor_heavyRainSuggestsRainDelayAndSkipsWatering() {
        val zones = listOf(NetroZone("Zone 1", 1, true, "ASSISTANT"))
        val forecast = listOf(
            DailyForecast("2026-12-06", WeatherCondition.RAIN, "Rain", 22.0, 14.0, 11.0, 90, 28.0, 2.1, "05:30"),
            DailyForecast("2026-12-07", WeatherCondition.RAIN, "Rain showers", 21.0, 13.0, 4.0, 75, 22.0, 2.3, "05:30")
        )
        val moistures = mapOf(1 to NetroMoisture("m1", 1, "2026-12-06", 45))

        val plan = WateringAdvisorEngine.generatePlan(
            locationName = "Perth, WA",
            forecast = forecast,
            zones = zones,
            latestMoistureByZone = moistures,
            zoneNameResolver = { _, name -> name },
            zoneIconResolver = { ZoneIconType.LAWN }
        )

        assertEquals(HeatTier.RAINY, plan.heatTier)
        assertNotNull(plan.suggestedRainDelayDays)
        assertEquals(2, plan.suggestedRainDelayDays)
        assertTrue(plan.zonesNeedingWaterToday.isEmpty())
    }

    @Test
    fun openMeteo_sevenDayForecastParsesEt0AndSunrise() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "daily": {
                    "time": ["2026-12-06", "2026-12-07"],
                    "weather_code": [0, 61],
                    "temperature_2m_max": [34.5, 24.0],
                    "temperature_2m_min": [18.2, 15.0],
                    "precipitation_sum": [0.0, 6.2],
                    "precipitation_probability_max": [5, 85],
                    "wind_speed_10m_max": [26.0, 35.0],
                    "et0_fao_evapotranspiration": [6.4, 2.9],
                    "sunrise": ["2026-12-06T05:04", "2026-12-07T05:04"]
                  }
                }
                """.trimIndent()
            )
        )

        val client = OpenMeteoClient(forecastBaseUrl = server.url("/forecast").toString())
        val days = client.fetchSevenDayForecast(WeatherLocation("Perth, WA", -31.95, 115.86))
        assertEquals(2, days.size)
        assertEquals(6.4, days[0].et0Mm, 0.01)
        assertEquals("05:04", days[0].sunriseLocalTime)
        assertEquals(WeatherCondition.RAIN, days[1].condition)
        assertEquals(85, days[1].rainProbabilityPct)
    }

    @Test
    fun analyticsAndPerZonePresets_calculateLitresCostAndTotalMinutes() {
        val today = LocalDate.of(2026, 12, 6)
        val schedules = listOf(
            NetroSchedule(
                id = "1", zone = 1,
                startTime = "2026-12-06T05:00:00", endTime = "2026-12-06T05:10:00",
                localDate = "2026-12-06", localStartTime = "13:00:00", localEndTime = "13:10:00",
                source = "FIX", status = "EXECUTED"
            ),
            NetroSchedule(
                id = "2", zone = 2,
                startTime = "2026-12-06T05:10:00", endTime = "2026-12-06T05:30:00",
                localDate = "2026-12-06", localStartTime = "13:10:00", localEndTime = "13:30:00",
                source = "MANUAL", status = "EXECUTED"
            )
        )

        val stats = WateringAnalyticsCalculator.compute(
            schedules = schedules,
            windowDays = 7,
            flowRateByZoneLpm = mapOf(1 to 15.0, 2 to 10.0),
            waterCostPerKl = 3.00,
            today = today
        )
        // Zone 1: 10m * 15 L/m = 150 L; Zone 2: 20m * 10 L/m = 200 L -> 350 L -> 0.35 kL * $3 = $1.05
        assertEquals(350.0, stats.totalLitres, 0.01)
        assertEquals(1.05, stats.estimatedCost, 0.01)

        val preset = QuickPreset(
            id = "p1",
            name = "Custom",
            zoneIds = listOf(1, 2, 3),
            durationMinutes = 10,
            zoneDurations = mapOf(1 to 12, 2 to 6, 3 to 15)
        )
        assertTrue(preset.hasPerZoneDurations)
        assertEquals(33, preset.totalMinutes)
        assertEquals(6, preset.durationFor(2))
    }
}
