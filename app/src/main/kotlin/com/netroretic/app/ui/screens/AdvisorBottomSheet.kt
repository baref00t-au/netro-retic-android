package com.netroretic.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netroretic.app.data.advisor.HeatTier
import com.netroretic.app.data.advisor.WateringAdvisorPlan
import com.netroretic.app.data.advisor.ZoneWateringAdvice
import com.netroretic.app.data.weather.DailyForecast
import com.netroretic.app.ui.AdvisorUiState
import com.netroretic.app.ui.theme.DryOrange
import com.netroretic.app.ui.theme.EmeraldPrimary
import com.netroretic.app.ui.theme.HydroSecondary
import com.netroretic.app.ui.theme.OnlineGreen
import com.netroretic.app.ui.theme.StandbyAmber
import com.netroretic.app.ui.theme.StopRed
import com.netroretic.app.ui.util.NetroTimeUtils
import com.netroretic.app.ui.util.ZoneIconMapper
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvisorBottomSheet(
    advisorUi: AdvisorUiState,
    hasGeminiKey: Boolean,
    isActionBusy: Boolean,
    onDismiss: () -> Unit,
    onRefreshForecast: () -> Unit,
    onGenerateAiBriefing: () -> Unit,
    onRunRecommended: () -> Unit,
    onSaveAsPreset: () -> Unit,
    onApplyRainDelay: (Int) -> Unit,
    onSyncTodayRain: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val plan = advisorUi.plan

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Smart Watering Advisor",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = plan?.locationName ?: "7-day temperature & ET₀ forecast",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onRefreshForecast, enabled = !advisorUi.isLoading) {
                    if (advisorUi.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh forecast")
                    }
                }
            }

            if (advisorUi.errorMessage != null) {
                Text(
                    text = advisorUi.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = StopRed
                )
            }

            if (plan == null && advisorUi.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (plan != null) {
                AdvisorPlanContent(
                    plan = plan,
                    advisorUi = advisorUi,
                    hasGeminiKey = hasGeminiKey,
                    isActionBusy = isActionBusy,
                    onGenerateAiBriefing = onGenerateAiBriefing,
                    onRunRecommended = {
                        onRunRecommended()
                        onDismiss()
                    },
                    onSaveAsPreset = onSaveAsPreset,
                    onApplyRainDelay = { days ->
                        onApplyRainDelay(days)
                        onDismiss()
                    },
                    onSyncTodayRain = onSyncTodayRain
                )
            }
        }
    }
}

