package com.netroretic.app.ui.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector
import com.netroretic.app.data.model.NetroSchedule
import com.netroretic.app.data.model.WateringAnalytics
import com.netroretic.app.data.model.ZoneIconType
import com.netroretic.app.data.model.ZoneRuntimeStat
import com.netroretic.app.data.prefs.UserSettings
import java.time.LocalDate

object ZoneIconMapper {
    fun iconFor(type: ZoneIconType): ImageVector = when (type) {
        ZoneIconType.SPRINKLER -> Icons.Rounded.WaterDrop
        ZoneIconType.LAWN -> Icons.Rounded.Grass
        ZoneIconType.GARDEN -> Icons.Rounded.LocalFlorist
        ZoneIconType.VEGGIES -> Icons.Rounded.Spa
        ZoneIconType.TREES -> Icons.Rounded.Park
        ZoneIconType.VERGE -> Icons.Rounded.Terrain
        ZoneIconType.POTS -> Icons.Rounded.Eco
        ZoneIconType.DRIP -> Icons.Rounded.Opacity
    }
}

object WateringAnalyticsCalculator {
    fun compute(
        schedules: List<NetroSchedule>,
        windowDays: Int,
        flowRateByZoneLpm: Map<Int, Double> = emptyMap(),
        waterCostPerKl: Double = 2.90,
        today: LocalDate = LocalDate.now()
    ): WateringAnalytics {
        val cutoff = today.minusDays(windowDays.toLong() - 1L)
        val executed = schedules.filter { sch ->
            if (!sch.isExecuted) return@filter false
            val date = runCatching { LocalDate.parse(sch.localDate) }.getOrNull() ?: return@filter false
            !date.isBefore(cutoff) && !date.isAfter(today)
        }

        val perZone = executed
            .groupBy { it.zone }
            .map { (zone, runs) ->
                var manualMins = 0L
                var scheduledMins = 0L
                runs.forEach { run ->
                    val mins = NetroTimeUtils.durationMinutes(run)
                    if (run.source.equals("MANUAL", ignoreCase = true)) {
                        manualMins += mins
                    } else {
                        scheduledMins += mins
                    }
                }
                val totalMins = manualMins + scheduledMins
                val lpm = flowRateByZoneLpm[zone] ?: UserSettings.DEFAULT_ZONE_FLOW_LPM
                ZoneRuntimeStat(
                    zoneIth = zone,
                    totalMinutes = totalMins,
                    runCount = runs.size,
                    manualMinutes = manualMins,
                    scheduledMinutes = scheduledMins,
                    estimatedLitres = totalMins * lpm
                )
            }
            .sortedByDescending { it.totalMinutes }

        val totalLitres = perZone.sumOf { it.estimatedLitres }
        val estimatedCost = (totalLitres / 1000.0) * waterCostPerKl

        return WateringAnalytics(
            windowDays = windowDays,
            totalMinutes = perZone.sumOf { it.totalMinutes },
            totalRuns = perZone.sumOf { it.runCount },
            manualMinutes = perZone.sumOf { it.manualMinutes },
            scheduledMinutes = perZone.sumOf { it.scheduledMinutes },
            totalLitres = totalLitres,
            estimatedCost = estimatedCost,
            perZone = perZone
        )
    }
}
