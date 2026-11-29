package com.netroretic.app

import com.netroretic.app.data.api.NetroApiClient
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.NetroSchedule
import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.data.model.WeatherLocation
import com.netroretic.app.data.weather.OpenMeteoClient
import com.netroretic.app.ui.util.WateringAnalyticsCalculator
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class V12FeaturesTest {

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
    fun getSensorData_parsesWhispererPayload() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "status": "OK",
                  "data": {
                    "sensor_data": [
                      {
                        "id": 84933685,
                        "time": "2026-11-29T07:00:00",
                        "local_date": "2026-11-29",
                        "local_time": "15:00:00",
                        "moisture": 64,
                        "sunlight": 82.5,
                        "celsius": 26.4,
                        "fahrenheit": 79.5,
                        "battery_level": 91
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val client = NetroApiClient(baseUrlOverride = server.url("/npa/v2/").toString())
        val response = client.getSensorData("sensor-key", NetroApiVersion.V2, "2026-11-28", "2026-11-29")
        assertTrue(response.isOk)
        val reading = response.data!!.sensorData.first()
        assertEquals("84933685", reading.id)
        assertEquals(64, reading.moisture)
        assertEquals(26.4, reading.celsius, 0.01)
        assertEquals(91, reading.batteryLevel)
    }

    @Test
    fun openMeteo_parsesDailyForecastAndGeocode() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "daily": {
                    "time": ["2026-11-29"],
                    "weather_code": [61],
                    "temperature_2m_max": [24.6],
                    "temperature_2m_min": [14.2],
                    "precipitation_sum": [8.4],
                    "wind_speed_10m_max": [22.0]
                  }
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "results": [
                    {
                      "name": "Subiaco",
                      "admin1": "Western Australia",
                      "country_code": "AU",
                      "latitude": -31.9465,
                      "longitude": 115.8266
                    }
                  ]
                }
                """.trimIndent()
            )
        )

        val weatherClient = OpenMeteoClient(
            forecastBaseUrl = server.url("/forecast").toString(),
            geocodeBaseUrl = server.url("/search").toString()
        )
        val summary = weatherClient.fetchTodayWeather(WeatherLocation("Perth, WA", -31.95, 115.86))
        assertEquals(WeatherCondition.RAIN, summary.condition)
        assertEquals(8.4, summary.rainMm, 0.01)
        assertEquals(24.6, summary.tempMaxC, 0.01)

        val places = weatherClient.searchLocations("Subiaco")
        assertEquals(1, places.size)
        assertEquals("Subiaco, Western Australia, AU", places.first().name)
    }

    @Test
    fun wateringAnalytics_aggregatesManualAndScheduledPerZone() {
        val today = LocalDate.of(2026, 11, 29)
        val schedules = listOf(
            NetroSchedule(
                id = "1", zone = 1,
                startTime = "2026-11-29T05:00:00", endTime = "2026-11-29T05:10:00",
                localDate = "2026-11-29", localStartTime = "13:00:00", localEndTime = "13:10:00",
                source = "MANUAL", status = "EXECUTED"
            ),
            NetroSchedule(
                id = "2", zone = 1,
                startTime = "2026-11-27T14:00:00", endTime = "2026-11-27T14:15:00",
                localDate = "2026-11-27", localStartTime = "22:00:00", localEndTime = "22:15:00",
                source = "FIX", status = "EXECUTED"
            ),
            NetroSchedule(
                id = "3", zone = 2,
                startTime = "2026-11-26T14:00:00", endTime = "2026-11-26T14:10:00",
                localDate = "2026-11-26", localStartTime = "22:00:00", localEndTime = "22:10:00",
                source = "SMART", status = "EXECUTED"
            ),
            // Outside 7-day window
            NetroSchedule(
                id = "4", zone = 3,
                startTime = "2026-11-18T14:00:00", endTime = "2026-11-18T14:20:00",
                localDate = "2026-11-18", localStartTime = "22:00:00", localEndTime = "22:20:00",
                source = "FIX", status = "EXECUTED"
            ),
            // Future VALID schedule should not count in executed runtime
            NetroSchedule(
                id = "5", zone = 1,
                startTime = "2026-11-30T14:00:00", endTime = "2026-11-30T14:10:00",
                localDate = "2026-11-30", localStartTime = "22:00:00", localEndTime = "22:10:00",
                source = "FIX", status = "VALID"
            )
        )

        val stats7d = WateringAnalyticsCalculator.compute(schedules, windowDays = 7, today = today)
        assertEquals(35L, stats7d.totalMinutes)
        assertEquals(3, stats7d.totalRuns)
        assertEquals(10L, stats7d.manualMinutes)
        assertEquals(25L, stats7d.scheduledMinutes)
        assertEquals(2, stats7d.perZone.size)
        assertEquals(1, stats7d.perZone[0].zoneIth)
        assertEquals(25L, stats7d.perZone[0].totalMinutes)

        val stats14d = WateringAnalyticsCalculator.compute(schedules, windowDays = 14, today = today)
        assertEquals(55L, stats14d.totalMinutes)
        assertEquals(4, stats14d.totalRuns)
    }
}
