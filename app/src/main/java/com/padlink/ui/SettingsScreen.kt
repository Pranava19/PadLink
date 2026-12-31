package com.padlink.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.BuildConfig
import com.padlink.data.OsMode
import com.padlink.data.ThreeFingerTapAction
import com.padlink.data.TwoFingerTapAction
import com.padlink.ui.theme.PadLinkColors
import java.util.Locale

@Composable
fun SettingsScreen(
    osMode: OsMode,
    sensitivity: Float,
    leftHandedMode: Boolean,
    pointerAcceleration: Boolean,
    twoFingerTapAction: TwoFingerTapAction,
    threeFingerTapAction: ThreeFingerTapAction,
    tapHaptics: Boolean,
    scrollTickHaptics: Boolean,
    keepScreenOn: Boolean,
    oledDimMode: Boolean,
    draftMode: Boolean,
    updateCheckStatus: String?,
    isCheckingUpdates: Boolean,
    onOsModeChange: (OsMode) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onLeftHandedModeChange: (Boolean) -> Unit,
    onPointerAccelerationChange: (Boolean) -> Unit,
    onTwoFingerTapActionChange: (TwoFingerTapAction) -> Unit,
    onThreeFingerTapActionChange: (ThreeFingerTapAction) -> Unit,
    onTapHapticsChange: (Boolean) -> Unit,
    onScrollTickHapticsChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onOledDimModeChange: (Boolean) -> Unit,
    onDraftModeChange: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onShowOnboarding: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sliderSensitivity by remember { mutableFloatStateOf(sensitivity) }
    LaunchedEffect(sensitivity) { sliderSensitivity = sensitivity }

    val bgColor = if (oledDimMode) Color.Black else PadLinkColors.BgGraphite
    val surfaceColor = if (oledDimMode) Color(0xFF0A0B0D) else PadLinkColors.SurfaceMatte
    val dividerColor = if (oledDimMode) Color(0xFF15181E) else PadLinkColors.HairlineBorder

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = bgColor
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
                    .background(surfaceColor)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Settings",
                    color = PadLinkColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onBack) {
                    Text(text = "Done", color = PadLinkColors.StatusBtCyan)
                }
            }

            HorizontalDivider(color = dividerColor, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // OS Shortcut Presets
                SettingsSection("Host OS Preset") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PadLinkColors.BgGraphite)
                            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        OsMode.entries.forEach { mode ->
                            SettingsSegment(
                                label = mode.label,
                                selected = osMode == mode,
                                onClick = { onOsModeChange(mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = when (osMode) {
                            OsMode.WINDOWS -> "Shortcuts use Ctrl, Alt+Tab, Win+Shift+S"
                            OsMode.MACOS -> "Shortcuts use Cmd, Cmd+Tab, Cmd+Shift+4"
                            OsMode.LINUX -> "Shortcuts use Ctrl, Alt+Tab, PrtSc"
                        },
                        color = PadLinkColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }

                // Trackpad & Ergonomics
                SettingsSection("Trackpad & Ergonomics") {
                    Text(
                        text = String.format(Locale.US, "Pointer Sensitivity · %.1fx", sliderSensitivity),
                        color = PadLinkColors.TextPrimary,
                        fontSize = 12.sp
                    )
                    Slider(
                        value = sliderSensitivity,
                        onValueChange = { sliderSensitivity = it },
                        onValueChangeFinished = { onSensitivityChange(sliderSensitivity) },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = PadLinkColors.StatusBtCyan,
                            activeTrackColor = PadLinkColors.StatusBtCyan,
                            inactiveTrackColor = PadLinkColors.HairlineBorder
                        )
                    )
                    SettingsSwitchRow("Pointer acceleration", pointerAcceleration, onPointerAccelerationChange)
                    SettingsSwitchRow("Left-handed mode (scroll on left)", leftHandedMode, onLeftHandedModeChange)
                }

                // Gesture Mapping
                SettingsSection("Gesture Mapping") {
                    Text(text = "Two-finger tap", color = PadLinkColors.TextSecondary, fontSize = 11.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PadLinkColors.BgGraphite)
                            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        TwoFingerTapAction.entries.forEach { action ->
                            SettingsSegment(
                                label = action.label,
                                selected = twoFingerTapAction == action,
                                onClick = { onTwoFingerTapActionChange(action) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(text = "Three-finger tap", color = PadLinkColors.TextSecondary, fontSize = 11.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PadLinkColors.BgGraphite)
                            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        ThreeFingerTapAction.entries.forEach { action ->
                            val shortLabel = when (action) {
                                ThreeFingerTapAction.MIDDLE_CLICK -> "Middle"
                                ThreeFingerTapAction.TASK_VIEW -> "Task View"
                                ThreeFingerTapAction.PLAY_PAUSE -> "Play/Pause"
                            }
                            SettingsSegment(
                                label = shortLabel,
                                selected = threeFingerTapAction == action,
                                onClick = { onThreeFingerTapActionChange(action) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Haptics & Typing
                SettingsSection("Haptics & Display") {
                    SettingsSwitchRow("OLED / Dim mode (pure black)", oledDimMode, onOledDimModeChange)
                    SettingsSwitchRow("Keep screen on", keepScreenOn, onKeepScreenOnChange)
                    SettingsSwitchRow("Tap & button haptics", tapHaptics, onTapHapticsChange)
                    SettingsSwitchRow("Scroll-rail tick haptics", scrollTickHaptics, onScrollTickHapticsChange)
                    Text(text = "Default typing mode", color = PadLinkColors.TextSecondary, fontSize = 11.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PadLinkColors.BgGraphite)
                            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SettingsSegment("Live", !draftMode, { onDraftModeChange(false) }, Modifier.weight(1f))
                        SettingsSegment("Draft", draftMode, { onDraftModeChange(true) }, Modifier.weight(1f))
                    }
                }

                // About / Privacy Card
                SettingsSection("About & Privacy") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "PadLink v${BuildConfig.VERSION_NAME}",
                                color = PadLinkColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (updateCheckStatus != null) {
                                Text(
                                    text = updateCheckStatus,
                                    color = PadLinkColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        TextButton(
                            enabled = !isCheckingUpdates,
                            onClick = onCheckForUpdates
                        ) {
                            Text(
                                text = if (isCheckingUpdates) "Checking…" else "Check for updates",
                                color = PadLinkColors.StatusBtCyan,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Text(
                        text = "Local-only input · Optional GitHub update check · No cloud or telemetry",
                        color = PadLinkColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    TextButton(onClick = onShowOnboarding) {
                        Text(
                            text = "View pairing guide",
                            color = PadLinkColors.StatusBtCyan,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PadLinkColors.SurfaceMatte)
            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = PadLinkColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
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

@Composable
private fun SettingsSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) PadLinkColors.KeycapActiveBg else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) PadLinkColors.StatusBtCyan else PadLinkColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
