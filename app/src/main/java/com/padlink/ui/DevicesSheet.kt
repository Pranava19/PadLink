package com.padlink.ui

import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.transport.bt.HidState
import com.padlink.ui.theme.PadLinkColors
import java.util.Locale

@Composable
fun DevicesSheet(
    btHidState: HidState,
    adapterEnabled: Boolean,
    isHidRegistered: Boolean,
    lastError: String?,
    pairedDevices: List<BluetoothDevice>,
    sensitivity: Float,
    scrollSpeed: Float,
    tapToClick: Boolean,
    naturalScroll: Boolean,
    hapticFeedback: Boolean,
    scrollTickHaptics: Boolean,
    leftHandedMode: Boolean,
    pointerAcceleration: Boolean,
    onDiscoverable: () -> Unit,
    onConnectBt: (BluetoothDevice) -> Unit,
    onDisconnectBt: () -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onScrollSpeedChange: (Float) -> Unit,
    onTapToClickChange: (Boolean) -> Unit,
    onNaturalScrollChange: (Boolean) -> Unit,
    onHapticFeedbackChange: (Boolean) -> Unit,
    onScrollTickHapticsChange: (Boolean) -> Unit,
    onLeftHandedModeChange: (Boolean) -> Unit,
    onPointerAccelerationChange: (Boolean) -> Unit,
    onOpenMacroPad: () -> Unit,
    onOpenAdvancedSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var cursorSlider by remember { mutableFloatStateOf(sensitivity) }
    var scrollSlider by remember { mutableFloatStateOf(scrollSpeed) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var switchingAddress by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sensitivity) { cursorSlider = sensitivity }
    LaunchedEffect(scrollSpeed) { scrollSlider = scrollSpeed }
    LaunchedEffect(btHidState) {
        if (btHidState is HidState.Connected || btHidState is HidState.Unavailable) {
            switchingAddress = null
        }
    }

    val btBadgeColor = when (btHidState) {
        is HidState.Connected -> PadLinkColors.StatusBtCyan
        is HidState.Connecting, HidState.Registered -> PadLinkColors.StatusAmber
        else -> PadLinkColors.StatusSlate
    }
    val btBadgeText = when (btHidState) {
        is HidState.Connected -> "Connected"
        is HidState.Connecting -> "Connecting"
        HidState.Registered -> "Ready"
        HidState.Idle -> "Initializing"
        is HidState.Unavailable -> "Unavailable"
    }
    val btDetailText = when (btHidState) {
        is HidState.Unavailable -> btHidState.reason
        HidState.Idle -> "Preparing Bluetooth HID profile…"
        HidState.Registered -> "Pair your host or tap a saved device below."
        is HidState.Connecting -> "Connecting to ${safeBtDeviceLabel(btHidState.device)}…"
        is HidState.Connected -> safeBtDeviceLabel(btHidState.device)
    }

    val connectedAddress = (btHidState as? HidState.Connected)?.let {
        try { it.device.address } catch (_: Exception) { null }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PadLinkColors.BgGraphite,
        titleContentColor = PadLinkColors.TextPrimary,
        textContentColor = PadLinkColors.TextSecondary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Devices & Settings",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PadLinkColors.TextPrimary
                )
                TextButton(onClick = onOpenAdvancedSettings) {
                    Text("More", color = PadLinkColors.StatusBtCyan, fontSize = 12.sp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Bluetooth HID Multi-Device Quick Switch Card
                CardContainer {
                    CardHeader("Bluetooth HID", btBadgeText, btBadgeColor)
                    Text(text = btDetailText, fontSize = 12.sp, color = PadLinkColors.TextSecondary)

                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PadLinkColors.KeycapElevated,
                            contentColor = PadLinkColors.TextPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        onClick = onDiscoverable
                    ) {
                        Text("Discoverable (2 min)", fontSize = 12.sp)
                    }

                    if (btHidState is HidState.Connected || btHidState is HidState.Connecting) {
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            onClick = onDisconnectBt
                        ) {
                            Text("Disconnect", fontSize = 12.sp, color = PadLinkColors.TextPrimary)
                        }
                    }

                    if (pairedDevices.isNotEmpty()) {
                        HorizontalDivider(color = PadLinkColors.HairlineBorder, thickness = 1.dp)
                        Text(
                            text = "Paired Devices (1-Tap Switch)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = PadLinkColors.TextSecondary
                        )
                        pairedDevices.forEach { device ->
                            val devAddr = try { device.address } catch (_: Exception) { null }
                            val isActive = devAddr != null && devAddr == connectedAddress
                            val isSwitching = devAddr != null && devAddr == switchingAddress
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isActive) PadLinkColors.KeycapActiveBg else Color.Transparent,
                                    contentColor = if (isActive) PadLinkColors.StatusBtCyan else PadLinkColors.TextPrimary
                                ),
                                onClick = {
                                    if (!isActive) {
                                        switchingAddress = devAddr
                                        onConnectBt(device)
                                    }
                                }
                            ) {
                                val prefix = when {
                                    isActive -> "● Connected · "
                                    isSwitching -> "Switching… · "
                                    else -> "Switch · "
                                }
                                Text(
                                    text = prefix + safeBtDeviceLabel(device),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Text(
                        text = "Connect from here—don't tap your host inside Android Bluetooth settings.",
                        fontSize = 11.sp,
                        color = PadLinkColors.TextSecondary
                    )
                }

                // Macro Pad Quick Entry (keeps main trackpad uncluttered)
                CardContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Macro Pad (3×2)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PadLinkColors.TextPrimary
                            )
                            Text(
                                text = "6 customizable shortcuts",
                                fontSize = 11.sp,
                                color = PadLinkColors.TextSecondary
                            )
                        }
                        Button(
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PadLinkColors.KeycapElevated,
                                contentColor = PadLinkColors.StatusBtCyan
                            ),
                            shape = RoundedCornerShape(10.dp),
                            onClick = onOpenMacroPad
                        ) {
                            Text("Open", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Expandable Diagnostics Card
                CardContainer {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDiagnostics = !showDiagnostics },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Diagnostics",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PadLinkColors.TextPrimary
                        )
                        Text(
                            text = if (showDiagnostics) "Hide" else "Show",
                            fontSize = 11.sp,
                            color = PadLinkColors.StatusBtCyan
                        )
                    }
                    if (showDiagnostics) {
                        Text(
                            text = "Adapter: ${if (adapterEnabled) "Enabled" else "Disabled"}",
                            fontSize = 11.sp,
                            color = PadLinkColors.TextSecondary
                        )
                        Text(
                            text = "HID Registered: ${if (isHidRegistered) "Yes" else "No"}",
                            fontSize = 11.sp,
                            color = PadLinkColors.TextSecondary
                        )
                        Text(
                            text = String.format(Locale.US, "Cursor speed: %.1fx", sensitivity),
                            fontSize = 11.sp,
                            color = PadLinkColors.TextSecondary
                        )
                        Text(
                            text = "Last error: ${lastError ?: "None"}",
                            fontSize = 11.sp,
                            color = if (lastError != null) PadLinkColors.StatusAmber else PadLinkColors.TextSecondary
                        )
                    }
                }

                // Quick Preferences Card
                CardContainer {
                    Text(
                        text = "Quick Preferences",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PadLinkColors.TextPrimary
                    )

                    Text(
                        text = String.format(Locale.US, "Cursor speed · %.1fx", cursorSlider),
                        fontSize = 12.sp,
                        color = PadLinkColors.TextSecondary
                    )
                    Slider(
                        value = cursorSlider,
                        onValueChange = { cursorSlider = it },
                        onValueChangeFinished = { onSensitivityChange(cursorSlider) },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = PadLinkColors.StatusBtCyan,
                            activeTrackColor = PadLinkColors.StatusBtCyan,
                            inactiveTrackColor = PadLinkColors.HairlineBorder
                        )
                    )

                    Text(
                        text = String.format(Locale.US, "Scroll speed · %.1fx", scrollSlider),
                        fontSize = 12.sp,
                        color = PadLinkColors.TextSecondary
                    )
                    Slider(
                        value = scrollSlider,
                        onValueChange = { scrollSlider = it },
                        onValueChangeFinished = { onScrollSpeedChange(scrollSlider) },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = PadLinkColors.StatusBtCyan,
                            activeTrackColor = PadLinkColors.StatusBtCyan,
                            inactiveTrackColor = PadLinkColors.HairlineBorder
                        )
                    )

                    ToggleRow("Tap to click", tapToClick, onTapToClickChange)
                    ToggleRow("Natural scroll", naturalScroll, onNaturalScrollChange)
                    ToggleRow("Tap haptics", hapticFeedback, onHapticFeedbackChange)
                    ToggleRow("Scroll tick haptics", scrollTickHaptics, onScrollTickHapticsChange)
                    ToggleRow("Left-handed mode", leftHandedMode, onLeftHandedModeChange)
                    ToggleRow("Pointer acceleration", pointerAcceleration, onPointerAccelerationChange)
                }

                // About / Privacy Card
                CardContainer {
                    Text(
                        text = "Local-only input · Optional GitHub update check · No cloud or telemetry",
                        fontSize = 11.sp,
                        color = PadLinkColors.TextSecondary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = PadLinkColors.StatusBtCyan)
            }
        }
    )
}

@Composable
private fun CardContainer(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PadLinkColors.SurfaceMatte)
            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content()
    }
}

@Composable
private fun CardHeader(title: String, badge: String, dotColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = PadLinkColors.TextPrimary
        )
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(PadLinkColors.BgGraphite)
                .border(1.dp, PadLinkColors.HairlineBorder, CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = badge,
                color = PadLinkColors.TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = PadLinkColors.TextPrimary, fontSize = 12.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PadLinkColors.BgGraphite,
                checkedTrackColor = PadLinkColors.StatusBtCyan,
                uncheckedThumbColor = PadLinkColors.TextSecondary,
                uncheckedTrackColor = PadLinkColors.BgGraphite,
                uncheckedBorderColor = PadLinkColors.HairlineBorder
            )
        )
    }
}

internal fun safeBtDeviceLabel(device: BluetoothDevice): String {
    return try {
        val name = device.name
        if (!name.isNullOrBlank()) "$name (${device.address})" else device.address
    } catch (_: SecurityException) {
        "Bluetooth device"
    } catch (_: Exception) {
        "Bluetooth device"
    }
}
