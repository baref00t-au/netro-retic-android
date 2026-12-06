package com.netroretic.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.netroretic.app.BuildConfig
import com.netroretic.app.data.advisor.WateringAdvisorPlan
import com.netroretic.app.data.model.NetroDevice
import com.netroretic.app.data.model.NetroMeta
import com.netroretic.app.data.model.NetroSchedule
import com.netroretic.app.data.model.NetroZone
import com.netroretic.app.data.model.QuickPreset
import com.netroretic.app.data.update.AppReleaseInfo
import com.netroretic.app.data.weather.DailyForecast
import com.netroretic.app.ui.NetroUiState
import com.netroretic.app.ui.theme.DryOrange
import com.netroretic.app.ui.theme.EmeraldPrimary
import com.netroretic.app.ui.theme.HydroSecondary
import com.netroretic.app.ui.theme.OnlineGreen
import com.netroretic.app.ui.theme.StandbyAmber
import com.netroretic.app.ui.theme.StopRed
import com.netroretic.app.ui.theme.WateringBlue
import com.netroretic.app.ui.theme.WateringBlueDeep
import com.netroretic.app.ui.util.NetroTimeUtils
import com.netroretic.app.ui.util.ZoneIconMapper
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    uiState: NetroUiState,
    onStopWatering: () -> Unit,
    onToggleStandby: (enableController: Boolean) -> Unit,
    onOpenRainDelay: () -> Unit,
    onOpenWeatherReport: () -> Unit,
    onSelectPreset: (QuickPreset) -> Unit,
    onQuickRunZone: (NetroZone) -> Unit,
    onNavigateToZones: () -> Unit,
    onNavigateToSchedules: () -> Unit,
    onExitDemoMode: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onDismissUpdateBanner: () -> Unit,
    onOpenAdvisor: () -> Unit,
    onSyncTodayRain: () -> Unit,
    onRefresh: () -> Unit
) {
    val device = uiState.device
    val executing = uiState.executingSchedule
    val upcomingNonActive = uiState.upcomingSchedules.filterNot { it.isExecuting }
    val nextScheduled = upcomingNonActive.firstOrNull()
    val sameDayMoreCount = if (nextScheduled != null) {
        upcomingNonActive.count { it.localDate == nextScheduled.localDate } - 1
    } else 0
    val updateRelease = uiState.updateState.availableRelease
    val rainPrompt = uiState.todayRainSyncPrompt
    val advisorPlan = uiState.advisorUi.plan

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (updateRelease != null && !uiState.updateState.bannerDismissed) {
            item {
                UpdateAvailableBanner(
                    release = updateRelease,
                    onUpdateClick = onOpenUpdateDialog,
                    onDismiss = onDismissUpdateBanner
                )
            }
        }

        if (uiState.settings.demoMode) {
            item {
                DemoModeBanner(onSwitchToLive = onExitDemoMode)
            }
        }

        if (device != null) {
            item {
                ControllerHeroCard(
                    device = device,
                    meta = uiState.meta,
                    apiVersionLabel = if (uiState.settings.demoMode) "Demo" else uiState.settings.apiVersion.name
                )
            }
        }

        item {
            AnimatedVisibility(visible = uiState.isActivelyWatering) {
                ActiveWateringCard(
                    executing = executing,
                    zoneName = executing?.let { uiState.zoneDisplayName(it.zone) } ?: "Active Zone",
                    nowEpochSeconds = uiState.nowEpochSeconds,
                    isBusy = uiState.isActionInProgress,
                    onStopWatering = onStopWatering
                )
            }
        }

        if (rainPrompt != null) {
            item {
                LocalRainSyncCard(
                    forecast = rainPrompt,
                    locationName = uiState.settings.weatherLocation.name,
                    isBusy = uiState.isActionInProgress,
                    onSyncRain = onSyncTodayRain
                )
            }
        }

        if (device != null) {
            item {
                QuickActionsRow(
                    isStandby = device.isStandby,
                    isBusy = uiState.isActionInProgress,
                    onToggleStandby = { onToggleStandby(device.isStandby) },
                    onOpenRainDelay = onOpenRainDelay,
                    onOpenWeatherReport = onOpenWeatherReport
                )
            }
        }

        if (advisorPlan != null || uiState.advisorUi.isLoading) {
            item {
                SmartAdvisorHomeCard(
                    plan = advisorPlan,
                    isLoading = uiState.advisorUi.isLoading,
                    onClick = onOpenAdvisor
                )
            }
        }

        if (uiState.settings.presets.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Quick Presets",
                    actionLabel = "All Zones",
                    onAction = onNavigateToZones
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.settings.presets, key = { it.id }) { preset ->
                        PresetCard(
                            preset = preset,
                            enabled = !uiState.isActionInProgress,
                            onClick = { onSelectPreset(preset) }
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Next Scheduled Run",
                actionLabel = "Full Schedule",
                onAction = onNavigateToSchedules
            )
            Spacer(Modifier.height(8.dp))
            NextUpCard(
                schedule = nextScheduled,
                sameDayMoreCount = sameDayMoreCount,
                zoneName = nextScheduled?.let { uiState.zoneDisplayName(it.zone) },
                isStandby = device?.isStandby == true,
                schedulesError = uiState.schedulesError,
                isBusy = uiState.isActionInProgress,
                onResumeController = { onToggleStandby(true) },
                onRetry = onRefresh,
                onClick = onNavigateToSchedules
            )
        }

        if (device != null && device.zones.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Zones (${device.zones.size})",
                    actionLabel = "Manage",
                    onAction = onNavigateToZones
                )
                Spacer(Modifier.height(8.dp))
                ZonesQuickGrid(
                    zones = device.zones,
                    uiState = uiState,
                    onZoneClick = onQuickRunZone
                )
            }
        }

        item {
            val syncedText = uiState.snapshot?.let { snap ->
                val instant = java.time.Instant.ofEpochMilli(snap.fetchedAtMillis)
                val local = instant.atZone(java.time.ZoneId.systemDefault())
                val hhmm = java.time.format.DateTimeFormatter.ofPattern("HH:mm").format(local)
                if (uiState.isShowingCachedData) "Cached ($hhmm) · syncing..." else "Synced at $hhmm"
            } ?: ""
            Text(
                text = "Netro Retic v${BuildConfig.VERSION_NAME}" + if (syncedText.isNotEmpty()) " · $syncedText" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 16.dp)
            )
        }
    }
}

