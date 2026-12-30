package com.padlink.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.core.input.InputEvent
import com.padlink.core.transport.TransportManager
import com.padlink.core.transport.TransportMode
import com.padlink.ui.theme.PadLinkColors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LEFT_BUTTON = 1
private const val RIGHT_BUTTON = 2
private const val MIDDLE_BUTTON = 4
private const val TAP_TIMEOUT_MS = 250L
private const val BASE_SCROLL_PX_PER_NOTCH = 28f

private val SPEED_PRESETS = listOf(0.5f to "0.5x", 1.0f to "1x", 1.5f to "1.5x", 2.0f to "2x")

@Composable
fun MouseScreen(
    transportManager: TransportManager,
    activeTransport: TransportMode,
    isConnected: Boolean,
    sensitivity: Float,
    scrollSpeed: Float,
    tapToClick: Boolean,
    naturalScroll: Boolean,
    hapticEnabled: Boolean,
    onSelectSensitivity: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val longPressTimeoutMs = LocalViewConfiguration.current.longPressTimeoutMillis
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var isTrackpadTouched by remember { mutableStateOf(false) }
    var leftPressed by remember { mutableStateOf(false) }
    var rightPressed by remember { mutableStateOf(false) }
    var dragLocked by remember { mutableStateOf(false) }

    val currentConnected by rememberUpdatedState(isConnected)
    val currentSensitivity by rememberUpdatedState(sensitivity)
    val currentScrollSpeed by rememberUpdatedState(scrollSpeed)
    val currentTapToClick by rememberUpdatedState(tapToClick)
    val currentNaturalScroll by rememberUpdatedState(naturalScroll)
    val currentHapticEnabled by rememberUpdatedState(hapticEnabled)

    LaunchedEffect(isConnected) {
        if (!isConnected && dragLocked) {
            dragLocked = false
        }
    }

    val activeTrackpadBorder = when {
        !isTrackpadTouched -> PadLinkColors.HairlineBorder
        isConnected && activeTransport == TransportMode.USB ->
            PadLinkColors.StatusUsbEmerald.copy(alpha = 0.6f)
        isConnected -> PadLinkColors.StatusBtCyan.copy(alpha = 0.6f)
        else -> PadLinkColors.TouchBorderFallback
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact speed pill switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Cursor Speed",
                color = PadLinkColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(PadLinkColors.SurfaceMatte)
                    .border(1.dp, PadLinkColors.HairlineBorder, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                SPEED_PRESETS.forEach { (value, label) ->
                    val selected = abs(sensitivity - value) < 0.08f
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) PadLinkColors.KeycapActiveBg
                                else PadLinkColors.SurfaceMatte
                            )
                            .border(
                                1.dp,
                                if (selected) PadLinkColors.StatusBtCyan
                                else PadLinkColors.HairlineBorder,
                                CircleShape
                            )
                            .clickable {
                                if (hapticEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectSensitivity(value)
                            }
                            .padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) PadLinkColors.StatusBtCyan else PadLinkColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Spacious trackpad surface + slim vertical scroll rail
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(PadLinkColors.SurfaceMatte)
                    .border(1.dp, activeTrackpadBorder, RoundedCornerShape(20.dp))
                    .pointerInput(transportManager, touchSlop, longPressTimeoutMs) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            isTrackpadTouched = true
                            val gestureStartMs = firstDown.uptimeMillis
                            var lastUptimeMs = firstDown.uptimeMillis
                            var maxPointers = 1
                            var totalMove = 0f
                            var hasMoved = false
                            var isScrolling = false
                            var remX = 0f
                            var remY = 0f
                            var remScroll = 0f
                            val prevPositions = mutableMapOf<PointerId, Offset>(
                                firstDown.id to firstDown.position
                            )

                            val gestureEnded = AtomicBoolean(false)
                            val dragActive = AtomicBoolean(false)
                            var longPressJob: Job? = scope.launch {
                                delay(longPressTimeoutMs)
                                if (!gestureEnded.get() &&
                                    !hasMoved &&
                                    maxPointers == 1 &&
                                    currentConnected &&
                                    dragActive.compareAndSet(false, true)
                                ) {
                                    if (currentHapticEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    safeSend {
                                        transportManager.send(
                                            InputEvent.MouseButton(LEFT_BUTTON, true)
                                        )
                                    }
                                }
                            }

                            try {
                                do {
                                    val event = awaitPointerEvent()
                                    val changes = event.changes
                                    var pressedCount = 0
                                    var singlePressed = changes.firstOrNull()
                                    for (i in changes.indices) {
                                        val c = changes[i]
                                        if (c.uptimeMillis > lastUptimeMs) {
                                            lastUptimeMs = c.uptimeMillis
                                        }
                                        if (c.pressed) {
                                            if (pressedCount == 0) singlePressed = c
                                            pressedCount++
                                        }
                                    }
                                    if (pressedCount > maxPointers) {
                                        maxPointers = pressedCount
                                        if (maxPointers > 1) {
                                            longPressJob?.cancel()
                                            longPressJob = null
                                        }
                                    }

                                    when {
                                        pressedCount == 1 && singlePressed != null -> {
                                            val change = singlePressed
                                            val prev = prevPositions[change.id]
                                            if (prev != null && maxPointers == 1) {
                                                val dx = change.position.x - prev.x
                                                val dy = change.position.y - prev.y
                                                totalMove += hypot(dx, dy)
                                                if (totalMove > touchSlop) {
                                                    hasMoved = true
                                                    if (!dragActive.get()) {
                                                        longPressJob?.cancel()
                                                        longPressJob = null
                                                    }
                                                }
                                                if (hasMoved &&
                                                    currentConnected &&
                                                    (dx != 0f || dy != 0f)
                                                ) {
                                                    val scale = currentSensitivity
                                                    remX += dx * scale
                                                    remY += dy * scale
                                                    val intDx = remX.toInt()
                                                    val intDy = remY.toInt()
                                                    if (intDx != 0 || intDy != 0) {
                                                        remX -= intDx
                                                        remY -= intDy
                                                        safeSend {
                                                            transportManager.send(
                                                                InputEvent.MouseMove(intDx, intDy)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            change.consume()
                                        }

                                        pressedCount >= 2 -> {
                                            var sumDx = 0f
                                            var sumDy = 0f
                                            var count = 0
                                            for (i in changes.indices) {
                                                val change = changes[i]
                                                if (!change.pressed) continue
                                                val prev = prevPositions[change.id]
                                                if (prev != null) {
                                                    sumDx += change.position.x - prev.x
                                                    sumDy += change.position.y - prev.y
                                                    count++
                                                }
                                                change.consume()
                                            }
                                            if (count > 0) {
                                                val avgDx = sumDx / count
                                                val avgDy = sumDy / count
                                                totalMove += hypot(avgDx, avgDy)
                                                if (totalMove > touchSlop) {
                                                    isScrolling = true
                                                }
                                                if (isScrolling &&
                                                    currentConnected &&
                                                    avgDy != 0f
                                                ) {
                                                    val dir = if (currentNaturalScroll) 1f else -1f
                                                    val pxPerNotch =
                                                        BASE_SCROLL_PX_PER_NOTCH / currentScrollSpeed
                                                    remScroll += (avgDy * dir) / pxPerNotch
                                                    val notch = remScroll.toInt()
                                                    if (notch != 0) {
                                                        remScroll -= notch
                                                        safeSend {
                                                            transportManager.send(
                                                                InputEvent.Scroll(notch)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    prevPositions.clear()
                                    for (i in changes.indices) {
                                        val change = changes[i]
                                        if (change.pressed) {
                                            prevPositions[change.id] = change.position
                                        }
                                    }
                                } while (pressedCount > 0)
                            } finally {
                                isTrackpadTouched = false
                                gestureEnded.set(true)
                                longPressJob?.cancel()
                                if (dragActive.compareAndSet(true, false)) {
                                    safeSend {
                                        transportManager.send(
                                            InputEvent.MouseButton(LEFT_BUTTON, false)
                                        )
                                    }
                                }
                            }

                            val durationMs = lastUptimeMs - gestureStartMs
                            if (currentConnected &&
                                currentTapToClick &&
                                durationMs <= TAP_TIMEOUT_MS &&
                                totalMove <= touchSlop
                            ) {
                                when {
                                    maxPointers == 1 && !hasMoved -> {
                                        if (currentHapticEnabled) {
                                            haptic.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove
                                            )
                                        }
                                        safeSend {
                                            transportManager.send(
                                                InputEvent.MouseButton(LEFT_BUTTON, true)
                                            )
                                            transportManager.send(
                                                InputEvent.MouseButton(LEFT_BUTTON, false)
                                            )
                                        }
                                    }

                                    maxPointers == 2 && !isScrolling -> {
                                        if (currentHapticEnabled) {
                                            haptic.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove
                                            )
                                        }
                                        safeSend {
                                            transportManager.send(
                                                InputEvent.MouseButton(RIGHT_BUTTON, true)
                                            )
                                            transportManager.send(
                                                InputEvent.MouseButton(RIGHT_BUTTON, false)
                                            )
                                        }
                                    }

                                    maxPointers == 3 && !isScrolling -> {
                                        if (currentHapticEnabled) {
                                            haptic.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove
                                            )
                                        }
                                        safeSend {
                                            transportManager.send(
                                                InputEvent.MouseButton(MIDDLE_BUTTON, true)
                                            )
                                            transportManager.send(
                                                InputEvent.MouseButton(MIDDLE_BUTTON, false)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                // Minimalist corner reticle ticks + faint center orientation dot
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val inset = 18.dp.toPx()
                    val tickLen = 12.dp.toPx()
                    val stroke = 1.2.dp.toPx()
                    val tickColor = PadLinkColors.HairlineBorder

                    drawLine(tickColor, Offset(inset, inset), Offset(inset + tickLen, inset), stroke)
                    drawLine(tickColor, Offset(inset, inset), Offset(inset, inset + tickLen), stroke)
                    drawLine(tickColor, Offset(size.width - inset, inset), Offset(size.width - inset - tickLen, inset), stroke)
                    drawLine(tickColor, Offset(size.width - inset, inset), Offset(size.width - inset, inset + tickLen), stroke)
                    drawLine(tickColor, Offset(inset, size.height - inset), Offset(inset + tickLen, size.height - inset), stroke)
                    drawLine(tickColor, Offset(inset, size.height - inset), Offset(inset, size.height - inset - tickLen), stroke)
                    drawLine(tickColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset - tickLen, size.height - inset), stroke)
                    drawLine(tickColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset, size.height - inset - tickLen), stroke)

                    drawCircle(
                        color = PadLinkColors.TextSecondary.copy(alpha = 0.16f),
                        radius = 2.dp.toPx(),
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                }

                Text(
                    text = if (isConnected) {
                        "Two-finger scroll · Tap to click · Long-press to drag"
                    } else {
                        "Tap status pill to connect"
                    },
                    color = PadLinkColors.TextSecondary.copy(alpha = 0.42f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp, start = 16.dp, end = 16.dp)
                )
            }

            // Slim vertical scroll rail on the right edge
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PadLinkColors.SurfaceMatte)
                    .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(16.dp))
                    .pointerInput(transportManager) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val pointerId = firstDown.id
                            var prevY = firstDown.position.y
                            var remScroll = 0f

                            do {
                                val event = awaitPointerEvent()
                                val changes = event.changes
                                var active = changes.firstOrNull { it.pressed && it.id == pointerId }
                                var anyPressed = active != null
                                if (active == null) {
                                    for (i in changes.indices) {
                                        val c = changes[i]
                                        if (c.pressed) {
                                            active = c
                                            anyPressed = true
                                            break
                                        }
                                    }
                                }
                                if (active != null) {
                                    val dy = active.position.y - prevY
                                    prevY = active.position.y
                                    if (currentConnected && dy != 0f) {
                                        val dir = if (currentNaturalScroll) 1f else -1f
                                        val pxPerNotch =
                                            BASE_SCROLL_PX_PER_NOTCH / currentScrollSpeed
                                        remScroll += (dy * dir) / pxPerNotch
                                        val notch = remScroll.toInt()
                                        if (notch != 0) {
                                            remScroll -= notch
                                            if (currentHapticEnabled) {
                                                haptic.performHapticFeedback(
                                                    HapticFeedbackType.TextHandleMove
                                                )
                                            }
                                            safeSend {
                                                transportManager.send(InputEvent.Scroll(notch))
                                            }
                                        }
                                    }
                                    active.consume()
                                }
                            } while (anyPressed)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    repeat(9) {
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .height(1.5.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(PadLinkColors.HairlineBorder)
                        )
                    }
                }
            }
        }

        // Ergonomic Mouse Action Row (Left Click | Drag-Lock | Right Click)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MousePadButton(
                label = "Left Click",
                pressed = leftPressed || dragLocked,
                buttonBit = LEFT_BUTTON,
                isConnected = currentConnected,
                hapticEnabled = hapticEnabled,
                onSendEvent = { event ->
                    if (dragLocked && event is InputEvent.MouseButton && !event.down) {
                        // Keep left button held while Drag-Lock is active.
                    } else {
                        transportManager.send(event)
                    }
                },
                onPressedChange = { leftPressed = it },
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (dragLocked) PadLinkColors.KeycapActiveBg
                        else PadLinkColors.SurfaceMatte
                    )
                    .border(
                        1.dp,
                        if (dragLocked) PadLinkColors.StatusBtCyan
                        else PadLinkColors.HairlineBorder,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        if (hapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        if (currentConnected) {
                            val next = !dragLocked
                            dragLocked = next
                            safeSend {
                                transportManager.send(InputEvent.MouseButton(LEFT_BUTTON, next))
                            }
                        } else {
                            dragLocked = false
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (dragLocked) "Locked" else "Drag",
                    color = if (dragLocked) PadLinkColors.StatusBtCyan else PadLinkColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (dragLocked) FontWeight.SemiBold else FontWeight.Medium
                )
            }

            MousePadButton(
                label = "Right Click",
                pressed = rightPressed,
                buttonBit = RIGHT_BUTTON,
                isConnected = currentConnected,
                hapticEnabled = hapticEnabled,
                onSendEvent = { transportManager.send(it) },
                onPressedChange = { rightPressed = it },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MousePadButton(
    label: String,
    pressed: Boolean,
    buttonBit: Int,
    isConnected: Boolean,
    hapticEnabled: Boolean,
    onSendEvent: (InputEvent) -> Unit,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val currentConnected by rememberUpdatedState(isConnected)
    val currentSendEvent by rememberUpdatedState(onSendEvent)
    val currentHaptic by rememberUpdatedState(hapticEnabled)
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 70),
        label = "mouse_pad_scale"
    )

    Box(
        modifier = modifier
            .height(52.dp)
            .scale(scale)
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) PadLinkColors.KeycapPressed else PadLinkColors.SurfaceMatte)
            .border(
                1.dp,
                if (pressed) PadLinkColors.TouchBorderFallback else PadLinkColors.HairlineBorder,
                RoundedCornerShape(12.dp)
            )
            .pointerInput(buttonBit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    onPressedChange(true)
                    if (currentHaptic) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    if (currentConnected) {
                        safeSend { currentSendEvent(InputEvent.MouseButton(buttonBit, true)) }
                    }
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        onPressedChange(false)
                        if (currentConnected) {
                            safeSend { currentSendEvent(InputEvent.MouseButton(buttonBit, false)) }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (pressed) PadLinkColors.TextPrimary else PadLinkColors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private inline fun safeSend(block: () -> Unit) {
    try {
        block()
    } catch (_: Exception) {
        // Never crash on touch-dispatch input send errors.
    }
}
