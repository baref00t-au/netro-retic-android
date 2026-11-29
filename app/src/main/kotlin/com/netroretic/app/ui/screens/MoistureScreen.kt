package com.netroretic.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netroretic.app.data.model.NetroMoisture
import com.netroretic.app.data.model.NetroZone
import com.netroretic.app.data.model.WhispererSnapshot
import com.netroretic.app.data.model.ZoneIconType
import com.netroretic.app.ui.NetroUiState
import com.netroretic.app.ui.theme.DryOrange
import com.netroretic.app.ui.theme.HydroSecondary
import com.netroretic.app.ui.theme.OnlineGreen
import com.netroretic.app.ui.theme.StandbyAmber
import com.netroretic.app.ui.theme.StopRed
import com.netroretic.app.ui.util.NetroTimeUtils
import com.netroretic.app.ui.util.ZoneIconMapper
import java.util.Locale

@Composable
fun MoistureScreen(
    uiState: NetroUiState,
    onAdjustMoisture: (zone: NetroZone, currentMoisture: Int) -> Unit,
    onOpenWeatherReport: () -> Unit
) {
    val zones = uiState.device?.zones.orEmpty()
    val historyByZone = remember(uiState.moistures) {
        uiState.moistures
            .groupBy { it.zone }
            .mapValues { (_, list) -> list.sortedBy { it.date }.takeLast(7) }
    }
    val latestValues = uiState.latestMoistureByZone.values.map { it.moisture }
    val avgMoisture = if (latestValues.isNotEmpty()) latestValues.average().toInt() else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Soil Moisture & Weather",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "7-day estimated soil moisture, Whisperer sensors & weather sync",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            ElevatedCard(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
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
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(HydroSecondary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Opacity,
                                contentDescription = null,
                                tint = HydroSecondary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (avgMoisture != null) "Garden Avg: $avgMoisture%" else "Moisture Summary",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Sync local rain (${uiState.settings.weatherLocation.name}) to Netro.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onOpenWeatherReport,
                        enabled = !uiState.isActionInProgress,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.CloudQueue, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Weather")
                    }
                }
            }
        }

        if (uiState.whisperers.isNotEmpty()) {
            item {
                Text(
                    text = "Whisperer Soil Sensors",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(uiState.whisperers, key = { it.profileId }) { sensor ->
                WhispererSensorCard(sensor = sensor)
            }
        }

        items(zones, key = { it.ith }) { zone ->
            val history = historyByZone[zone.ith].orEmpty()
            val latest = history.lastOrNull()?.moisture ?: 0
            ZoneMoistureCard(
                zone = zone,
                displayName = uiState.zoneDisplayName(zone.ith),
                iconType = uiState.zoneIcon(zone.ith),
                latestMoisture = latest,
                history = history,
                isBusy = uiState.isActionInProgress,
                onAdjust = { onAdjustMoisture(zone, latest) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun WhispererSensorCard(sensor: WhispererSnapshot) {
    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Sensors,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = sensor.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                sensor.latest?.batteryLevel?.let { bat ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryStd,
                            contentDescription = "Battery",
                            modifier = Modifier.size(16.dp),
                            tint = if (bat < 20) StopRed else OnlineGreen
                        )
                        Text(
                            text = "$bat%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val latest = sensor.latest
            when {
                sensor.error != null -> {
                    Text(
                        text = sensor.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = StopRed
                    )
                }
                latest == null -> {
                    Text(
                        text = "No recent readings in the last 48 hours.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SensorMetricPill(
                            icon = Icons.Rounded.Opacity,
                            label = "Moisture",
                            value = "${latest.moisture}%"
                        )
                        SensorMetricPill(
                            icon = Icons.Rounded.DeviceThermostat,
                            label = "Temp",
                            value = String.format(Locale.US, "%.1f°C", latest.celsius)
                        )
                        SensorMetricPill(
                            icon = Icons.Rounded.WbSunny,
                            label = "Sunlight",
                            value = String.format(Locale.US, "%.1f klux", latest.sunlight)
                        )
                    }
                    Text(
                        text = "Last reading: ${NetroTimeUtils.friendlyDateHeader(latest.localDate)} ${NetroTimeUtils.formatShortTime(latest.localTime)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorMetricPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ZoneMoistureCard(
    zone: NetroZone,
    displayName: String,
    iconType: ZoneIconType,
    latestMoisture: Int,
    history: List<NetroMoisture>,
    isBusy: Boolean,
    onAdjust: () -> Unit
) {
    val (statusLabel, barColor) = when {
        latestMoisture < 25 -> "Dry" to DryOrange
        latestMoisture < 55 -> "Moderate" to StandbyAmber
        else -> "Healthy" to OnlineGreen
    }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = ZoneIconMapper.iconFor(iconType),
                        contentDescription = iconType.label,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Zone ${zone.ith}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                color = barColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "$statusLabel · $latestMoisture%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = barColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = onAdjust,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Adjust")
                }
            }

            LinearProgressIndicator(
                progress = { (latestMoisture.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            if (history.isNotEmpty()) {
                MoistureHistoryBars(history = history)
            }
        }
    }
}

@Composable
private fun MoistureHistoryBars(history: List<NetroMoisture>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        history.forEach { entry ->
            val pct = entry.moisture.coerceIn(0, 100)
            val color = when {
                pct < 25 -> DryOrange
                pct < 55 -> StandbyAmber
                else -> OnlineGreen
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = "$pct",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.65f)
                        .height(((pct / 100f) * 32f).coerceAtLeast(4f).dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(color.copy(alpha = 0.85f))
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = NetroTimeUtils.shortDayLabel(entry.date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
