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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netroretic.app.data.model.NetroZone
import com.netroretic.app.data.model.ZoneIconType
import com.netroretic.app.ui.NetroUiState
import com.netroretic.app.ui.theme.DryOrange
import com.netroretic.app.ui.theme.OnlineGreen
import com.netroretic.app.ui.theme.StandbyAmber
import com.netroretic.app.ui.theme.StopRed
import com.netroretic.app.ui.theme.WateringBlue
import com.netroretic.app.ui.util.ZoneIconMapper

@Composable
fun ZonesScreen(
    uiState: NetroUiState,
    onQuickRun: (zone: NetroZone, minutes: Int) -> Unit,
    onOpenCustomRun: (zone: NetroZone) -> Unit,
    onOpenMultiZoneSheet: () -> Unit,
    onRenameZone: (zone: NetroZone) -> Unit,
    onStopWatering: () -> Unit
) {
    val zones = uiState.device?.zones.orEmpty()
    val executingZone = uiState.executingSchedule?.zone

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reticulation Zones",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap a duration to water immediately, or rename zones locally",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            FilledTonalButton(
                onClick = onOpenMultiZoneSheet,
                enabled = zones.isNotEmpty() && !uiState.isActionInProgress,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Multi-Zone Run / Save Quick Preset")
            }
        }

        items(zones, key = { it.ith }) { zone ->
            val isWatering = executingZone == zone.ith
            val moisture = uiState.latestMoistureByZone[zone.ith]?.moisture
            ZoneControlCard(
                zone = zone,
                displayName = uiState.zoneDisplayName(zone.ith),
                iconType = uiState.zoneIcon(zone.ith),
                isWatering = isWatering,
                moisture = moisture,
                isBusy = uiState.isActionInProgress,
                onQuickRun = { mins -> onQuickRun(zone, mins) },
                onOpenCustomRun = { onOpenCustomRun(zone) },
                onRename = { onRenameZone(zone) },
                onStopWatering = onStopWatering
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ZoneControlCard(
    zone: NetroZone,
    displayName: String,
    iconType: ZoneIconType,
    isWatering: Boolean,
    moisture: Int?,
    isBusy: Boolean,
    onQuickRun: (Int) -> Unit,
    onOpenCustomRun: () -> Unit,
    onRename: () -> Unit,
    onStopWatering: () -> Unit
) {
    val moistureColor = when {
        moisture == null -> MaterialTheme.colorScheme.onSurfaceVariant
        moisture < 25 -> DryOrange
        moisture < 55 -> StandbyAmber
        else -> OnlineGreen
    }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isWatering) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isWatering) WateringBlue else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isWatering) {
                        Icon(
                            imageVector = Icons.Rounded.WaterDrop,
                            contentDescription = null,
                            tint = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = ZoneIconMapper.iconFor(iconType),
                            contentDescription = iconType.label,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = onRename,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Rename zone",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append("Zone ${zone.ith} · ${zone.smart}")
                            if (!zone.enabled) append(" · Disabled")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isWatering) {
                    Surface(
                        color = WateringBlue,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "WATERING",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else if (moisture != null) {
                    Surface(
                        color = moistureColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "$moisture% moist",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = moistureColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (isWatering) {
                Button(
                    onClick = onStopWatering,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = StopRed, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Stop Watering", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onQuickRun(5) },
                        enabled = zone.enabled && !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("5m", fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalButton(
                        onClick = { onQuickRun(10) },
                        enabled = zone.enabled && !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("10m", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onOpenCustomRun,
                        enabled = zone.enabled && !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1.25f)
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Custom")
                    }
                }
            }
        }
    }
}
