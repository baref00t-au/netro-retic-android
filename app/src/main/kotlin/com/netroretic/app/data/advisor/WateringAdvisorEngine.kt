package com.netroretic.app.data.advisor

import com.netroretic.app.data.model.NetroMoisture
import com.netroretic.app.data.model.NetroZone
import com.netroretic.app.data.model.ZoneIconType
import com.netroretic.app.data.weather.DailyForecast
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

enum class HeatTier(val label: String) {
    RAINY("Rainy / Wet"),
    COOL("Cool"),
    MILD("Mild"),
    WARM("Warm"),
    HOT("Hot"),
    EXTREME("Heatwave")
}

data class ZoneWateringAdvice(
    val zoneIth: Int,
    val displayName: String,
    val iconType: ZoneIconType,
    val currentMoisture: Int?,
    val recommendedMinutes: Int,
    val recommendedRunsPerWeek: Int,
    val needsWaterToday: Boolean,
    val reason: String
)

data class WateringAdvisorPlan(
    val locationName: String,
    val forecast: List<DailyForecast>,
    val heatTier: HeatTier,
    val headline: String,
    val bestWindowLabel: String,
    val bestWindowReason: String,
    val suggestedRainDelayDays: Int?,
    val zoneAdvice: List<ZoneWateringAdvice>,
    val rosteredDays: List<DayOfWeek>,
    val isTodayRosteredDay: Boolean?,
    val aiBriefing: String? = null
) {
    val zonesNeedingWaterToday: List<ZoneWateringAdvice>
        get() = zoneAdvice.filter { it.needsWaterToday && it.recommendedMinutes > 0 }

    val totalRecommendedMinutesToday: Int
        get() = zonesNeedingWaterToday.sumOf { it.recommendedMinutes }
}

/**
 * Computes temperature, evapotranspiration (FAO-56 ET0), rainfall, wind, and moisture-aware
 * reticulation schedules with zero external API keys required.
 */
object WateringAdvisorEngine {