@Composable
private fun UpdateAvailableBanner(
    release: AppReleaseInfo,
    onUpdateClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Update available · v${release.versionName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Tap Update to download from GitHub",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            TextButton(onClick = onUpdateClick) {
                Text("Update", fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss update banner",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun DemoModeBanner(onSwitchToLive: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StandbyAmber.copy(alpha = 0.14f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = StandbyAmber,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Demo Mode — simulated Sprite controller",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            TextButton(onClick = onSwitchToLive) {
                Text("Go Live")
            }
        }
    }
}

@Composable
private fun ControllerHeroCard(
    device: NetroDevice,
    meta: NetroMeta?,
    apiVersionLabel: String
) {
    val gradientColors = when {
        device.isWatering -> listOf(WateringBlueDeep, WateringBlue)
        device.isStandby -> listOf(Color(0xFF92400E), StandbyAmber)
        device.isOffline -> listOf(Color(0xFF334155), Color(0xFF64748B))
        else -> listOf(Color(0xFF065F46), EmeraldPrimary)
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.name.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Netro Sprite · ${device.zoneNum} Zones · FW ${device.swVersion.ifBlank { device.version }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    StatusPill(status = device.status)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Last active: ${NetroTimeUtils.formatLocalLastActive(device.lastActive)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    Surface(
                        color = Color.White.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50)
                    ) {
                        val tokenText = meta?.let { "${it.tokenRemaining}/${it.tokenLimit} API" } ?: apiVersionLabel
                        Text(
                            text = "$apiVersionLabel · $tokenText",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(status: String) {
    val dotColor = when (status.uppercase()) {
        "WATERING" -> Color(0xFFBAE6FD)
        "ONLINE" -> Color(0xFF86EFAC)
        "STANDBY" -> Color(0xFFFDE68A)
        else -> Color(0xFFCBD5E1)
    }
    Surface(
        color = Color.Black.copy(alpha = 0.25f),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = status.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ActiveWateringCard(
    executing: NetroSchedule?,
    zoneName: String,
    nowEpochSeconds: Long,
    isBusy: Boolean,
    onStopWatering: () -> Unit
) {
    val remaining = executing?.let { NetroTimeUtils.remainingSeconds(it, nowEpochSeconds) }
    val progress = executing?.let { NetroTimeUtils.progressFraction(it, nowEpochSeconds) }

    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(WateringBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WaterDrop,
                            contentDescription = null,
                            tint = Color.White
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Watering Now",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                        )
                        Text(
                            text = zoneName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                if (remaining != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = NetroTimeUtils.formatCountdown(remaining),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = WateringBlueDeep
                        )
                        Text(
                            text = "remaining",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = WateringBlue,
                    trackColor = Color.White.copy(alpha = 0.5f)
                )
            }

            if (executing != null) {
                Text(
                    text = "${NetroTimeUtils.formatShortTime(executing.localStartTime)} – ${NetroTimeUtils.formatShortTime(executing.localEndTime)} · ${executing.source}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
            }

            Button(
                onClick = onStopWatering,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StopRed,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.StopCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "STOP ALL WATERING",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun QuickActionsRow(
    isStandby: Boolean,
    isBusy: Boolean,
    onToggleStandby: () -> Unit,
    onOpenRainDelay: () -> Unit,
    onOpenWeatherReport: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        QuickActionTile(
            icon = if (isStandby) Icons.Rounded.PowerSettingsNew else Icons.Rounded.PauseCircle,
            title = if (isStandby) "Resume" else "Standby",
            subtitle = if (isStandby) "Enable Sprite" else "Pause Sprite",
            tint = if (isStandby) OnlineGreen else StandbyAmber,
            enabled = !isBusy,
            modifier = Modifier.weight(1f),
            onClick = onToggleStandby
        )
        QuickActionTile(
            icon = Icons.Rounded.Umbrella,
            title = "Rain Delay",
            subtitle = "Skip days",
            tint = HydroSecondary,
            enabled = !isBusy,
            modifier = Modifier.weight(1f),
            onClick = onOpenRainDelay
        )
        QuickActionTile(
            icon = Icons.Rounded.CloudQueue,
            title = "Weather",
            subtitle = "Log rain",
            tint = EmeraldPrimary,
            enabled = !isBusy,
            modifier = Modifier.weight(1f),
            onClick = onOpenWeatherReport
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PresetCard(
    preset: QuickPreset,
    enabled: Boolean,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.width(196.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = if (preset.hasPerZoneDurations) "Custom times" else "${preset.durationMinutes}m / zone",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Run preset",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = preset.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Zones ${preset.zoneIds.joinToString(", ")} · ${preset.totalMinutes}m total",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NextUpCard(
    schedule: NetroSchedule?,
    sameDayMoreCount: Int,
    zoneName: String?,
    isStandby: Boolean,
    schedulesError: String?,
    isBusy: Boolean,
    onResumeController: () -> Unit,
    onRetry: () -> Unit,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        when {
            schedulesError != null -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Couldn't load schedules: $schedulesError",
                        style = MaterialTheme.typography.bodySmall,
                        color = StopRed,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRetry) { Text("Retry") }
                }
            }
            schedule == null && isStandby -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PauseCircle,
                            contentDescription = null,
                            tint = StandbyAmber
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Controller is in Standby",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Netro pauses and hides upcoming schedules while in Standby. Resume to restore your schedule.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onResumeController,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Resume Controller")
                    }
                }
            }
            schedule == null -> {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "No upcoming watering scheduled in the next 30 days (check if a Rain Delay is active).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = zoneName ?: "Zone ${schedule.zone}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${NetroTimeUtils.friendlyDateHeader(schedule.localDate)} · ${NetroTimeUtils.formatShortTime(schedule.localStartTime)} – ${NetroTimeUtils.formatShortTime(schedule.localEndTime)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (sameDayMoreCount > 0) {
                                Text(
                                    text = "+$sameDayMoreCount more zone${if (sameDayMoreCount == 1) "" else "s"} that day",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${NetroTimeUtils.durationMinutes(schedule)} min",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZonesQuickGrid(
    zones: List<NetroZone>,
    uiState: NetroUiState,
    onZoneClick: (NetroZone) -> Unit
) {
    val executingZone = uiState.executingSchedule?.zone
    val rows = zones.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { zone ->
                    val isWatering = executingZone == zone.ith
                    val moisture = uiState.latestMoistureByZone[zone.ith]?.moisture
                    val moistureColor = when {
                        moisture == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        moisture < 25 -> DryOrange
                        moisture < 55 -> StandbyAmber
                        else -> OnlineGreen
                    }
                    ElevatedCard(
                        onClick = { onZoneClick(zone) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = if (isWatering) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = ZoneIconMapper.iconFor(uiState.zoneIcon(zone.ith)),
                                        contentDescription = null,
                                        tint = if (isWatering) WateringBlueDeep else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Z${zone.ith}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isWatering) WateringBlueDeep else MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (isWatering) {
                                    Text(
                                        text = "RUNNING",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = WateringBlueDeep
                                    )
                                } else if (moisture != null) {
                                    Text(
                                        text = "$moisture%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = moistureColor
                                    )
                                }
                            }
                            Text(
                                text = uiState.zoneDisplayName(zone.ith),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (zone.enabled) "Tap to water" else "Disabled",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LocalRainSyncCard(
    forecast: DailyForecast,
    locationName: String,
    isBusy: Boolean,
    onSyncRain: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HydroSecondary.copy(alpha = 0.14f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudUpload,
                contentDescription = null,
                tint = HydroSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${String.format(Locale.US, "%.1f", forecast.rainMm)} mm local rain detected",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$locationName · Report to Netro so schedules adjust",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onSyncRain,
                enabled = !isBusy,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Sync Rain", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SmartAdvisorHomeCard(
    plan: WateringAdvisorPlan?,
    isLoading: Boolean,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "AI Watering Advisor",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (plan != null) {
                    val today = plan.forecast.firstOrNull()
                    val color = heatTierColor(plan.heatTier)
                    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
                        Text(
                            text = buildString {
                                append(plan.heatTier.label)
                                if (today != null) append(" · ${today.tempMaxC.roundToInt()}°C")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = color,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (plan == null && isLoading) {
                Text(
                    text = "Analyzing 7-day temperatures & ET₀ evaporation...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (plan != null) {
                Text(
                    text = plan.headline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Best time: ${plan.bestWindowLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "View 7-day plan →",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
