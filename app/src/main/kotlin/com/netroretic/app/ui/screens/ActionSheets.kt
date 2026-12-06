package com.netroretic.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.netroretic.app.BuildConfig
import com.netroretic.app.data.model.AppThemeMode
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.NetroZone
import com.netroretic.app.data.model.QuickPreset
import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.data.model.WeatherLocation
import com.netroretic.app.data.model.ZoneIconType
import com.netroretic.app.ui.AppUpdateUiState
import com.netroretic.app.ui.LocalWeatherUiState
import com.netroretic.app.ui.NetroUiState
import com.netroretic.app.ui.theme.OnlineGreen
import com.netroretic.app.ui.theme.StopRed
import com.netroretic.app.ui.util.ZoneIconMapper
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RunZoneBottomSheet(
    zone: NetroZone,
    displayName: String,
    onDismiss: () -> Unit,
    onStart: (durationMinutes: Int, delayMinutes: Int) -> Unit
) {
    var duration by remember { mutableIntStateOf(10) }
    var delayMinutes by remember { mutableIntStateOf(0) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Water $displayName",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Zone ${zone.ith} · Manual run",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Duration", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "$duration min",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 5, 10, 15, 20, 30).forEach { presetMin ->
                        FilterChip(
                            selected = duration == presetMin,
                            onClick = { duration = presetMin },
                            label = { Text("${presetMin}m") }
                        )
                    }
                }
                Slider(
                    value = duration.toFloat(),
                    onValueChange = { duration = it.roundToInt().coerceIn(1, 60) },
                    valueRange = 1f..60f
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Start delay", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Now", 5 to "+5m", 15 to "+15m", 30 to "+30m", 60 to "+1h").forEach { (mins, label) ->
                        FilterChip(
                            selected = delayMinutes == mins,
                            onClick = { delayMinutes = mins },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onStart(duration, delayMinutes)
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                val delayNote = if (delayMinutes > 0) " in ${delayMinutes}m" else " Now"
                Text("Start $duration min$delayNote", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiZonePresetSheet(
    zones: List<NetroZone>,
    zoneNameResolver: (Int) -> String,
    onDismiss: () -> Unit,
    onRunNow: (zoneDurationsOrdered: List<Pair<Int, Int>>) -> Unit,
    onSavePreset: (name: String, zoneIds: List<Int>, durationMinutes: Int, zoneDurations: Map<Int, Int>) -> Unit
) {
    val selected = remember { mutableStateListOf<Int>().apply { addAll(zones.filter { it.enabled }.map { it.ith }) } }
    var duration by remember { mutableIntStateOf(10) }
    var customPerZone by remember { mutableStateOf(false) }
    val perZoneDurations = remember {
        mutableStateMapOf<Int, Int>().apply {
            zones.forEach { put(it.ith, 10) }
        }
    }
    var presetName by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val sortedSelected = selected.sorted()
    val totalMinutes = if (customPerZone) {
        sortedSelected.sumOf { (perZoneDurations[it] ?: duration).coerceIn(1, 60) }
    } else {
        sortedSelected.size * duration
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Multi-Zone Run & Presets",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Text("Select zones", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                zones.forEach { z ->
                    val isChecked = selected.contains(z.ith)
                    FilterChip(
                        selected = isChecked,
                        onClick = {
                            if (isChecked) selected.remove(z.ith) else selected.add(z.ith)
                        },
                        label = { Text("${z.ith}. ${zoneNameResolver(z.ith)}") }
                    )
                }
            }

            SettingSwitchRow(
                title = "Different duration per zone",
                subtitle = "Set individual minutes for each selected zone",
                checked = customPerZone,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        sortedSelected.forEach { z ->
                            if (!perZoneDurations.containsKey(z)) perZoneDurations[z] = duration
                        }
                    }
                    customPerZone = enabled
                }
            )

            if (!customPerZone) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Minutes per zone", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "$duration min (${totalMinutes}m total)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = duration.toFloat(),
                    onValueChange = {
                        duration = it.roundToInt().coerceIn(1, 60)
                        sortedSelected.forEach { z -> perZoneDurations[z] = duration }
                    },
                    valueRange = 1f..60f
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Per-zone runtimes", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${totalMinutes}m total",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sortedSelected.forEach { zIth ->
                        val mins = perZoneDurations[zIth] ?: duration
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Z$zIth · ${zoneNameResolver(zIth)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { perZoneDurations[zIth] = (mins - 1).coerceAtLeast(1) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                                    }
                                    Text(
                                        text = "${mins}m",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    )
                                    IconButton(
                                        onClick = { perZoneDurations[zIth] = (mins + 1).coerceAtMost(60) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Increase")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = presetName,
                onValueChange = { presetName = it },
                label = { Text("Preset name (optional, to save)") },
                placeholder = { Text("e.g., Summer Lawn & Veggies") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val durMap = if (customPerZone) {
                            sortedSelected.associateWith { (perZoneDurations[it] ?: duration).coerceIn(1, 60) }
                        } else emptyMap()
                        onSavePreset(
                            presetName.ifBlank { "Zones ${sortedSelected.joinToString(",")}" },
                            sortedSelected,
                            duration,
                            durMap
                        )
                        onDismiss()
                    },
                    enabled = sortedSelected.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Preset")
                }
                Button(
                    onClick = {
                        val ordered = sortedSelected.map { z ->
                            z to if (customPerZone) (perZoneDurations[z] ?: duration).coerceIn(1, 60) else duration
                        }
                        onRunNow(ordered)
                        onDismiss()
                    },
                    enabled = sortedSelected.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Run Now")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RainDelayBottomSheet(
    onDismiss: () -> Unit,
    onApplyDelay: (days: Int) -> Unit
) {
    var selectedDays by remember { mutableIntStateOf(2) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Rain Delay / Skip Watering",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pause scheduled watering across all zones",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1, 2, 3, 5, 7, 14).forEach { days ->
                    FilterChip(
                        selected = selectedDays == days,
                        onClick = { selectedDays = days },
                        label = { Text(if (days == 1) "1 day" else "$days days") }
                    )
                }
            }

            Button(
                onClick = {
                    onApplyDelay(selectedDays)
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Pause for ${if (selectedDays == 1) "1 Day" else "$selectedDays Days"}", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun MoistureAdjustDialog(
    zoneName: String,
    initialMoisture: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var value by remember { mutableFloatStateOf(initialMoisture.coerceIn(0, 100).toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Moisture · $zoneName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${value.roundToInt()}%",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = 0f..100f
                )
                Text(
                    text = "Overrides Netro's estimated soil moisture for this zone (0% = bone dry, 100% = saturated).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(value.roundToInt())
                onDismiss()
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeatherReportDialog(
    currentLocation: WeatherLocation,
    weatherUi: LocalWeatherUiState,
    onFetchLocalWeather: () -> Unit,
    onSearchLocation: (String) -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (condition: WeatherCondition, rainMm: Double?, tempMaxC: Double?, tempMinC: Double?) -> Unit
) {
    var condition by remember { mutableStateOf(WeatherCondition.RAIN) }
    var rainText by remember { mutableStateOf("10") }
    var maxTempText by remember { mutableStateOf("") }
    var minTempText by remember { mutableStateOf("") }
    var showLocationPicker by remember { mutableStateOf(false) }
    var locationQuery by remember { mutableStateOf("") }

    LaunchedEffect(weatherUi.summary) {
        val summary = weatherUi.summary ?: return@LaunchedEffect
        condition = summary.condition
        rainText = String.format(Locale.US, "%.1f", summary.rainMm)
        maxTempText = String.format(Locale.US, "%.1f", summary.tempMaxC)
        minTempText = String.format(Locale.US, "%.1f", summary.tempMinC)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report Local Weather") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = currentLocation.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            TextButton(onClick = { showLocationPicker = !showLocationPicker }) {
                                Text(if (showLocationPicker) "Done" else "Change")
                            }
                        }

                        if (showLocationPicker) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = locationQuery,
                                    onValueChange = { locationQuery = it },
                                    placeholder = { Text("Suburb or city...") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onSearchLocation(locationQuery) },
                                    enabled = locationQuery.trim().length >= 2 && !weatherUi.isSearchingLocations
                                ) {
                                    if (weatherUi.isSearchingLocations) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Search, contentDescription = "Search suburb")
                                    }
                                }
                            }
                            weatherUi.locationResults.forEach { place ->
                                TextButton(
                                    onClick = {
                                        onSelectLocation(place)
                                        showLocationPicker = false
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(place.name, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = onFetchLocalWeather,
                            enabled = !weatherUi.isLoading,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (weatherUi.isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Fetching Open-Meteo...")
                            } else {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Auto-Fill Today's Weather")
                            }
                        }

                        weatherUi.summary?.let { s ->
                            Text(
                                text = "Loaded: ${s.description} · ${String.format(Locale.US, "%.1f", s.rainMm)}mm · ${String.format(Locale.US, "%.0f", s.tempMinC)}°–${String.format(Locale.US, "%.0f", s.tempMaxC)}°C",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnlineGreen
                            )
                        }

                        weatherUi.errorMessage?.let { err ->
                            Text(text = err, style = MaterialTheme.typography.labelSmall, color = StopRed)
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeatherCondition.entries.forEach { cond ->
                        FilterChip(
                            selected = condition == cond,
                            onClick = { condition = cond },
                            label = { Text(cond.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = rainText,
                    onValueChange = { rainText = it },
                    label = { Text("Rainfall (mm, optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxTempText,
                        onValueChange = { maxTempText = it },
                        label = { Text("Max °C") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minTempText,
                        onValueChange = { minTempText = it },
                        label = { Text("Min °C") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSubmit(
                    condition,
                    rainText.toDoubleOrNull(),
                    maxTempText.toDoubleOrNull(),
                    minTempText.toDoubleOrNull()
                )
                onDismiss()
            }) {
                Text("Send to Netro")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizeZoneDialog(
    zoneIth: Int,
    currentName: String,
    currentIcon: ZoneIconType,
    currentFlowRateLpm: Double?,
    onDismiss: () -> Unit,
    onSave: (String, ZoneIconType, Double?) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    var selectedIcon by remember { mutableStateOf(currentIcon) }
    var flowRateText by remember {
        mutableStateOf(currentFlowRateLpm?.let { String.format(Locale.US, "%.1f", it) } ?: "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Zone $zoneIth") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Friendly name (saved on phone)") },
                    placeholder = { Text("e.g., Front Lawn") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = flowRateText,
                    onValueChange = { flowRateText = it },
                    label = { Text("Est. flow rate (L/min, optional)") },
                    placeholder = { Text("Default: 12.0 L/min") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Zone icon", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ZoneIconType.entries.forEach { iconType ->
                        FilterChip(
                            selected = selectedIcon == iconType,
                            onClick = { selectedIcon = iconType },
                            leadingIcon = {
                                Icon(
                                    imageVector = ZoneIconMapper.iconFor(iconType),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(iconType.label) }
                        )
                    }
                }
                Text(
                    text = "Leave name blank for Netro's default; flow rate improves litre & water cost estimates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(name, selectedIcon, flowRateText.toDoubleOrNull())
                onDismiss()
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ConfirmQuickRunDialog(
    zoneName: String,
    minutes: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start Watering?") },
        text = {
            Text("Run $zoneName for $minutes minutes right now? (You can disable this prompt in Settings → Safety.)")
        },
        confirmButton = {
            Button(onClick = {
                onConfirm()
                onDismiss()
            }) {
                Text("Start ${minutes}m")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ConfirmPresetDialog(
    preset: QuickPreset,
    zoneNameResolver: (Int) -> String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val zoneLabels = preset.zoneIds.joinToString("\n") { "• Z$it: ${zoneNameResolver(it)} (${preset.durationFor(it)} min)" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Run \"${preset.name}\"?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This will water ${preset.zoneIds.size} zones sequentially (${preset.totalMinutes} min total):",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = zoneLabels,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm()
                onDismiss()
            }) {
                Text("Start Watering")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsBottomSheet(
    uiState: NetroUiState,
    onDismiss: () -> Unit,
    onSaveActiveCredentials: (label: String, apiKey: String, version: NetroApiVersion, demoMode: Boolean) -> Unit,
    onAddController: (label: String, apiKey: String, version: NetroApiVersion) -> Unit,
    onSelectController: (String) -> Unit,
    onDeleteController: (String) -> Unit,
    onAddWhisperer: (label: String, apiKey: String, version: NetroApiVersion) -> Unit,
    onDeleteWhisperer: (String) -> Unit,
    onTestConnection: (apiKey: String, version: NetroApiVersion) -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onConfirmQuickRunChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onWaterCostChange: (Double) -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onWaDigitChange: (Int?) -> Unit,
    onDeletePreset: (String) -> Unit,
    onResetZoneNames: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    val active = uiState.settings.activeController
    var controllerLabel by remember(active.id, active.label) { mutableStateOf(active.label) }
    var apiKey by remember(active.id, active.apiKey) { mutableStateOf(active.apiKey) }
    var apiVersion by remember(active.id, active.apiVersion) { mutableStateOf(active.apiVersion) }
    var demoMode by remember(uiState.settings.demoMode) { mutableStateOf(uiState.settings.demoMode) }
    var showKey by remember { mutableStateOf(false) }

    var waterCostText by remember(uiState.settings.waterCostPerKl) {
        mutableStateOf(String.format(Locale.US, "%.2f", uiState.settings.waterCostPerKl))
    }
    var geminiKeyText by remember(uiState.settings.geminiApiKey) {
        mutableStateOf(uiState.settings.geminiApiKey)
    }
    var showGeminiKey by remember { mutableStateOf(false) }

    var showAddController by remember { mutableStateOf(false) }
    var newCtrlLabel by remember { mutableStateOf("") }
    var newCtrlKey by remember { mutableStateOf("") }
    var newCtrlVersion by remember { mutableStateOf(NetroApiVersion.V2) }

    var showAddWhisperer by remember { mutableStateOf(false) }
    var newSensorLabel by remember { mutableStateOf("") }
    var newSensorKey by remember { mutableStateOf("") }
    var newSensorVersion by remember { mutableStateOf(NetroApiVersion.V2) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // --- Multi-Controller Switcher ---
            if (uiState.settings.controllers.size > 1) {
                Text("Active Controller", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.settings.controllers.forEach { ctrl ->
                        FilterChip(
                            selected = ctrl.id == active.id,
                            onClick = { onSelectController(ctrl.id) },
                            label = { Text(ctrl.label) },
                            trailingIcon = if (uiState.settings.controllers.size > 1) {
                                {
                                    IconButton(
                                        onClick = { onDeleteController(ctrl.id) },
                                        modifier = Modifier.size(18.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove controller", modifier = Modifier.size(14.dp))
                                    }
                                }
                            } else null
                        )
                    }
                }
            }

            OutlinedTextField(
                value = controllerLabel,
                onValueChange = { controllerLabel = it },
                label = { Text("Controller Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Netro API Version", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                NetroApiVersion.entries.forEachIndexed { idx, v ->
                    SegmentedButton(
                        selected = apiVersion == v,
                        onClick = { apiVersion = v },
                        shape = SegmentedButtonDefaults.itemShape(idx, NetroApiVersion.entries.size)
                    ) {
                        Text(if (v == NetroApiVersion.V2) "API v2 (Key)" else "API v1 (Serial)")
                    }
                }
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = {
                    Text(if (apiVersion == NetroApiVersion.V2) "Netro v2 API Key" else "Sprite Serial Number")
                },
                placeholder = {
                    Text(if (apiVersion == NetroApiVersion.V2) "32-character key from netrohome.com" else "e.g., 0123456789ab")
                },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showKey) "Hide key" else "Show key"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onTestConnection(apiKey, apiVersion) },
                    enabled = !uiState.connectionTest.isTesting && apiKey.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (uiState.connectionTest.isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Test")
                }
                Button(
                    onClick = {
                        onSaveActiveCredentials(controllerLabel, apiKey, apiVersion, demoMode)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save & Connect")
                }
            }

            uiState.connectionTest.successMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OnlineGreen.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = OnlineGreen)
                        Spacer(Modifier.width(8.dp))
                        Text(msg, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            uiState.connectionTest.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StopRed.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StopRed)
                        Spacer(Modifier.width(8.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = StopRed)
                    }
                }
            }

            TextButton(onClick = { showAddController = !showAddController }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showAddController) "Cancel Adding Controller" else "Add Second Controller")
            }

            if (showAddController) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newCtrlLabel,
                            onValueChange = { newCtrlLabel = it },
                            label = { Text("Controller name (e.g., Backyard Sprite)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newCtrlKey,
                            onValueChange = { newCtrlKey = it },
                            label = { Text("API Key or Serial Number") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            NetroApiVersion.entries.forEachIndexed { idx, v ->
                                SegmentedButton(
                                    selected = newCtrlVersion == v,
                                    onClick = { newCtrlVersion = v },
                                    shape = SegmentedButtonDefaults.itemShape(idx, NetroApiVersion.entries.size)
                                ) {
                                    Text(v.name)
                                }
                            }
                        }
                        Button(
                            onClick = {
                                onAddController(newCtrlLabel, newCtrlKey, newCtrlVersion)
                                newCtrlLabel = ""
                                newCtrlKey = ""
                                showAddController = false
                            },
                            enabled = newCtrlKey.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Add Controller")
                        }
                    }
                }
            }

            HorizontalDivider()

            // --- Whisperer Soil Sensors ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Whisperer Soil Sensors", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { showAddWhisperer = !showAddWhisperer }) {
                    Text(if (showAddWhisperer) "Cancel" else "+ Add Sensor")
                }
            }

            uiState.settings.whisperers.forEach { sensor ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(sensor.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(sensor.apiVersion.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDeleteWhisperer(sensor.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Remove sensor")
                    }
                }
            }

            if (showAddWhisperer) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newSensorLabel,
                            onValueChange = { newSensorLabel = it },
                            label = { Text("Sensor name (e.g., Front Lawn Whisperer)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newSensorKey,
                            onValueChange = { newSensorKey = it },
                            label = { Text("Whisperer API Key or Serial") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            NetroApiVersion.entries.forEachIndexed { idx, v ->
                                SegmentedButton(
                                    selected = newSensorVersion == v,
                                    onClick = { newSensorVersion = v },
                                    shape = SegmentedButtonDefaults.itemShape(idx, NetroApiVersion.entries.size)
                                ) {
                                    Text(v.name)
                                }
                            }
                        }
                        Button(
                            onClick = {
                                onAddWhisperer(newSensorLabel, newSensorKey, newSensorVersion)
                                newSensorLabel = ""
                                newSensorKey = ""
                                showAddWhisperer = false
                            },
                            enabled = newSensorKey.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Sensor")
                        }
                    }
                }
            }

            HorizontalDivider()

            // --- Appearance & Safety ---
            Text("Appearance & Safety", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                AppThemeMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = uiState.settings.themeMode == mode,
                        onClick = { onThemeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(idx, AppThemeMode.entries.size)
                    ) {
                        Text(mode.label)
                    }
                }
            }

            SettingSwitchRow(
                title = "Confirm quick runs (5m / 10m)",
                subtitle = "Prevents accidental pocket-taps from turning on sprinklers",
                checked = uiState.settings.confirmQuickRun,
                onCheckedChange = onConfirmQuickRunChange
            )

            SettingSwitchRow(
                title = "Active watering notifications",
                subtitle = "Shows live zone with a Quick Stop button in the shade",
                checked = uiState.settings.notificationsEnabled,
                onCheckedChange = onNotificationsChange
            )

            SettingSwitchRow(
                title = "Demo Mode",
                subtitle = "Simulate a 6-zone Sprite & Whisperer sensor safely",
                checked = demoMode,
                onCheckedChange = { demoMode = it }
            )

            HorizontalDivider()

            // --- Smart Advisor, WA Roster & Water Cost ---
            Text("Smart Advisor & Water Cost", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = waterCostText,
                    onValueChange = { waterCostText = it },
                    label = { Text("Water rate ($ / kL)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { waterCostText.toDoubleOrNull()?.let { onWaterCostChange(it) } },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "WA Waterwise roster — last digit of street number (optional)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = uiState.settings.waHouseLastDigit == null,
                        onClick = { onWaDigitChange(null) },
                        label = { Text("Off") }
                    )
                    (0..9).forEach { digit ->
                        FilterChip(
                            selected = uiState.settings.waHouseLastDigit == digit,
                            onClick = { onWaDigitChange(digit) },
                            label = { Text("$digit") }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = geminiKeyText,
                    onValueChange = { geminiKeyText = it },
                    label = { Text("Gemini API Key (optional AI briefing)") },
                    singleLine = true,
                    visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                            Icon(
                                imageVector = if (showGeminiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { onSaveGeminiKey(geminiKeyText) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save")
                }
            }

            uiState.meta?.let { meta ->
                HorizontalDivider()
                Text("API Quota & Diagnostics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Remaining calls today: ${meta.tokenRemaining} / ${meta.tokenLimit}\nQuota resets (UTC): ${meta.tokenReset}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (uiState.settings.presets.isNotEmpty()) {
                HorizontalDivider()
                Text("Saved Quick Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                uiState.settings.presets.forEach { preset ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "Zones ${preset.zoneIds.joinToString(", ")} · ${preset.totalMinutes}m total",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeletePreset(preset.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete preset")
                        }
                    }
                }
            }

            if (uiState.settings.customZoneNames.isNotEmpty() || uiState.settings.zoneIcons.isNotEmpty()) {
                HorizontalDivider()
                FilledTonalButton(
                    onClick = onResetZoneNames,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset Custom Zone Names & Icons")
                }
            }

            HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("App Updates (GitHub)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Installed: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        enabled = !uiState.updateState.isChecking,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (uiState.updateState.isChecking) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Check")
                    }
                }

                uiState.updateState.statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.updateState.availableRelease != null) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                uiState.updateState.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = StopRed
                    )
                }

                uiState.updateState.availableRelease?.let { release ->
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenUpdateDialog()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Install Update v${release.versionName}")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AppUpdateDialog(
    updateState: AppUpdateUiState,
    onDismiss: () -> Unit,
    onDownloadAndInstall: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onInstallDownloaded: () -> Unit,
    onOpenReleasePage: (String) -> Unit
) {
    val release = updateState.availableRelease ?: return
    val sizeLabel = if (release.apkSizeBytes > 0L) {
        String.format(Locale.US, "%.1f MB", release.apkSizeBytes / (1024.0 * 1024.0))
    } else null

    AlertDialog(
        onDismissRequest = { if (!updateState.isDownloading) onDismiss() },
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
        title = { Text("Update Available · v${release.versionName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = buildString {
                        append("Current: v${BuildConfig.VERSION_NAME} → New: v${release.versionName}")
                        if (sizeLabel != null) append(" ($sizeLabel)")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                if (release.releaseNotes.isNotBlank()) {
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (updateState.isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val pct = (updateState.downloadProgress * 100).roundToInt()
                        Text(
                            text = "Downloading APK... $pct%",
                            style = MaterialTheme.typography.labelMedium
                        )
                        LinearProgressIndicator(
                            progress = { updateState.downloadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (updateState.needsInstallPermission) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Allow installing updates",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Android requires enabling \"Allow from this source\" for Netro Retic once. Tap Open Settings, enable it, then return and tap Install.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                onClick = onOpenPermissionSettings,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Open Permission Settings")
                            }
                        }
                    }
                }

                updateState.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = StopRed
                    )
                }
            }
        },
        confirmButton = {
            when {
                release.apkDownloadUrl == null -> {
                    Button(onClick = { onOpenReleasePage(release.releasePageUrl) }) {
                        Text("Open GitHub")
                    }
                }
                updateState.needsInstallPermission || updateState.downloadedApk?.exists() == true -> {
                    Button(
                        onClick = onInstallDownloaded,
                        enabled = !updateState.isDownloading
                    ) {
                        Text("Install APK")
                    }
                }
                else -> {
                    Button(
                        onClick = onDownloadAndInstall,
                        enabled = !updateState.isDownloading
                    ) {
                        Text(if (updateState.isDownloading) "Downloading..." else "Download & Install")
                    }
                }
            }
        },
        dismissButton = {
            if (!updateState.isDownloading) {
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        }
    )
}
