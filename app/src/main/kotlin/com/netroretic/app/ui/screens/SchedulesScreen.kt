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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netroretic.app.data.model.NetroSchedule
import com.netroretic.app.ui.NetroUiState
import com.netroretic.app.ui.theme.EmeraldPrimary
import com.netroretic.app.ui.theme.HydroSecondary
import com.netroretic.app.ui.theme.OnlineGreen
import com.netroretic.app.ui.theme.StandbyAmber
import com.netroretic.app.ui.theme.WateringBlue
import com.netroretic.app.ui.util.NetroTimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchedulesScreen(
    uiState: NetroUiState,
    onOpenRainDelay: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Upcoming, 1 = History
    var selectedZoneFilter by remember { mutableStateOf<Int?>(null) }

    val baseList = if (selectedTab == 0) uiState.upcomingSchedules else uiState.historySchedules
    val filtered = remember(baseList, selectedZoneFilter) {
        if (selectedZoneFilter == null) baseList else baseList.filter { it.zone == selectedZoneFilter }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { it.localDate }
    }
    val zones = uiState.device?.zones.orEmpty()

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
                Text(
                    text = "Watering Schedule",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(
                    onClick = onOpenRainDelay,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Umbrella, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rain Delay")
                }
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val options = listOf("Upcoming (${uiState.upcomingSchedules.size})", "History (${uiState.historySchedules.size})")
                options.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size)
                    ) {
                        Text(label)
                    }
                }
            }
        }

        if (zones.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedZoneFilter == null,
                            onClick = { selectedZoneFilter = null },
                            label = { Text("All Zones") }
                        )
                    }
                    items(zones, key = { it.ith }) { zone ->
                        FilterChip(
                            selected = selectedZoneFilter == zone.ith,
                            onClick = {
                                selectedZoneFilter = if (selectedZoneFilter == zone.ith) null else zone.ith
                            },
                            label = { Text(uiState.zoneDisplayName(zone.ith)) }
                        )
                    }
                }
            }
        }

        if (grouped.isEmpty()) {
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (selectedTab == 0) "No upcoming schedules" else "No recent history",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Pull down to refresh from your Netro Sprite.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            grouped.forEach { (date, itemsForDate) ->
                item(key = "header_$date") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = NetroTimeUtils.friendlyDateHeader(date),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val totalMins = itemsForDate.sumOf { NetroTimeUtils.durationMinutes(it) }
                        Text(
                            text = "$totalMins min total",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(itemsForDate, key = { "${it.id}_${it.startTime}" }) { schedule ->
                    ScheduleItemCard(
                        schedule = schedule,
                        zoneName = uiState.zoneDisplayName(schedule.zone)
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ScheduleItemCard(
    schedule: NetroSchedule,
    zoneName: String
) {
    val accentColor = when {
        schedule.isExecuting -> WateringBlue
        schedule.source.equals("SMART", ignoreCase = true) -> EmeraldPrimary
        schedule.source.equals("MANUAL", ignoreCase = true) -> HydroSecondary
        else -> OnlineGreen
    }
    val duration = NetroTimeUtils.durationMinutes(schedule)

    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accentColor)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = zoneName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${NetroTimeUtils.formatShortTime(schedule.localStartTime)} – ${NetroTimeUtils.formatShortTime(schedule.localEndTime)} · $duration min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (schedule.isExecuting) "LIVE" else schedule.source.uppercase().ifBlank { "PLAN" },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (schedule.isExecuted) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
