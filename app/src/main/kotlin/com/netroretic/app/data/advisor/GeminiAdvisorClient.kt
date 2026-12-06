package com.netroretic.app.data.advisor

import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
private data class GeminiResponse(
    val candidates: List<GeminiCandidate> = emptyList()
)

@Serializable
private data class GeminiCandidate(
    val content: GeminiContent? = null
)

@Serializable
private data class GeminiContent(
    val parts: List<GeminiPart> = emptyList()
)

@Serializable
private data class GeminiPart(
    val text: String = ""
)

/**
 * Optional Gemini API enhancement for natural-language garden watering commentary.
 * Core ET0 temperature recommendations work 100% natively without any API key.
 */
class GeminiAdvisorClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build(),
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
    private val endpointOverride: String? = null
) {

    suspend fun generateGardenBriefing(
        apiKey: String,
        plan: WateringAdvisorPlan
    ): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IOException("No Gemini API key configured")

        val forecastSummary = plan.forecast.take(5).joinToString("; ") { d ->
            "${d.date}: ${d.tempMinC.toInt()}-${d.tempMaxC.toInt()}C, rain ${String.format(Locale.US, "%.1f", d.rainMm)}mm, ET0 ${String.format(Locale.US, "%.1f", d.et0Mm)}mm, wind ${d.maxWindKmh.toInt()}km/h"
        }
        val zoneSummary = plan.zoneAdvice.joinToString("; ") { z ->
            "${z.displayName} (${z.iconType.label}): moisture ${z.currentMoisture?.let { "$it%" } ?: "unknown"}, suggested ${z.recommendedMinutes}m ${z.recommendedRunsPerWeek}x/wk"
        }
        val rosterInfo = if (plan.rosteredDays.isNotEmpty()) {
            "WA Waterwise roster days: ${plan.rosteredDays.joinToString(" & ")}."
        } else ""

        val prompt = """
            You are a concise, practical home garden irrigation advisor.
            Location: ${plan.locationName}. $rosterInfo
            5-day forecast: $forecastSummary
            Zones: $zoneSummary
            Recommended window: ${plan.bestWindowLabel}
            Give 3 short, practical bullet points (max 70 words total, plain text with bullet '• ') advising the homeowner on watering times, heat/rain adjustments, and any zone needing attention.
        """.trimIndent()

        val bodyObj = buildJsonObject {
            put(
                "contents",
                JsonArray(
                    listOf(
                        buildJsonObject {
                            put(
                                "parts",
                                JsonArray(
                                    listOf(
                                        buildJsonObject { put("text", JsonPrimitive(prompt)) }
                                    )
                                )
                            )
                        }
                    )
                )
            )
        }

        val url = endpointOverride
            ?: "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$key"

        val request = Request.Builder()
            .url(url)
            .post(bodyObj.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IOException("Gemini API error (HTTP ${res.code})")
            }
            val parsed = json.decodeFromString(GeminiResponse.serializer(), raw)
            val text = parsed.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.joinToString("") { it.text }
                ?.trim()
                .orEmpty()
            if (text.isBlank()) throw IOException("Empty AI briefing returned")
            text
        }
    }
}