@Composable
private fun AdvisorPlanContent(
    plan: WateringAdvisorPlan,
    advisorUi: AdvisorUiState,
    hasGeminiKey: Boolean,
    isActionBusy: Boolean,
    onGenerateAiBriefing: () -> Unit,
    onRunRecommended: () -> Unit,
    onSaveAsPreset: () -> Unit,
    onApplyRainDelay: (Int) -> Unit,
    onSyncTodayRain: () -> Unit
) {
    val tierColor = heatTierColor(plan.heatTier)

    // Summary headline card
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tierColor.copy(alpha = 0.13f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(50), color = tierColor) {
                    Text(
                        text = plan.heatTier.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
                plan.isTodayRosteredDay?.let { rostered ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (rostered) OnlineGreen.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (rostered) "Rostered Day ✓" else "Non-Roster Day",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (rostered) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Text(
                text = plan.headline,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (plan.rosteredDays.isNotEmpty()) {
                val daysStr = plan.rosteredDays.joinToString(" & ") {
                    it.name.lowercase().replaceFirstChar { c -> c.uppercase() }
                }
                Text(
                    text = "WA Waterwise roster days: $daysStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // 7-day forecast strip
    if (plan.forecast.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(plan.forecast, key = { it.date }) { day ->
                val isRoster = isDateInRoster(day.date, plan.rosteredDays)
                ForecastDayPill(day = day, isRosterDay = isRoster)
            }
        }
    }

    // Optimal Watering Window
    ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Best Watering Window · ${plan.bestWindowLabel}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = plan.bestWindowReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Optional Gemini AI Briefing
    ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = HydroSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Gemini Garden Briefing",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                FilledTonalButton(
                    onClick = onGenerateAiBriefing,
                    enabled = !advisorUi.isGeneratingAiBriefing,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    if (advisorUi.isGeneratingAiBriefing) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Thinking...")
                    } else {
                        Text(if (plan.aiBriefing != null) "Regenerate" else "Ask Gemini")
                    }
                }
            }

            when {
                plan.aiBriefing != null -> {
                    Text(
                        text = plan.aiBriefing,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                advisorUi.aiErrorMessage != null -> {
                    Text(
                        text = advisorUi.aiErrorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = StopRed
                    )
                }
                !hasGeminiKey -> {
                    Text(
                        text = "Optional: add a free Gemini API key in Settings to unlock AI-written garden advice on top of the built-in ET₀ schedule math.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    Text(
                        text = "Tap Ask Gemini for personalized tips based on your 7-day temperatures and live zone moisture.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // 1-Tap Action Row
    val todayRain = plan.forecast.firstOrNull()?.rainMm ?: 0.0
    if (todayRain >= 2.0) {
        FilledTonalButton(
            onClick = onSyncTodayRain,
            enabled = !isActionBusy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Sync Today's Rain (${String.format(Locale.US, "%.1f", todayRain)} mm) to Netro")
        }
    }

    if (plan.suggestedRainDelayDays != null) {
        Button(
            onClick = { onApplyRainDelay(plan.suggestedRainDelayDays) },
            enabled = !isActionBusy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Umbrella, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            val d = plan.suggestedRainDelayDays
            Text("Apply ${if (d == 1) "1-Day" else "$d-Day"} Rain Delay", fontWeight = FontWeight.Bold)
        }
    } else if (plan.zonesNeedingWaterToday.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onSaveAsPreset,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save Preset")
            }
            Button(
                onClick = onRunRecommended,
                enabled = !isActionBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1.2f)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Run (${plan.totalRecommendedMinutesToday}m)", fontWeight = FontWeight.Bold)
            }
        }
    }

    // Per-Zone Recommendations
    Text(
        text = "Recommended Zone Schedule",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.zoneAdvice.forEach { item ->
            ZoneAdviceRow(item = item)
        }
    }
}

@Composable
private fun ForecastDayPill(day: DailyForecast, isRosterDay: Boolean) {
    val isHot = day.tempMaxC >= 33.0
    val isRainy = day.rainMm >= 2.0
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .width(74.dp)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = NetroTimeUtils.shortDayLabel(day.date),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                if (isRosterDay) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(OnlineGreen)
                    )
                }
            }
            Icon(
                imageVector = if (isRainy) Icons.Rounded.Umbrella else Icons.Rounded.WbSunny,
                contentDescription = day.description,
                tint = when {
                    isRainy -> HydroSecondary
                    isHot -> DryOrange
                    else -> StandbyAmber
                },
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "${day.tempMaxC.roundToInt()}° / ${day.tempMinC.roundToInt()}°",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isHot) DryOrange else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (day.rainMm >= 0.5) "${String.format(Locale.US, "%.1f", day.rainMm)}mm" else "ET₀ ${String.format(Locale.US, "%.1f", day.et0Mm)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (isRainy) HydroSecondary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ZoneAdviceRow(item: ZoneWateringAdvice) {
    ElevatedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = ZoneIconMapper.iconFor(item.iconType),
                contentDescription = item.iconType.label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = item.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (item.recommendedMinutes > 0) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = if (item.recommendedMinutes > 0) "${item.recommendedMinutes} min" else "Skip",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (item.recommendedMinutes > 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "${item.recommendedRunsPerWeek}×/wk",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

fun heatTierColor(tier: HeatTier): Color = when (tier) {
    HeatTier.RAINY -> HydroSecondary
    HeatTier.COOL -> EmeraldPrimary
    HeatTier.MILD -> OnlineGreen
    HeatTier.WARM -> StandbyAmber
    HeatTier.HOT -> DryOrange
    HeatTier.EXTREME -> StopRed
}

private fun isDateInRoster(isoDate: String, roster: List<DayOfWeek>): Boolean {
    if (roster.isEmpty()) return false
    val d = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return false
    return d.dayOfWeek in roster
}