    private val hhmmFmt = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Official Western Australia (Perth & Mandurah) Waterwise 2-day sprinkler roster
     * based on the last digit of your street/house number.
     */
    fun waRosterDaysForLastDigit(lastDigit: Int?): List<DayOfWeek> = when (lastDigit) {
        0 -> listOf(DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)
        1 -> listOf(DayOfWeek.THURSDAY, DayOfWeek.SUNDAY)
        2 -> listOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY)
        3 -> listOf(DayOfWeek.SATURDAY, DayOfWeek.TUESDAY)
        4 -> listOf(DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY)
        5 -> listOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)
        6 -> listOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY)
        7 -> listOf(DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)
        8 -> listOf(DayOfWeek.THURSDAY, DayOfWeek.SUNDAY)
        9 -> listOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY)
        else -> emptyList()
    }

    fun generatePlan(
        locationName: String,
        forecast: List<DailyForecast>,
        zones: List<NetroZone>,
        latestMoistureByZone: Map<Int, NetroMoisture>,
        zoneNameResolver: (Int, String) -> String,
        zoneIconResolver: (Int) -> ZoneIconType,
        waHouseLastDigit: Int? = null,
        today: LocalDate = LocalDate.now()
    ): WateringAdvisorPlan {
        val todayForecast = forecast.firstOrNull()
        val next2Days = forecast.take(2)
        val next3Days = forecast.take(3)

        val todayMax = todayForecast?.tempMaxC ?: 26.0
        val peak3DayMax = next3Days.maxOfOrNull { it.tempMaxC } ?: todayMax
        val avgEt0 = next3Days.map { it.et0Mm }.takeIf { it.isNotEmpty() }?.average() ?: 4.5
        val rain48h = next2Days.sumOf { it.rainMm }
        val rainToday = todayForecast?.rainMm ?: 0.0
        val maxRainProb48h = next2Days.maxOfOrNull { it.rainProbabilityPct } ?: 0

        val heatTier = when {
            rainToday >= 5.0 || rain48h >= 8.0 -> HeatTier.RAINY
            peak3DayMax >= 36.0 -> HeatTier.EXTREME
            peak3DayMax >= 31.0 -> HeatTier.HOT
            peak3DayMax >= 25.0 -> HeatTier.WARM
            peak3DayMax >= 19.0 -> HeatTier.MILD
            else -> HeatTier.COOL
        }

        val suggestedRainDelay = when {
            rain48h >= 18.0 -> 3
            rain48h >= 9.0 -> 2
            rainToday >= 4.0 || (rain48h >= 5.0 && maxRainProb48h >= 60) -> 1
            else -> null
        }

        // Compute optimal pre-sunrise start window based on local sunrise & wind
        val sunrise = runCatching {
            LocalTime.parse(todayForecast?.sunriseLocalTime ?: "05:30")
        }.getOrDefault(LocalTime.of(5, 30))
        val idealStart = sunrise.minusMinutes(25)
        val idealEnd = sunrise.plusMinutes(45)
        val highWind = (todayForecast?.maxWindKmh ?: 0.0) >= 32.0
        val bestWindowLabel = "${idealStart.format(hhmmFmt)} – ${idealEnd.format(hhmmFmt)}"
        val bestWindowReason = buildString {
            append("Pre-sunrise window minimizes evaporation before peak heat")
            if (highWind) {
                append(" (gusty ${todayForecast?.maxWindKmh?.roundToInt()} km/h afternoon wind expected — avoid evening spray drift)")
            } else {
                append(" · evening backup after 20:00 if needed")
            }
        }

        val rosteredDays = waRosterDaysForLastDigit(waHouseLastDigit)
        val isTodayRostered = if (rosteredDays.isNotEmpty()) today.dayOfWeek in rosteredDays else null

        val zoneAdvice = zones.filter { it.enabled }.map { zone ->
            val icon = zoneIconResolver(zone.ith)
            val name = zoneNameResolver(zone.ith, zone.name)
            val moisture = latestMoistureByZone[zone.ith]?.moisture

            val (baseMin, kc, baseRunsPerWeek) = profileForIcon(icon)
            // Scale by ET0 relative to a baseline 4.5 mm/day day
            val et0Factor = (avgEt0 / 4.5).coerceIn(0.65, 1.55)
            // Adjust for current soil moisture
            val moistureFactor = when {
                moisture == null -> 1.0
                moisture < 20 -> 1.25
                moisture < 35 -> 1.12
                moisture < 60 -> 1.0
                moisture < 75 -> 0.8
                else -> 0.5
            }

            val rawMinutes = (baseMin * kc * et0Factor * moistureFactor).roundToInt()
            val recommendedMinutes = if (suggestedRainDelay != null && (moisture ?: 40) >= 30) {
                0
            } else {
                rawMinutes.coerceIn(4, 30)
            }

            val recommendedRuns = when (heatTier) {
                HeatTier.RAINY -> (baseRunsPerWeek - 1).coerceAtLeast(1)
                HeatTier.COOL -> (baseRunsPerWeek - 1).coerceAtLeast(1)
                HeatTier.MILD -> baseRunsPerWeek
                HeatTier.WARM -> baseRunsPerWeek
                HeatTier.HOT -> (baseRunsPerWeek + 1).coerceAtMost(4)
                HeatTier.EXTREME -> (baseRunsPerWeek + 1).coerceAtMost(if (icon == ZoneIconType.VEGGIES || icon == ZoneIconType.POTS) 7 else 4)
            }.let { runs ->
                // Respect WA 2-day roster for sprinkler zones if configured (pots/veggies drip exempt)
                if (rosteredDays.isNotEmpty() && icon !in listOf(ZoneIconType.POTS, ZoneIconType.DRIP, ZoneIconType.VEGGIES)) {
                    runs.coerceAtMost(2)
                } else {
                    runs
                }
            }

            val needsToday = when {
                suggestedRainDelay != null -> false
                moisture != null && moisture >= 65 -> false
                moisture != null && moisture < 35 -> true
                heatTier == HeatTier.EXTREME -> true
                heatTier == HeatTier.HOT && (moisture == null || moisture < 50) -> true
                else -> moisture != null && moisture < 45
            }

            val reason = buildString {
                when {
                    suggestedRainDelay != null -> append("Skip — ${String.format("%.1f", rain48h)} mm rain forecast over 48h")
                    moisture != null && moisture < 25 -> append("Dry soil ($moisture%) + ${peak3DayMax.roundToInt()}°C heat · ET₀ ${String.format("%.1f", avgEt0)} mm")
                    moisture != null && moisture >= 65 -> append("Soil moisture healthy ($moisture%) — no extra boost needed")
                    heatTier == HeatTier.EXTREME -> append("Heatwave (${peak3DayMax.roundToInt()}°C) · deep soak recommended")
                    heatTier == HeatTier.HOT -> append("Hot spell (${peak3DayMax.roundToInt()}°C) · +${((et0Factor - 1.0) * 100).roundToInt().coerceAtLeast(0)}% ET₀ demand")
                    else -> append("${todayMax.roundToInt()}°C forecast · ET₀ ${String.format("%.1f", avgEt0)} mm/day")
                }
            }

            ZoneWateringAdvice(
                zoneIth = zone.ith,
                displayName = name,
                iconType = icon,
                currentMoisture = moisture,
                recommendedMinutes = recommendedMinutes,
                recommendedRunsPerWeek = recommendedRuns,
                needsWaterToday = needsToday,
                reason = reason
            )
        }

        val headline = when {
            suggestedRainDelay != null ->
                "Rain ahead (${String.format("%.1f", rain48h)} mm over 48h) — consider a ${suggestedRainDelay}-day rain delay."
            heatTier == HeatTier.EXTREME ->
                "Heatwave alert (${peak3DayMax.roundToInt()}°C peak) — boost dry zones early before sunrise."
            heatTier == HeatTier.HOT ->
                "Hot ${peak3DayMax.roundToInt()}°C stretch ahead — increase runtime on thirsty lawn & garden zones."
            heatTier == HeatTier.WARM ->
                "Warm ${todayMax.roundToInt()}°C conditions — standard schedule with targeted top-ups for dry spots."
            heatTier == HeatTier.MILD ->
                "Mild ${todayMax.roundToInt()}°C weather — moderate watering keeps roots healthy without waste."
            else ->
                "Cool ${todayMax.roundToInt()}°C conditions — scale back runtimes to prevent overwatering."
        }

        return WateringAdvisorPlan(
            locationName = locationName,
            forecast = forecast,
            heatTier = heatTier,
            headline = headline,
            bestWindowLabel = bestWindowLabel,
            bestWindowReason = bestWindowReason,
            suggestedRainDelayDays = suggestedRainDelay,
            zoneAdvice = zoneAdvice,
            rosteredDays = rosteredDays,
            isTodayRosteredDay = isTodayRostered
        )
    }

    /**
     * Returns (baseMinutes, cropCoefficientKc, baseRunsPerWeek) tailored to plant/emitter type.
     */
    private fun profileForIcon(icon: ZoneIconType): Triple<Int, Double, Int> = when (icon) {
        ZoneIconType.LAWN -> Triple(12, 0.95, 2)
        ZoneIconType.VEGGIES -> Triple(8, 1.10, 4)
        ZoneIconType.POTS -> Triple(6, 1.15, 4)
        ZoneIconType.GARDEN -> Triple(10, 0.85, 2)
        ZoneIconType.TREES -> Triple(14, 0.75, 2)
        ZoneIconType.VERGE -> Triple(10, 0.80, 2)
        ZoneIconType.DRIP -> Triple(15, 0.80, 3)
        ZoneIconType.SPRINKLER -> Triple(10, 0.90, 2)
    }
}
