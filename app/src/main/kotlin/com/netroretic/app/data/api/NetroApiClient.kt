package com.netroretic.app.data.api

import com.netroretic.app.data.model.EmptyData
import com.netroretic.app.data.model.InfoData
import com.netroretic.app.data.model.MoisturesData
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.NetroException
import com.netroretic.app.data.model.NetroResponse
import com.netroretic.app.data.model.SchedulesData
import com.netroretic.app.data.model.SensorDataPayload
import com.netroretic.app.data.model.WeatherCondition
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

interface NetroApi {
    suspend fun getInfo(key: String, version: NetroApiVersion): NetroResponse<InfoData>

    suspend fun getSchedules(
        key: String,
        version: NetroApiVersion,
        startDate: String? = null,
        endDate: String? = null
    ): NetroResponse<SchedulesData>

    suspend fun getMoistures(
        key: String,
        version: NetroApiVersion,
        startDate: String? = null,
        endDate: String? = null
    ): NetroResponse<MoisturesData>

    suspend fun getSensorData(
        key: String,
        version: NetroApiVersion,
        startDate: String? = null,
        endDate: String? = null
    ): NetroResponse<SensorDataPayload>

    suspend fun startWatering(
        key: String,
        version: NetroApiVersion,
        zones: List<Int>,
        durationMinutes: Int,
        delayMinutes: Int = 0
    ): NetroResponse<EmptyData>

    suspend fun stopWatering(
        key: String,
        version: NetroApiVersion
    ): NetroResponse<EmptyData>

    suspend fun noWater(
        key: String,
        version: NetroApiVersion,
        days: Int
    ): NetroResponse<EmptyData>

    suspend fun setStatus(
        key: String,
        version: NetroApiVersion,
        enabled: Boolean
    ): NetroResponse<EmptyData>

    suspend fun setMoisture(
        key: String,
        version: NetroApiVersion,
        moisture: Int,
        zones: List<Int> = emptyList()
    ): NetroResponse<EmptyData>

    suspend fun reportWeather(
        key: String,
        version: NetroApiVersion,
        date: String,
        condition: WeatherCondition,
        rainMm: Double? = null,
        tempMaxC: Double? = null,
        tempMinC: Double? = null
    ): NetroResponse<EmptyData>
}

class NetroApiClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val json: Json = defaultJson(),
    private val baseUrlOverride: String? = null
) : NetroApi {

    private fun resolveBaseUrl(version: NetroApiVersion): String =
        baseUrlOverride ?: version.baseUrl

    override suspend fun getInfo(key: String, version: NetroApiVersion): NetroResponse<InfoData> {
        return get(
            endpoint = "info.json",
            version = version,
            queryParams = mapOf("key" to key),
            deserializer = NetroResponse.serializer(InfoData.serializer())
        )
    }

    override suspend fun getSchedules(
        key: String,
        version: NetroApiVersion,
        startDate: String?,
        endDate: String?
    ): NetroResponse<SchedulesData> {
        val params = buildMap {
            put("key", key)
            if (!startDate.isNullOrBlank()) put("start_date", startDate)
            if (!endDate.isNullOrBlank()) put("end_date", endDate)
        }
        return get(
            endpoint = "schedules.json",
            version = version,
            queryParams = params,
            deserializer = NetroResponse.serializer(SchedulesData.serializer())
        )
    }

    override suspend fun getMoistures(
        key: String,
        version: NetroApiVersion,
        startDate: String?,
        endDate: String?
    ): NetroResponse<MoisturesData> {
        val params = buildMap {
            put("key", key)
            if (!startDate.isNullOrBlank()) put("start_date", startDate)
            if (!endDate.isNullOrBlank()) put("end_date", endDate)
        }
        return get(
            endpoint = "moistures.json",
            version = version,
            queryParams = params,
            deserializer = NetroResponse.serializer(MoisturesData.serializer())
        )
    }

    override suspend fun getSensorData(
        key: String,
        version: NetroApiVersion,
        startDate: String?,
        endDate: String?
    ): NetroResponse<SensorDataPayload> {
        val params = buildMap {
            put("key", key)
            if (!startDate.isNullOrBlank()) put("start_date", startDate)
            if (!endDate.isNullOrBlank()) put("end_date", endDate)
        }
        return get(
            endpoint = "sensor_data.json",
            version = version,
            queryParams = params,
            deserializer = NetroResponse.serializer(SensorDataPayload.serializer())
        )
    }

    override suspend fun startWatering(
        key: String,
        version: NetroApiVersion,
        zones: List<Int>,
        durationMinutes: Int,
        delayMinutes: Int
    ): NetroResponse<EmptyData> {
        val payload = buildJsonObject {
            put("key", JsonPrimitive(key))
            put("duration", JsonPrimitive(durationMinutes.coerceIn(1, 180)))
            if (zones.isNotEmpty()) {
                put("zones", JsonArray(zones.map { JsonPrimitive(it) }))
            }
            if (delayMinutes > 0) {
                put("delay", JsonPrimitive(delayMinutes))
            }
        }
        return post(
            endpoint = "water.json",
            version = version,
            payload = payload,
            deserializer = NetroResponse.serializer(EmptyData.serializer())
        )
    }

    override suspend fun stopWatering(
        key: String,
        version: NetroApiVersion
    ): NetroResponse<EmptyData> {
        val payload = buildJsonObject {
            put("key", JsonPrimitive(key))
        }
        return post(
            endpoint = "stop_water.json",
            version = version,
            payload = payload,
            deserializer = NetroResponse.serializer(EmptyData.serializer())
        )
    }

    override suspend fun noWater(
        key: String,
        version: NetroApiVersion,
        days: Int
    ): NetroResponse<EmptyData> {
        val payload = buildJsonObject {
            put("key", JsonPrimitive(key))
            put("days", JsonPrimitive(days.coerceIn(1, 30)))
        }
        return post(
            endpoint = "no_water.json",
            version = version,
            payload = payload,
            deserializer = NetroResponse.serializer(EmptyData.serializer())
        )
    }

    override suspend fun setStatus(
        key: String,
        version: NetroApiVersion,
        enabled: Boolean
    ): NetroResponse<EmptyData> {
        val payload = buildJsonObject {
            put("key", JsonPrimitive(key))
            put("status", JsonPrimitive(if (enabled) 1 else 0))
        }
        return post(
            endpoint = "set_status.json",
            version = version,
            payload = payload,
            deserializer = NetroResponse.serializer(EmptyData.serializer())
        )
    }

    override suspend fun setMoisture(
        key: String,
        version: NetroApiVersion,
        moisture: Int,
        zones: List<Int>
    ): NetroResponse<EmptyData> {
        val payload = buildJsonObject {
            put("key", JsonPrimitive(key))
            put("moisture", JsonPrimitive(moisture.coerceIn(0, 100)))
            if (zones.isNotEmpty()) {
                put("zones", JsonArray(zones.map { JsonPrimitive(it) }))
            }
        }
        return post(
            endpoint = "set_moisture.json",
            version = version,
            payload = payload,
            deserializer = NetroResponse.serializer(EmptyData.serializer())
        )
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
        val payload = buildJsonObject {
            put("key", JsonPrimitive(key))
            put("date", JsonPrimitive(date))
            put("condition", JsonPrimitive(condition.code))
            if (rainMm != null) put("rain", JsonPrimitive(rainMm))
            if (tempMaxC != null) put("t_max", JsonPrimitive(tempMaxC))
            if (tempMinC != null) put("t_min", JsonPrimitive(tempMinC))
        }
        return post(
            endpoint = "report_weather.json",
            version = version,
            payload = payload,
            deserializer = NetroResponse.serializer(EmptyData.serializer())
        )
    }

    private suspend fun <T> get(
        endpoint: String,
        version: NetroApiVersion,
        queryParams: Map<String, String>,
        deserializer: DeserializationStrategy<NetroResponse<T>>
    ): NetroResponse<T> = withContext(Dispatchers.IO) {
        val urlBuilder = (resolveBaseUrl(version) + endpoint).toHttpUrl().newBuilder()
        queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
            .get()
            .build()
        execute(request, deserializer)
    }

    private suspend fun <T> post(
        endpoint: String,
        version: NetroApiVersion,
        payload: JsonObject,
        deserializer: DeserializationStrategy<NetroResponse<T>>
    ): NetroResponse<T> = withContext(Dispatchers.IO) {
        val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(resolveBaseUrl(version) + endpoint)
            .header("Accept", "application/json")
            .post(body)
            .build()
        execute(request, deserializer)
    }

    private fun <T> execute(
        request: Request,
        deserializer: DeserializationStrategy<NetroResponse<T>>
    ): NetroResponse<T> {
        val response = try {
            httpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw NetroException(
                message = "Network error: ${e.localizedMessage ?: "Unable to reach Netro cloud"}",
                cause = e
            )
        }

        response.use { res ->
            val rawBody = res.body?.string().orEmpty()
            if (rawBody.isBlank()) {
                throw NetroException("Empty response from Netro API (HTTP ${res.code})", res.code)
            }
            val parsed = try {
                json.decodeFromString(deserializer, rawBody)
            } catch (e: Exception) {
                throw NetroException(
                    message = "Failed to parse Netro response (HTTP ${res.code}): ${e.localizedMessage}",
                    code = res.code,
                    cause = e
                )
            }
            if (!res.isSuccessful || !parsed.isOk) {
                val firstError = parsed.errors.firstOrNull()
                val msg = firstError?.let { formatNetroError(it.code, it.message) }
                    ?: "Netro API error (HTTP ${res.code})"
                throw NetroException(msg, firstError?.code ?: res.code)
            }
            return parsed
        }
    }

    private fun formatNetroError(code: Int, rawMessage: String): String = when (code) {
        1 -> "Invalid API key or serial number. Check your key & API version in Settings."
        2 -> "Netro API daily token limit reached (2,000 calls/day). Resets at midnight UTC."
        3 -> "Invalid parameter: $rawMessage"
        else -> if (rawMessage.isNotBlank()) rawMessage else "Netro error #$code"
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        fun defaultJson(): Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }
    }
}
