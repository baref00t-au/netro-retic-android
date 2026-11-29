package com.netroretic.app.data.weather

import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.data.model.WeatherLocation
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
private data class OpenMeteoForecastResponse(
    val daily: OpenMeteoDaily? = null
)

@Serializable
private data class OpenMeteoDaily(
    val time: List<String> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
    @SerialName("temperature_2m_max") val tempMax: List<Double> = emptyList(),
    @SerialName("temperature_2m_min") val tempMin: List<Double> = emptyList(),
    @SerialName("precipitation_sum") val precipitationSum: List<Double> = emptyList(),
    @SerialName("wind_speed_10m_max") val windSpeedMax: List<Double> = emptyList()
)

@Serializable
private data class OpenMeteoGeocodeResponse(
    val results: List<OpenMeteoGeoPlace> = emptyList()
)

@Serializable
private data class OpenMeteoGeoPlace(
    val name: String = "",
    val admin1: String = "",
    @SerialName("country_code") val countryCode: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

data class LocalWeatherSummary(
    val date: String,
    val condition: WeatherCondition,
    val rainMm: Double,
    val tempMaxC: Double,
    val tempMinC: Double,
    val description: String
)

class OpenMeteoClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
    private val forecastBaseUrl: String = "https://api.open-meteo.com/v1/forecast",
    private val geocodeBaseUrl: String = "https://geocoding-api.open-meteo.com/v1/search"
) {

    suspend fun fetchTodayWeather(location: WeatherLocation): LocalWeatherSummary = withContext(Dispatchers.IO) {
        val url = forecastBaseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("latitude", location.latitude.toString())
            .addQueryParameter("longitude", location.longitude.toString())
            .addQueryParameter("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,wind_speed_10m_max")
            .addQueryParameter("timezone", "auto")
            .addQueryParameter("forecast_days", "1")
            .build()

        val request = Request.Builder().url(url).get().build()
        httpClient.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("Weather lookup failed (HTTP ${res.code})")
            }
            val raw = res.body?.string().orEmpty()
            val parsed = json.decodeFromString(OpenMeteoForecastResponse.serializer(), raw)
            val daily = parsed.daily ?: throw IOException("No daily weather data returned")
            val date = daily.time.firstOrNull() ?: throw IOException("Missing weather date")
            val wmo = daily.weatherCode.firstOrNull() ?: 0
            val rain = daily.precipitationSum.firstOrNull() ?: 0.0
            val tMax = daily.tempMax.firstOrNull() ?: 22.0
            val tMin = daily.tempMin.firstOrNull() ?: 12.0
            val wind = daily.windSpeedMax.firstOrNull() ?: 0.0

            val condition = mapWmoToNetroCondition(wmo, rain, wind)
            LocalWeatherSummary(
                date = date,
                condition = condition,
                rainMm = rain,
                tempMaxC = tMax,
                tempMinC = tMin,
                description = describeWmoCode(wmo)
            )
        }
    }

    suspend fun searchLocations(query: String): List<WeatherLocation> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val url = geocodeBaseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("name", trimmed)
            .addQueryParameter("count", "5")
            .addQueryParameter("language", "en")
            .addQueryParameter("format", "json")
            .build()

        val request = Request.Builder().url(url).get().build()
        httpClient.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("Location search failed (HTTP ${res.code})")
            }
            val raw = res.body?.string().orEmpty()
            val parsed = json.decodeFromString(OpenMeteoGeocodeResponse.serializer(), raw)
            parsed.results.map { place ->
                val label = listOf(place.name, place.admin1, place.countryCode)
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                WeatherLocation(
                    name = label,
                    latitude = place.latitude,
                    longitude = place.longitude
                )
            }
        }
    }

    companion object {
        fun mapWmoToNetroCondition(wmoCode: Int, rainMm: Double, maxWindKmh: Double): WeatherCondition = when {
            wmoCode in listOf(71, 73, 75, 77, 85, 86) -> WeatherCondition.SNOW
            rainMm >= 0.5 || wmoCode in 51..67 || wmoCode in 80..82 || wmoCode in 95..99 -> WeatherCondition.RAIN
            maxWindKmh >= 45.0 -> WeatherCondition.WIND
            wmoCode in listOf(0, 1) -> WeatherCondition.CLEAR
            else -> WeatherCondition.CLOUDY
        }

        fun describeWmoCode(wmoCode: Int): String = when (wmoCode) {
            0 -> "Clear sky"
            1 -> "Mainly clear"
            2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Foggy"
            51, 53, 55 -> "Drizzle"
            61, 63, 65 -> "Rain"
            71, 73, 75, 77 -> "Snow"
            80, 81, 82 -> "Rain showers"
            95, 96, 99 -> "Thunderstorm"
            else -> "Variable conditions"
        }
    }
}
