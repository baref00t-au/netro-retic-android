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
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.netroretic.app.data.model.NetroApiVersion
import com.netroretic.app.data.model.NetroZone
import com.netroretic.app.data.model.QuickPreset
import com.netroretic.app.data.model.WeatherCondition
import com.netroretic.app.ui.AppUpdateUiState
import com.netroretic.app.ui.NetroUiState
import com.netroretic.app.ui.theme.OnlineGreen
import com.netroretic.app.ui.theme.StopRed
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
    onRunNow: (zoneIds: List<Int>, durationMinutes: Int) -> Unit,
    onSavePreset: (name: String, zoneIds: List<Int>, durationMinutes: Int) -> Unit
) {
    val selected = remember { mutableStateListOf<Int>().apply { addAll(zones.filter { it.enabled }.map { it.ith }) } }
    var duration by remember { mutableIntStateOf(10) }
    var presetName by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Minutes per zone", style = MaterialTheme.typography.titleSmall)
                Text(
                    "$duration min (${selected.size * duration}m total)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = duration.toFloat(),
                onValueChange = { duration = it.roundToInt().coerceIn(1, 60) },
                valueRange = 1f..60f
            )

            OutlinedTextField(
                value = presetName,
                onValueChange = { presetName = it },
                label = { Text("Preset name (optional, to save)") },
                placeholder = { Text("e.g., Front & Back Lawns") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onSavePreset(
                            presetName.ifBlank { "Zones ${selected.sorted().joinToString(",")}" },
                            selected.sorted(),
                            duration
                        )
                        onDismiss()
                    },
                    enabled = selected.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Preset")
                }
                Button(
                    onClick = {
                        onRunNow(selected.sorted(), duration)
                        onDismiss()
                    },
                    enabled = selected.isNotEmpty(),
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
    onDismiss: () -> Unit,
    onSubmit: (condition: WeatherCondition, rainMm: Double?, tempMaxC: Double?, tempMinC: Double?) -> Unit
) {
    var condition by remember { mutableStateOf(WeatherCondition.RAIN) }
    var rainText by remember { mutableStateOf("10") }
    var maxTempText by remember { mutableStateOf("") }
    var minTempText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report Local Weather") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Feed today's actual conditions to Netro's smart algorithm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                Text("Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RenameZoneDialog(
    zoneIth: Int,
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Zone $zoneIth") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Friendly name (saved on this phone)") },
                    placeholder = { Text("e.g., Front Lawn") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Leave blank to revert to Netro's default zone name.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(name)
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
fun ConfirmPresetDialog(
    preset: QuickPreset,
    zoneNameResolver: (Int) -> String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val zoneLabels = preset.zoneIds.joinToString("\n") { "• Z$it: ${zoneNameResolver(it)} (${preset.durationMinutes} min)" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Run \"${preset.name}\"?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This will water ${preset.zoneIds.size} zones sequentially (${preset.zoneIds.size * preset.durationMinutes} min total):",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    uiState: NetroUiState,
    onDismiss: () -> Unit,
    onSaveCredentials: (apiKey: String, version: NetroApiVersion, demoMode: Boolean) -> Unit,
    onTestConnection: (apiKey: String, version: NetroApiVersion) -> Unit,
    onDeletePreset: (String) -> Unit,
    onResetZoneNames: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    var apiKey by remember(uiState.settings.apiKey) { mutableStateOf(uiState.settings.apiKey) }
    var apiVersion by remember(uiState.settings.apiVersion) { mutableStateOf(uiState.settings.apiVersion) }
    var demoMode by remember(uiState.settings.demoMode) { mutableStateOf(uiState.settings.demoMode) }
    var showKey by remember { mutableStateOf(false) }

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
                text = "Controller Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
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
                    Text("Test Connection")
                }
                Button(
                    onClick = {
                        onSaveCredentials(apiKey, apiVersion, demoMode)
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
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StopRed)
                        Spacer(Modifier.width(8.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = StopRed)
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Demo Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Simulate a 6-zone Sprite safely without triggering real valves",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = demoMode, onCheckedChange = { demoMode = it })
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
                                "Zones ${preset.zoneIds.joinToString(", ")} · ${preset.durationMinutes}m",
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

            if (uiState.settings.customZoneNames.isNotEmpty()) {
                HorizontalDivider()
                FilledTonalButton(
                    onClick = onResetZoneNames,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset All Custom Zone Names")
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
