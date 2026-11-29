package com.netroretic.app

import com.netroretic.app.data.api.NetroApiClient
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.NetroException
import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.ui.util.NetroTimeUtils
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NetroApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: NetroApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = NetroApiClient(baseUrlOverride = server.url("/npa/v2/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun getInfo_parsesRealSpritePayload() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "status": "OK",
                  "meta": {
                    "time": "2026-11-29T05:41:29",
                    "tid": "1795930889_cyYF",
                    "version": "1.0",
                    "token_limit": 2000,
                    "token_remaining": 1999,
                    "last_active": "2026-11-29T05:41:29",
                    "token_reset": "2026-11-30T00:00:00"
                  },
                  "data": {
                    "device": {
                      "name": "sprite",
                      "serial": "testserial",
                      "zone_num": 6,
                      "status": "WATERING",
                      "version": "3.0",
                      "sw_version": "3.2.3",
                      "last_active": "2026-11-29T05:38:41",
                      "zones": [
                        {"name": "Zone 1", "ith": 1, "enabled": true, "smart": "ASSISTANT"},
                        {"name": "Zone 2", "ith": 2, "enabled": true, "smart": "SMART"}
                      ]
                    }
                  }
                }
                """.trimIndent()
            )
        )

        val response = client.getInfo("test-key", NetroApiVersion.V2)
        assertTrue(response.isOk)
        val device = response.data!!.device!!
        assertEquals("sprite", device.name)
        assertTrue(device.isWatering)
        assertEquals(6, device.zoneNum)
        assertEquals(2, device.zones.size)
        assertEquals(1999, response.meta?.tokenRemaining)
    }

    @Test
    fun getSchedules_parsesBothNumericAndStringIds() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "status": "OK",
                  "data": {
                    "schedules": [
                      {
                        "id": 585503659,
                        "zone": 1,
                        "start_time": "2026-11-29T05:38:36",
                        "end_time": "2026-11-29T05:43:36",
                        "local_date": "2026-11-29",
                        "local_start_time": "13:38:36",
                        "local_end_time": "13:43:36",
                        "source": "MANUAL",
                        "status": "EXECUTING"
                      },
                      {
                        "id": "60b8d2348f1b123456789abc",
                        "zone": 3,
                        "start_time": "2026-11-29T14:10:00",
                        "end_time": "2026-11-29T14:20:00",
                        "local_date": "2026-11-29",
                        "local_start_time": "22:10:00",
                        "local_end_time": "22:20:00",
                        "source": "FIX",
                        "status": "VALID"
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val response = client.getSchedules("test-key", NetroApiVersion.V2)
        val list = response.data!!.schedules
        assertEquals(2, list.size)
        assertEquals("585503659", list[0].id)
        assertTrue(list[0].isExecuting)
        assertEquals(5L, NetroTimeUtils.durationMinutes(list[0]))
        assertEquals("60b8d2348f1b123456789abc", list[1].id)
        assertTrue(list[1].isUpcoming)
        assertEquals(10L, NetroTimeUtils.durationMinutes(list[1]))
    }

    @Test
    fun startWatering_sendsExpectedJsonPayload() = runTest {
        server.enqueue(MockResponse().setBody("""{"status":"OK","data":{}}"""))

        client.startWatering(
            key = "my-secret",
            version = NetroApiVersion.V2,
            zones = listOf(1, 3, 5),
            durationMinutes = 12,
            delayMinutes = 5
        )

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertTrue(recorded.path!!.endsWith("/water.json"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"key\":\"my-secret\""))
        assertTrue(body.contains("\"duration\":12"))
        assertTrue(body.contains("\"zones\":[1,3,5]"))
        assertTrue(body.contains("\"delay\":5"))
    }

    @Test
    fun reportWeather_andErrorHandling() = runTest {
        server.enqueue(MockResponse().setBody("""{"status":"OK","data":{}}"""))
        client.reportWeather(
            key = "k",
            version = NetroApiVersion.V2,
            date = "2026-11-29",
            condition = WeatherCondition.RAIN,
            rainMm = 12.5,
            tempMaxC = 24.0,
            tempMinC = 14.0
        )
        val req = server.takeRequest()
        val body = req.body.readUtf8()
        assertTrue(body.contains("\"condition\":2"))
        assertTrue(body.contains("\"rain\":12.5"))

        server.enqueue(
            MockResponse().setBody(
                """{"status":"ERROR","errors":[{"code":1,"message":"Invalid key"}]}"""
            )
        )
        var thrown: NetroException? = null
        try {
            client.getInfo("bad-key", NetroApiVersion.V2)
        } catch (e: NetroException) {
            thrown = e
        }
        assertEquals(1, thrown?.code)
        assertTrue(thrown!!.message!!.contains("Invalid API key"))
    }
}
