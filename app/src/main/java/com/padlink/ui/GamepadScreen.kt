package com.padlink.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.core.input.InputEvent
import com.padlink.core.input.KeyMap
import com.padlink.core.transport.TransportManager
import com.padlink.ui.theme.PadLinkColors
import kotlin.math.hypot

private const val USAGE_W = 0x1A
private const val USAGE_A = 0x04
private const val USAGE_S = 0x16
private const val USAGE_D = 0x07
private const val USAGE_E = 0x08
private const val USAGE_F = 0x09
private const val USAGE_K = 0x0E
private const val USAGE_Q = 0x14
private const val USAGE_1 = 0x1E
private const val USAGE_2 = 0x1F
private const val USAGE_3 = 0x20
private const val USAGE_4 = 0x21

private const val BTN_LEFT = 1
private const val BTN_RIGHT = 2

private val PS_TRIANGLE_GREEN = Color(0xFF2ECC71)
private val PS_SQUARE_VIOLET = Color(0xFFC084FC)
private val PS_CIRCLE_ORANGE = Color(0xFFF97316)
private val PS_CROSS_BLUE = Color(0xFF38BDF8)

@Composable
fun GamepadScreen(
    transportManager: TransportManager,
    isConnected: Boolean,
    sensitivity: Float,
    hapticEnabled: Boolean,
    statusDotColor: Color,
    statusLabel: String,
    onExitGamepad: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val currentConnected by rememberUpdatedState(isConnected)
    val currentSensitivity by rememberUpdatedState(sensitivity)
    val currentHaptic by rememberUpdatedState(hapticEnabled)

    // Switch to sensor landscape while Gamepad is active; restore on exit.
    DisposableEffect(activity) {
        if (activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Guarantee no key/button stays stuck when leaving Gamepad.
    DisposableEffect(transportManager) {
        onDispose {
            try {
                transportManager.releaseAll()
            } catch (_: Exception) {
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PadLinkColors.BgGraphite)
    ) {
        // Subtle open-area R-Stick (Evade / Look) drag layer behind the controls.
        RStickLookArea(
            transportManager = transportManager,
            isConnected = currentConnected,
            sensitivity = currentSensitivity,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 40.dp, vertical = 18.dp)
        )

        // Top-Left Shoulder Triggers: L2 (Q) & L1 (Shift)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShoulderPill(
                label = "L2",
                subLabel = "Q",
                accentColor = PadLinkColors.StatusAmber,
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.Key(USAGE_Q, true)) },
                onUp = { transportManager.send(InputEvent.Key(USAGE_Q, false)) }
            )
            ShoulderPill(
                label = "L1",
                subLabel = "Shift",
                accentColor = PadLinkColors.StatusBtCyan,
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.Modifier(KeyMap.MOD_LSHIFT, true)) },
                onUp = { transportManager.send(InputEvent.Modifier(KeyMap.MOD_LSHIFT, false)) }
            )
        }

        // Tiny floating top-center pill: status dot | Esc | Tab | ✕
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .clip(CircleShape)
                .background(PadLinkColors.SurfaceMatte.copy(alpha = 0.94f))
                .border(1.dp, PadLinkColors.HairlineBorder, CircleShape)
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(start = 4.dp, end = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Text(
                    text = statusLabel,
                    color = PadLinkColors.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            MiniPillButton(
                label = "Esc",
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.Key(KeyMap.KEY_ESC, true)) },
                onUp = { transportManager.send(InputEvent.Key(KeyMap.KEY_ESC, false)) }
            )
            MiniPillButton(
                label = "Tab",
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.Key(KeyMap.KEY_TAB, true)) },
                onUp = { transportManager.send(InputEvent.Key(KeyMap.KEY_TAB, false)) }
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(PadLinkColors.KeycapElevated)
                    .border(1.dp, PadLinkColors.HairlineBorder, CircleShape)
                    .clickable(onClick = onExitGamepad),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "✕",
                    color = PadLinkColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Top-Right Shoulder Triggers: R1 (F) & R2 (E)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 12.dp, top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShoulderPill(
                label = "R1",
                subLabel = "F",
                accentColor = PadLinkColors.FaceRose,
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.Key(USAGE_F, true)) },
                onUp = { transportManager.send(InputEvent.Key(USAGE_F, false)) }
            )
            ShoulderPill(
                label = "R2",
                subLabel = "E",
                accentColor = PadLinkColors.FaceBlue,
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.Key(USAGE_E, true)) },
                onUp = { transportManager.send(InputEvent.Key(USAGE_E, false)) }
            )
        }

        // Compact 4-way weapon pills (1 / 2 / 3 / 4) tucked near top-left edge below L2/L1
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 14.dp, top = 62.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WeaponPill("1", USAGE_1, PadLinkColors.StatusAmber, currentConnected, currentHaptic, transportManager)
            WeaponPill("2", USAGE_2, PadLinkColors.TextSecondary, currentConnected, currentHaptic, transportManager)
            WeaponPill("3", USAGE_3, PadLinkColors.TextSecondary, currentConnected, currentHaptic, transportManager)
            WeaponPill("4", USAGE_4, PadLinkColors.TextSecondary, currentConnected, currentHaptic, transportManager)
        }

        // Left Half: Large Virtual Analog Joystick (WASD with true diagonal support)
        VirtualJoystick(
            transportManager = transportManager,
            isConnected = currentConnected,
            hapticEnabled = currentHaptic,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, bottom = 14.dp)
                .size(196.dp)
        )

        // Right Half: Generous PlayStation-style Diamond Face Buttons (62.dp circles)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 22.dp, bottom = 14.dp)
                .size(width = 198.dp, height = 192.dp)
        ) {
            DiamondFaceButton(
                symbol = "△",
                subLabel = "RMB",
                accentColor = PS_TRIANGLE_GREEN,
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.MouseButton(BTN_RIGHT, true)) },
                onUp = { transportManager.send(InputEvent.MouseButton(BTN_RIGHT, false)) },
                modifier = Modifier.align(Alignment.TopCenter)
            )
            DiamondFaceButton(
                symbol = "□",
                subLabel = "LMB",
                accentColor = PS_SQUARE_VIOLET,
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.MouseButton(BTN_LEFT, true)) },
                onUp = { transportManager.send(InputEvent.MouseButton(BTN_LEFT, false)) },
                modifier = Modifier.align(Alignment.CenterStart)
            )
            DiamondFaceButton(
                symbol = "○",
                subLabel = "K",
                accentColor = PS_CIRCLE_ORANGE,
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.Key(USAGE_K, true)) },
                onUp = { transportManager.send(InputEvent.Key(USAGE_K, false)) },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
            DiamondFaceButton(
                symbol = "×",
                subLabel = "Spc",
                accentColor = PS_CROSS_BLUE,
                isConnected = currentConnected,
                hapticEnabled = currentHaptic,
                onDown = { transportManager.send(InputEvent.Key(KeyMap.KEY_SPACE, true)) },
                onUp = { transportManager.send(InputEvent.Key(KeyMap.KEY_SPACE, false)) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun VirtualJoystick(
    transportManager: TransportManager,
    isConnected: Boolean,
    hapticEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val currentConnected by rememberUpdatedState(isConnected)
    val currentHaptic by rememberUpdatedState(hapticEnabled)
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .pointerInput(transportManager) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackedId: PointerId = down.id
                    down.consume()
                    active = true

                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val maxRadius = (minOf(size.width, size.height) / 2f) * 0.62f
                    val deadZone = maxRadius * 0.24f

                    var prevW = false
                    var prevA = false
                    var prevS = false
                    var prevD = false

                    fun updateFromPosition(pos: Offset) {
                        val rawDx = pos.x - centerX
                        val rawDy = pos.y - centerY
                        val dist = hypot(rawDx, rawDy)
                        val clampedDx: Float
                        val clampedDy: Float
                        if (dist > maxRadius && dist > 0f) {
                            val ratio = maxRadius / dist
                            clampedDx = rawDx * ratio
                            clampedDy = rawDy * ratio
                        } else {
                            clampedDx = rawDx
                            clampedDy = rawDy
                        }
                        knobOffset = Offset(clampedDx, clampedDy)

                        val newW = rawDy < -deadZone
                        val newS = rawDy > deadZone
                        val newA = rawDx < -deadZone
                        val newD = rawDx > deadZone

                        if (newW != prevW) {
                            if (newW && currentHaptic) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (currentConnected) {
                                try { transportManager.send(InputEvent.Key(USAGE_W, newW)) } catch (_: Exception) {}
                            }
                            prevW = newW
                        }
                        if (newA != prevA) {
                            if (newA && currentHaptic) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (currentConnected) {
                                try { transportManager.send(InputEvent.Key(USAGE_A, newA)) } catch (_: Exception) {}
                            }
                            prevA = newA
                        }
                        if (newS != prevS) {
                            if (newS && currentHaptic) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (currentConnected) {
                                try { transportManager.send(InputEvent.Key(USAGE_S, newS)) } catch (_: Exception) {}
                            }
                            prevS = newS
                        }
                        if (newD != prevD) {
                            if (newD && currentHaptic) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (currentConnected) {
                                try { transportManager.send(InputEvent.Key(USAGE_D, newD)) } catch (_: Exception) {}
                            }
                            prevD = newD
                        }
                    }

                    try {
                        updateFromPosition(down.position)
                        while (true) {
                            val event = awaitPointerEvent()
                            val changes = event.changes
                            var tracked = changes.firstOrNull { it.id == trackedId }
                            if (tracked == null || !tracked.pressed) break
                            updateFromPosition(tracked.position)
                            tracked.consume()
                        }
                    } finally {
                        active = false
                        knobOffset = Offset.Zero
                        if (prevW) try { transportManager.send(InputEvent.Key(USAGE_W, false)) } catch (_: Exception) {}
                        if (prevA) try { transportManager.send(InputEvent.Key(USAGE_A, false)) } catch (_: Exception) {}
                        if (prevS) try { transportManager.send(InputEvent.Key(USAGE_S, false)) } catch (_: Exception) {}
                        if (prevD) try { transportManager.send(InputEvent.Key(USAGE_D, false)) } catch (_: Exception) {}
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = minOf(size.width, size.height) / 2f - 4.dp.toPx()

            // Outer ring
            drawCircle(
                color = PadLinkColors.SurfaceMatte.copy(alpha = 0.72f),
                radius = outerRadius,
                center = center
            )
            drawCircle(
                color = if (active) PadLinkColors.StatusBtCyan.copy(alpha = 0.5f) else PadLinkColors.HairlineBorder,
                radius = outerRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Subtle inner guide ring
            drawCircle(
                color = PadLinkColors.HairlineBorder.copy(alpha = 0.6f),
                radius = outerRadius * 0.42f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Thumbstick knob following finger
            val knobCenter = center + knobOffset
            val knobRadius = 30.dp.toPx()
            drawCircle(
                color = if (active) PadLinkColors.KeycapActiveBg else PadLinkColors.KeycapElevated,
                radius = knobRadius,
                center = knobCenter
            )
            drawCircle(
                color = if (active) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                radius = knobRadius,
                center = knobCenter,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

@Composable
private fun RStickLookArea(
    transportManager: TransportManager,
    isConnected: Boolean,
    sensitivity: Float,
    modifier: Modifier = Modifier
) {
    val currentConnected by rememberUpdatedState(isConnected)
    val currentSensitivity by rememberUpdatedState(sensitivity)

    Box(
        modifier = modifier
            .pointerInput(transportManager) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackedId: PointerId = down.id
                    var prevX = down.position.x
                    var prevY = down.position.y
                    var remX = 0f
                    var remY = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        val tracked = event.changes.firstOrNull { it.id == trackedId }
                        if (tracked == null || !tracked.pressed) break
                        val dx = tracked.position.x - prevX
                        val dy = tracked.position.y - prevY
                        prevX = tracked.position.x
                        prevY = tracked.position.y
                        if (currentConnected && (dx != 0f || dy != 0f)) {
                            remX += dx * currentSensitivity
                            remY += dy * currentSensitivity
                            val intDx = remX.toInt()
                            val intDy = remY.toInt()
                            if (intDx != 0 || intDy != 0) {
                                remX -= intDx
                                remY -= intDy
                                try {
                                    transportManager.send(InputEvent.MouseMove(intDx, intDy))
                                } catch (_: Exception) {
                                }
                            }
                        }
                        tracked.consume()
                    }
                }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Text(
            text = "R-STICK · EVADE / LOOK",
            color = PadLinkColors.TextSecondary.copy(alpha = 0.28f),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

@Composable
private fun ShoulderPill(
    label: String,
    subLabel: String,
    accentColor: Color,
    isConnected: Boolean,
    hapticEnabled: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val currentConnected by rememberUpdatedState(isConnected)
    val currentHaptic by rememberUpdatedState(hapticEnabled)
    val currentOnDown by rememberUpdatedState(onDown)
    val currentOnUp by rememberUpdatedState(onUp)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .width(86.dp)
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) accentColor.copy(alpha = 0.22f) else PadLinkColors.SurfaceMatte)
            .border(
                1.2.dp,
                if (pressed) accentColor else PadLinkColors.HairlineBorder,
                RoundedCornerShape(14.dp)
            )
            .pointerInput(label) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackedId: PointerId = down.id
                    down.consume()
                    pressed = true
                    if (currentHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (currentConnected) try { currentOnDown() } catch (_: Exception) {}
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val tracked = event.changes.firstOrNull { it.id == trackedId }
                            if (tracked == null || !tracked.pressed) break
                            tracked.consume()
                        }
                    } finally {
                        pressed = false
                        if (currentConnected) try { currentOnUp() } catch (_: Exception) {}
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                color = if (pressed) accentColor else PadLinkColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subLabel,
                color = PadLinkColors.TextSecondary,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun WeaponPill(
    label: String,
    usage: Int,
    accentColor: Color,
    isConnected: Boolean,
    hapticEnabled: Boolean,
    transportManager: TransportManager
) {
    val haptic = LocalHapticFeedback.current
    val currentConnected by rememberUpdatedState(isConnected)
    val currentHaptic by rememberUpdatedState(hapticEnabled)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) PadLinkColors.KeycapPressed else PadLinkColors.SurfaceMatte.copy(alpha = 0.9f))
            .border(
                1.dp,
                if (pressed) accentColor else PadLinkColors.HairlineBorder,
                RoundedCornerShape(10.dp)
            )
            .pointerInput(label, usage) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackedId: PointerId = down.id
                    down.consume()
                    pressed = true
                    if (currentHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (currentConnected) try { transportManager.send(InputEvent.Key(usage, true)) } catch (_: Exception) {}
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val tracked = event.changes.firstOrNull { it.id == trackedId }
                            if (tracked == null || !tracked.pressed) break
                            tracked.consume()
                        }
                    } finally {
                        pressed = false
                        if (currentConnected) try { transportManager.send(InputEvent.Key(usage, false)) } catch (_: Exception) {}
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (pressed) accentColor else PadLinkColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun MiniPillButton(
    label: String,
    isConnected: Boolean,
    hapticEnabled: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val currentConnected by rememberUpdatedState(isConnected)
    val currentHaptic by rememberUpdatedState(hapticEnabled)
    val currentOnDown by rememberUpdatedState(onDown)
    val currentOnUp by rememberUpdatedState(onUp)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .height(26.dp)
            .clip(CircleShape)
            .background(if (pressed) PadLinkColors.KeycapPressed else PadLinkColors.KeycapElevated)
            .border(1.dp, PadLinkColors.HairlineBorder, CircleShape)
            .pointerInput(label) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackedId: PointerId = down.id
                    down.consume()
                    pressed = true
                    if (currentHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (currentConnected) try { currentOnDown() } catch (_: Exception) {}
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val tracked = event.changes.firstOrNull { it.id == trackedId }
                            if (tracked == null || !tracked.pressed) break
                            tracked.consume()
                        }
                    } finally {
                        pressed = false
                        if (currentConnected) try { currentOnUp() } catch (_: Exception) {}
                    }
                }
            }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = PadLinkColors.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun DiamondFaceButton(
    symbol: String,
    subLabel: String,
    accentColor: Color,
    isConnected: Boolean,
    hapticEnabled: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val currentConnected by rememberUpdatedState(isConnected)
    val currentHaptic by rememberUpdatedState(hapticEnabled)
    val currentOnDown by rememberUpdatedState(onDown)
    val currentOnUp by rememberUpdatedState(onUp)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(62.dp)
            .clip(CircleShape)
            .background(if (pressed) accentColor.copy(alpha = 0.25f) else PadLinkColors.SurfaceMatte.copy(alpha = 0.94f))
            .border(
                1.5.dp,
                if (pressed) accentColor else accentColor.copy(alpha = 0.65f),
                CircleShape
            )
            .pointerInput(symbol) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackedId: PointerId = down.id
                    down.consume()
                    pressed = true
                    if (currentHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (currentConnected) try { currentOnDown() } catch (_: Exception) {}
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val tracked = event.changes.firstOrNull { it.id == trackedId }
                            if (tracked == null || !tracked.pressed) break
                            tracked.consume()
                        }
                    } finally {
                        pressed = false
                        if (currentConnected) try { currentOnUp() } catch (_: Exception) {}
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = symbol,
                color = accentColor,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subLabel,
                color = PadLinkColors.TextSecondary,
                fontSize = 9.sp,
                maxLines = 1
            )
        }
    }
}
