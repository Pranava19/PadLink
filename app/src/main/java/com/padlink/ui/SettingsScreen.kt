package com.padlink.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.core.input.KeyMap
import com.padlink.core.transport.TransportMode
import java.util.Locale

private val SettingsBg = Color(0xFF121316)
private val SettingsBar = Color(0xFF1C1E22)
private val SettingsChipBg = Color(0xFF252830)
private val SettingsActiveBg = Color(0xFF2D4A66)
private val SettingsBorder = Color(0xFF2E323A)
private val SettingsText = Color(0xFFE8EAED)
private val SettingsHint = Color(0xFF9AA0A6)
private val SettingsAccent = Color(0xFF64B5F6)
private val SettingsError = Color(0xFFEF5350)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    transportMode: TransportMode,
    sensitivity: Float,
    quickKeys: List<String>,
    draftMode: Boolean,
    onSelectTransportMode: (TransportMode) -> Unit,
    onReconnectUsb: () -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onQuickKeysChange: (List<String>) -> Unit,
    onDraftModeChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var newKeyInput by remember { mutableStateOf("") }
    var keyError by remember { mutableStateOf<String?>(null) }
    var sliderSensitivity by remember { mutableFloatStateOf(sensitivity) }
    LaunchedEffect(sensitivity) {
        sliderSensitivity = sensitivity
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SettingsBg
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SettingsBar)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Settings",
                    color = SettingsText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onBack) {
                    Text(text = "Done", color = SettingsAccent)
                }
            }

            HorizontalDivider(color = SettingsBorder, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Transport mode
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Transport Mode",
                        color = SettingsText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(SettingsChipBg)
                            .border(1.dp, SettingsBorder, RoundedCornerShape(8.dp))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TransportMode.entries.forEach { mode ->
                            val label = when (mode) {
                                TransportMode.AUTO -> "AUTO"
                                TransportMode.BLUETOOTH -> "BLUETOOTH"
                                TransportMode.USB -> "USB"
                            }
                            SettingsSegment(
                                label = label,
                                selected = transportMode == mode,
                                onClick = { onSelectTransportMode(mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (transportMode == TransportMode.USB || transportMode == TransportMode.AUTO) {
                        OutlinedButton(
                            onClick = onReconnectUsb,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = "Reconnect USB", color = SettingsText)
                        }
                    }
                }

                HorizontalDivider(color = SettingsBorder, thickness = 1.dp)

                // Default pointer sensitivity
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "Default Pointer Sensitivity (%.1fx)",
                            sliderSensitivity
                        ),
                        color = SettingsText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = sliderSensitivity,
                        onValueChange = { sliderSensitivity = it },
                        onValueChangeFinished = { onSensitivityChange(sliderSensitivity) },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = SettingsAccent,
                            activeTrackColor = SettingsAccent,
                            inactiveTrackColor = SettingsBorder
                        )
                    )
                }

                HorizontalDivider(color = SettingsBorder, thickness = 1.dp)

                // Quick Keys customization
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quick Keys",
                        color = SettingsText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (quickKeys.isEmpty()) {
                        Text(text = "No custom keys pinned.", color = SettingsHint, fontSize = 12.sp)
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickKeys.forEachIndexed { index, keyLabel ->
                                Row(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(SettingsChipBg)
                                        .border(1.dp, SettingsBorder, RoundedCornerShape(8.dp))
                                        .padding(start = 12.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = keyLabel,
                                        color = SettingsText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable {
                                                onQuickKeysChange(
                                                    quickKeys.filterIndexed { i, _ -> i != index }
                                                )
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "×",
                                            color = SettingsHint,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newKeyInput,
                            onValueChange = { value ->
                                newKeyInput = value.take(1)
                                keyError = null
                            },
                            singleLine = true,
                            placeholder = { Text("Char (e.g. /)", color = SettingsHint) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = SettingsText,
                                unfocusedTextColor = SettingsText,
                                focusedBorderColor = SettingsAccent,
                                unfocusedBorderColor = SettingsBorder,
                                cursorColor = SettingsAccent
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val ch = newKeyInput.firstOrNull()
                                when {
                                    ch == null -> keyError = "Enter a single character."
                                    KeyMap.charToStroke(ch) == null ->
                                        keyError = "Unsupported character."
                                    quickKeys.any { it == ch.toString() } ->
                                        keyError = "Key already pinned."
                                    else -> {
                                        onQuickKeysChange(quickKeys + ch.toString())
                                        newKeyInput = ""
                                        keyError = null
                                    }
                                }
                            }
                        ) {
                            Text("Add")
                        }
                    }
                    if (keyError != null) {
                        Text(text = keyError!!, color = SettingsError, fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = SettingsBorder, thickness = 1.dp)

                // Typing panel default mode
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Typing Panel Default Mode",
                        color = SettingsText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(SettingsChipBg)
                            .border(1.dp, SettingsBorder, RoundedCornerShape(8.dp))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SettingsSegment(
                            label = "Draft & Send",
                            selected = draftMode,
                            onClick = { onDraftModeChange(true) },
                            modifier = Modifier.weight(1f)
                        )
                        SettingsSegment(
                            label = "Live Mirror",
                            selected = !draftMode,
                            onClick = { onDraftModeChange(false) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) SettingsActiveBg else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) SettingsAccent else SettingsHint,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
