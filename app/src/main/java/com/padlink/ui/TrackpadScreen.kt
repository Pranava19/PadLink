package com.padlink.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.InputDevice
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padlink.core.input.InputEvent
import com.padlink.core.input.KeyMap
import com.padlink.core.input.KeyStroke
import com.padlink.core.transport.ConnectionState
import com.padlink.core.transport.TransportManager
import com.padlink.data.SettingsRepository
import com.padlink.transport.bt.HidState
import com.padlink.ui.theme.PadLinkColors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LEFT_BUTTON = 1
private const val RIGHT_BUTTON = 2
private const val MIDDLE_BUTTON = 4
private const val TAP_TIMEOUT_MS = 250L
private const val BASE_SCROLL_PX_PER_NOTCH = 28f
private const val INTER_KEY_DELAY_MS = 15L
private const val CURSOR_KEY_DELAY_MS = 25L

private val UNIFIED_SPEED_PRESETS = listOf(1.0f to "1x", 1.5f to "1.5x", 2.0f to "2x")

@Composable
fun TrackpadScreen(
    transportManager: TransportManager,
    settingsRepository: SettingsRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val longPressTimeoutMs = LocalViewConfiguration.current.longPressTimeoutMillis

    val connectionState by transportManager.state.collectAsStateWithLifecycle()
    val btHidState by transportManager.btHidState.collectAsStateWithLifecycle()

    val savedSensitivity by settingsRepository.sensitivity.collectAsStateWithLifecycle(
        initialValue = SettingsRepository.DEFAULT_SENSITIVITY
    )
    val savedScrollSpeed by settingsRepository.scrollSpeed.collectAsStateWithLifecycle(
        initialValue = SettingsRepository.DEFAULT_SCROLL_SPEED
    )
    val savedQuickKeys by settingsRepository.quickKeys.collectAsStateWithLifecycle(
        initialValue = SettingsRepository.DEFAULT_QUICK_KEYS
    )
    val savedDraftMode by settingsRepository.draftMode.collectAsStateWithLifecycle(
        initialValue = false
    )
    val savedTapToClick by settingsRepository.tapToClick.collectAsStateWithLifecycle(
        initialValue = true
    )
    val savedNaturalScroll by settingsRepository.naturalScroll.collectAsStateWithLifecycle(
        initialValue = true
    )
    val savedHapticFeedback by settingsRepository.hapticFeedback.collectAsStateWithLifecycle(
        initialValue = true
    )
    val savedKeepScreenOn by settingsRepository.keepScreenOn.collectAsStateWithLifecycle(
        initialValue = true
    )

    // Deliver touchscreen ACTION_MOVE events immediately without waiting for display vsync.
    DisposableEffect(hostView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                hostView.requestUnbufferedDispatch(InputDevice.SOURCE_TOUCHSCREEN)
            } catch (_: Exception) {
                // Ignore if OEM ROM rejects unbuffered dispatch.
            }
        }
        onDispose { }
    }

    // Apply keep-screen-on preference to the host view.
    DisposableEffect(hostView, savedKeepScreenOn) {
        hostView.keepScreenOn = savedKeepScreenOn
        onDispose { }
    }

    var showDevicesDialog by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    var isTrackpadTouched by remember { mutableStateOf(false) }
    var leftPressed by remember { mutableStateOf(false) }
    var rightPressed by remember { mutableStateOf(false) }
    var dragLocked by remember { mutableStateOf(false) }

    var draftMode by remember { mutableStateOf(savedDraftMode) }
    var textValue by remember { mutableStateOf(TextFieldValue("")) }
    var previousText by remember { mutableStateOf("") }
    var laptopCursorPos by remember { mutableIntStateOf(0) }
    var activeModifiers by remember { mutableIntStateOf(0) }
    var isSendingDraft by remember { mutableStateOf(false) }

    // Ensure Drag-Lock or held buttons never get stuck on leave/dispose.
    DisposableEffect(transportManager) {
        onDispose {
            dragLocked = false
            try {
                transportManager.releaseAll()
            } catch (_: Exception) {
            }
        }
    }

    val isConnected = connectionState is ConnectionState.Connected
    val currentConnected by rememberUpdatedState(isConnected)
    val currentSensitivity by rememberUpdatedState(savedSensitivity)
    val currentScrollSpeed by rememberUpdatedState(savedScrollSpeed)
    val currentTapToClick by rememberUpdatedState(savedTapToClick)
    val currentNaturalScroll by rememberUpdatedState(savedNaturalScroll)
    val currentHapticEnabled by rememberUpdatedState(savedHapticFeedback)

    LaunchedEffect(isConnected) {
        if (!isConnected && dragLocked) {
            dragLocked = false
        }
    }

    // Auto-open phone's default soft keyboard on launch so word suggestions are ready immediately.
    LaunchedEffect(Unit) {
        delay(150L)
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
        }
    }

    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    var pairedDevices by remember(transportManager, btHidState, showDevicesDialog) {
        mutableStateOf(transportManager.pairedDevices())
    }

    DisposableEffect(lifecycleOwner, transportManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                pairedDevices = transportManager.pairedDevices()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    val advertisePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchDiscoverable(discoverableLauncher::launch)
        }
    }

    // Shared FIFO queue for live-sync & quick-key strokes (15 ms typing / 25 ms cursor & backspace).
    val keyQueue = remember(transportManager) {
        Channel<Pair<KeyStroke, Int>>(Channel.UNLIMITED)
    }

    LaunchedEffect(keyQueue) {
        for ((stroke, mods) in keyQueue) {
            if (!currentConnected) continue
            try {
                transportManager.send(InputEvent.KeyTap(stroke.usage, mods))
            } catch (_: Exception) {
            }
            val delayMs = when (stroke.usage) {
                KeyMap.KEY_LEFT, KeyMap.KEY_RIGHT, KeyMap.KEY_BACKSPACE -> CURSOR_KEY_DELAY_MS
                else -> INTER_KEY_DELAY_MS
            }
            delay(delayMs)
        }
    }

    if (showSettings) {
        SettingsScreen(
            sensitivity = savedSensitivity,
            quickKeys = savedQuickKeys,
            draftMode = savedDraftMode,
            onSensitivityChange = { value ->
                scope.launch { settingsRepository.setSensitivity(value) }
            },
            onQuickKeysChange = { keys ->
                scope.launch { settingsRepository.setQuickKeys(keys) }
            },
            onDraftModeChange = { enabled ->
                draftMode = enabled
                scope.launch { settingsRepository.setDraftMode(enabled) }
            },
            onBack = { showSettings = false },
            modifier = modifier
        )
        return
    }

    val isBtReady = connectionState is ConnectionState.Idle &&
        btHidState is HidState.Registered

    val statusDotColor = when {
        connectionState is ConnectionState.Connected -> PadLinkColors.StatusBtCyan
        connectionState is ConnectionState.Connecting || isBtReady -> PadLinkColors.StatusAmber
        else -> PadLinkColors.StatusSlate
    }

    val statusLabel = when (connectionState) {
        is ConnectionState.Connected -> "BT"
        ConnectionState.Connecting -> "BT…"
        ConnectionState.Idle -> if (isBtReady) "BT Ready" else "Offline"
        is ConnectionState.Unavailable -> "Offline"
    }

    val subtleHaptic = {
        if (savedHapticFeedback) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val sendQuickKey: (Int, Int) -> Unit = { usage, extraMods ->
        subtleHaptic()
        val mods = activeModifiers or extraMods
        activeModifiers = 0
        if (currentConnected) {
            keyQueue.trySend(KeyStroke(usage, false) to mods)
        }
    }

    val toggleModifier: (Int) -> Unit = { mask ->
        subtleHaptic()
        activeModifiers = activeModifiers xor mask
    }

    val activeTrackpadBorder = when {
        !isTrackpadTouched -> PadLinkColors.HairlineBorder
        isConnected -> PadLinkColors.StatusBtCyan.copy(alpha = 0.6f)
        else -> PadLinkColors.TouchBorderFallback
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = PadLinkColors.BgGraphite
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 1. Compact Top Action Bar (~40.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(PadLinkColors.SurfaceMatte)
                        .border(1.dp, PadLinkColors.HairlineBorder, CircleShape)
                        .clickable {
                            subtleHaptic()
                            showDevicesDialog = true
                        }
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Text(
                        text = statusLabel,
                        color = PadLinkColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                Box(modifier = Modifier.weight(1f))

                ChromeIconButton(
                    size = 36.dp,
                    onClick = {
                        subtleHaptic()
                        transportManager.reconnectBt()
                    }
                ) { tint -> ReconnectVectorIcon(tint) }

                ChromeIconButton(
                    size = 36.dp,
                    active = imeVisible,
                    onClick = {
                        subtleHaptic()
                        if (imeVisible) {
                            keyboardController?.hide()
                        } else {
                            try {
                                focusRequester.requestFocus()
                            } catch (_: Exception) {
                            }
                            keyboardController?.show()
                        }
                    }
                ) { tint -> KeyboardVectorIcon(tint) }

                ChromeIconButton(
                    size = 36.dp,
                    active = savedKeepScreenOn,
                    onClick = {
                        subtleHaptic()
                        scope.launch { settingsRepository.setKeepScreenOn(!savedKeepScreenOn) }
                    }
                ) { tint -> SunVectorIcon(tint) }

                ChromeIconButton(
                    size = 36.dp,
                    onClick = {
                        subtleHaptic()
                        showDevicesDialog = true
                    }
                ) { tint -> GearVectorIcon(tint) }
            }

            // 2. Flexible Trackpad + Scroll Rail (weight(1f))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PadLinkColors.SurfaceMatte)
                        .border(1.dp, activeTrackpadBorder, RoundedCornerShape(18.dp))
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
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            safeSend {
                                                transportManager.send(InputEvent.MouseButton(LEFT_BUTTON, true))
                                                transportManager.send(InputEvent.MouseButton(LEFT_BUTTON, false))
                                            }
                                        }

                                        maxPointers == 2 && !isScrolling -> {
                                            if (currentHapticEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            safeSend {
                                                transportManager.send(InputEvent.MouseButton(RIGHT_BUTTON, true))
                                                transportManager.send(InputEvent.MouseButton(RIGHT_BUTTON, false))
                                            }
                                        }

                                        maxPointers == 3 && !isScrolling -> {
                                            if (currentHapticEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            safeSend {
                                                transportManager.send(InputEvent.MouseButton(MIDDLE_BUTTON, true))
                                                transportManager.send(InputEvent.MouseButton(MIDDLE_BUTTON, false))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val inset = 14.dp.toPx()
                        val tickLen = 10.dp.toPx()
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
                        text = if (isConnected) "Trackpad · Tap to click" else "Tap BT pill to connect",
                        color = PadLinkColors.TextSecondary.copy(alpha = 0.4f),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 10.dp)
                    )
                }

                // 44.dp right-edge vertical scroll rail
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PadLinkColors.SurfaceMatte)
                        .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(14.dp))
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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        repeat(7) {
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

            // 3. Compact Mouse Controls Strip (40.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UnifiedMouseButton(
                    label = "Left",
                    pressed = leftPressed || dragLocked,
                    buttonBit = LEFT_BUTTON,
                    isConnected = currentConnected,
                    hapticEnabled = savedHapticFeedback,
                    onSendEvent = { event ->
                        if (dragLocked && event is InputEvent.MouseButton && !event.down) {
                            // Keep left button held while Drag Lock is active.
                        } else {
                            transportManager.send(event)
                        }
                    },
                    onPressedChange = { leftPressed = it },
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .width(60.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (dragLocked) PadLinkColors.KeycapActiveBg else PadLinkColors.SurfaceMatte)
                        .border(
                            1.dp,
                            if (dragLocked) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            subtleHaptic()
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
                        text = if (dragLocked) "Lock" else "Drag",
                        color = if (dragLocked) PadLinkColors.StatusBtCyan else PadLinkColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (dragLocked) FontWeight.SemiBold else FontWeight.Medium
                    )
                }

                UnifiedMouseButton(
                    label = "Right",
                    pressed = rightPressed,
                    buttonBit = RIGHT_BUTTON,
                    isConnected = currentConnected,
                    hapticEnabled = savedHapticFeedback,
                    onSendEvent = { transportManager.send(it) },
                    onPressedChange = { rightPressed = it },
                    modifier = Modifier.weight(1f)
                )

                // Compact 1x / 1.5x / 2x speed pill switcher
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PadLinkColors.SurfaceMatte)
                        .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(10.dp))
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    UNIFIED_SPEED_PRESETS.forEach { (value, label) ->
                        val selected = abs(savedSensitivity - value) < 0.08f
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) PadLinkColors.KeycapActiveBg else Color.Transparent)
                                .clickable {
                                    subtleHaptic()
                                    scope.launch { settingsRepository.setSensitivity(value) }
                                }
                                .padding(horizontal = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) PadLinkColors.StatusBtCyan else PadLinkColors.TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 4. Quick-Key Strip (Horizontal Scroll, 38.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickChip("Ctrl", active = (activeModifiers and KeyMap.MOD_LCTRL) != 0) {
                    toggleModifier(KeyMap.MOD_LCTRL)
                }
                QuickChip("Alt", active = (activeModifiers and KeyMap.MOD_LALT) != 0) {
                    toggleModifier(KeyMap.MOD_LALT)
                }
                QuickChip("Shift", active = (activeModifiers and KeyMap.MOD_LSHIFT) != 0) {
                    toggleModifier(KeyMap.MOD_LSHIFT)
                }
                QuickChip("B") {
                    KeyMap.charToStroke('b')?.let { sendQuickKey(it.usage, 0) }
                }
                QuickChip("N") {
                    KeyMap.charToStroke('n')?.let { sendQuickKey(it.usage, 0) }
                }
                QuickChip("?") {
                    KeyMap.charToStroke('?')?.let { sendQuickKey(it.usage, if (it.shift) KeyMap.MOD_LSHIFT else 0) }
                }
                QuickChip("<") {
                    KeyMap.charToStroke('<')?.let { sendQuickKey(it.usage, if (it.shift) KeyMap.MOD_LSHIFT else 0) }
                }
                QuickChip(">") {
                    KeyMap.charToStroke('>')?.let { sendQuickKey(it.usage, if (it.shift) KeyMap.MOD_LSHIFT else 0) }
                }
                QuickChip("Space") { sendQuickKey(KeyMap.KEY_SPACE, 0) }
                QuickChip("Bksp") { sendQuickKey(KeyMap.KEY_BACKSPACE, 0) }
                QuickChip("Enter") { sendQuickKey(KeyMap.KEY_ENTER, 0) }
                QuickChip("Esc") { sendQuickKey(KeyMap.KEY_ESC, 0) }
                QuickChip("Tab") { sendQuickKey(KeyMap.KEY_TAB, 0) }
            }

            // 5. Native Phone Keyboard Input Bar (Pinned Bottom, with suggestions/autocorrect)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Live / Draft mini toggle
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (draftMode) PadLinkColors.KeycapActiveBg else PadLinkColors.SurfaceMatte)
                        .border(
                            1.dp,
                            if (draftMode) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            subtleHaptic()
                            draftMode = !draftMode
                            textValue = TextFieldValue("")
                            previousText = ""
                            laptopCursorPos = 0
                            scope.launch { settingsRepository.setDraftMode(draftMode) }
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (draftMode) "Draft" else "Live",
                        color = if (draftMode) PadLinkColors.StatusBtCyan else PadLinkColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedTextField(
                    value = textValue,
                    onValueChange = { newValue ->
                        textValue = newValue
                        if (draftMode) return@OutlinedTextField

                        val oldText = previousText
                        val newText = newValue.text
                        if (newText == oldText) return@OutlinedTextField

                        val prefixLen = commonPrefixLen(oldText, newText)
                        val maxSuffix = minOf(oldText.length, newText.length) - prefixLen
                        val suffixLen = commonSuffixLen(oldText, newText, maxSuffix)

                        val deletedCount = oldText.length - prefixLen - suffixLen
                        val insertedSlice = newText.substring(prefixLen, newText.length - suffixLen)

                        previousText = newText

                        if (currentConnected && (deletedCount > 0 || insertedSlice.isNotEmpty())) {
                            val deleteEndPos = prefixLen + deletedCount
                            val moveDelta = deleteEndPos - laptopCursorPos
                            if (moveDelta > 0) {
                                repeat(moveDelta) {
                                    keyQueue.trySend(KeyStroke(KeyMap.KEY_RIGHT, false) to 0)
                                }
                            } else if (moveDelta < 0) {
                                repeat(-moveDelta) {
                                    keyQueue.trySend(KeyStroke(KeyMap.KEY_LEFT, false) to 0)
                                }
                            }

                            repeat(deletedCount) {
                                keyQueue.trySend(KeyStroke(KeyMap.KEY_BACKSPACE, false) to 0)
                            }

                            var extraMods = activeModifiers
                            for (ch in insertedSlice) {
                                val stroke = if (ch == '\n' || ch == '\r') {
                                    KeyStroke(KeyMap.KEY_ENTER, false)
                                } else {
                                    KeyMap.charToStroke(ch) ?: continue
                                }
                                val mods = (if (stroke.shift) KeyMap.MOD_LSHIFT else 0) or extraMods
                                if (extraMods != 0) {
                                    extraMods = 0
                                    activeModifiers = 0
                                }
                                keyQueue.trySend(stroke to mods)
                            }
                        }
                        laptopCursorPos = prefixLen + insertedSlice.length
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = PadLinkColors.TextPrimary, fontSize = 14.sp),
                    placeholder = {
                        Text(
                            text = if (draftMode) "Draft with suggestions…" else "Type with suggestions…",
                            color = PadLinkColors.TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        autoCorrectEnabled = true,
                        capitalization = KeyboardCapitalization.None
                    ),
                    trailingIcon = {
                        if (textValue.text.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        textValue = TextFieldValue("")
                                        previousText = ""
                                        laptopCursorPos = 0
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "✕",
                                    color = PadLinkColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PadLinkColors.SurfaceMatte,
                        unfocusedContainerColor = PadLinkColors.SurfaceMatte,
                        focusedTextColor = PadLinkColors.TextPrimary,
                        unfocusedTextColor = PadLinkColors.TextPrimary,
                        focusedBorderColor = PadLinkColors.StatusBtCyan.copy(alpha = 0.7f),
                        unfocusedBorderColor = PadLinkColors.HairlineBorder,
                        cursorColor = PadLinkColors.StatusBtCyan
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .focusRequester(focusRequester)
                )

                // Send button (pushes draft text immediately, or Enter in Live mode if empty)
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isConnected) PadLinkColors.StatusBtCyan
                            else PadLinkColors.KeycapElevated
                        )
                        .clickable(enabled = isConnected && !isSendingDraft) {
                            subtleHaptic()
                            val toSend = textValue.text
                            if (draftMode && toSend.isNotEmpty()) {
                                isSendingDraft = true
                                scope.launch {
                                    try {
                                        for (ch in toSend) {
                                            if (!currentConnected) break
                                            val stroke = if (ch == '\n' || ch == '\r') {
                                                KeyStroke(KeyMap.KEY_ENTER, false)
                                            } else {
                                                KeyMap.charToStroke(ch) ?: continue
                                            }
                                            val mods = if (stroke.shift) KeyMap.MOD_LSHIFT else 0
                                            keyQueue.trySend(stroke to mods)
                                            delay(INTER_KEY_DELAY_MS)
                                        }
                                        textValue = TextFieldValue("")
                                        previousText = ""
                                        laptopCursorPos = 0
                                    } finally {
                                        isSendingDraft = false
                                    }
                                }
                            } else {
                                keyQueue.trySend(KeyStroke(KeyMap.KEY_ENTER, false) to 0)
                                textValue = TextFieldValue("")
                                previousText = ""
                                laptopCursorPos = 0
                            }
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (draftMode) "Send" else "↵",
                        color = if (isConnected) PadLinkColors.BgGraphite else PadLinkColors.TextSecondary,
                        fontSize = if (draftMode) 12.sp else 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showDevicesDialog) {
        DevicesSheet(
            btHidState = btHidState,
            pairedDevices = pairedDevices,
            sensitivity = savedSensitivity,
            scrollSpeed = savedScrollSpeed,
            tapToClick = savedTapToClick,
            naturalScroll = savedNaturalScroll,
            hapticFeedback = savedHapticFeedback,
            onDiscoverable = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.BLUETOOTH_ADVERTISE
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    advertisePermissionLauncher.launch(Manifest.permission.BLUETOOTH_ADVERTISE)
                } else {
                    launchDiscoverable(discoverableLauncher::launch)
                }
            },
            onConnectBt = { device ->
                transportManager.connectBt(device)
                showDevicesDialog = false
            },
            onDisconnectBt = { transportManager.disconnectBt() },
            onSensitivityChange = { value ->
                scope.launch { settingsRepository.setSensitivity(value) }
            },
            onScrollSpeedChange = { value ->
                scope.launch { settingsRepository.setScrollSpeed(value) }
            },
            onTapToClickChange = { enabled ->
                scope.launch { settingsRepository.setTapToClick(enabled) }
            },
            onNaturalScrollChange = { enabled ->
                scope.launch { settingsRepository.setNaturalScroll(enabled) }
            },
            onHapticFeedbackChange = { enabled ->
                scope.launch { settingsRepository.setHapticFeedback(enabled) }
            },
            onOpenAdvancedSettings = {
                showDevicesDialog = false
                showSettings = true
            },
            onDismiss = { showDevicesDialog = false }
        )
    }
}

@Composable
private fun UnifiedMouseButton(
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
        label = "unified_mouse_btn_scale"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .scale(scale)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) PadLinkColors.KeycapPressed else PadLinkColors.SurfaceMatte)
            .border(
                1.dp,
                if (pressed) PadLinkColors.TouchBorderFallback else PadLinkColors.HairlineBorder,
                RoundedCornerShape(10.dp)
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
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun QuickChip(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) PadLinkColors.KeycapActiveBg else PadLinkColors.KeycapElevated)
            .border(
                1.dp,
                if (active) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) PadLinkColors.StatusBtCyan else PadLinkColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun ChromeIconButton(
    size: Dp = 36.dp,
    active: Boolean = false,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val bg = if (active) PadLinkColors.KeycapActiveBg else PadLinkColors.SurfaceMatte
    val border = if (active) PadLinkColors.StatusAmber.copy(alpha = 0.7f) else PadLinkColors.HairlineBorder
    val tint = if (active) PadLinkColors.StatusAmber else PadLinkColors.TextPrimary

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon(tint)
    }
}

@Composable
private fun ReconnectVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = 1.6.dp.toPx()
        val pad = 2.dp.toPx()
        drawArc(
            color = tint,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = Size(size.width - pad * 2, size.height - pad * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        val tipX = size.width * 0.79f
        val tipY = size.height * 0.22f
        drawLine(tint, Offset(tipX, tipY), Offset(tipX - 3.5.dp.toPx(), tipY), stroke, StrokeCap.Round)
        drawLine(tint, Offset(tipX, tipY), Offset(tipX, tipY - 3.5.dp.toPx()), stroke, StrokeCap.Round)
    }
}

@Composable
private fun KeyboardVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(17.dp)) {
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width * 0.06f, size.height * 0.2f),
            size = Size(size.width * 0.88f, size.height * 0.6f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx())
        )
        val dotY = size.height * 0.41f
        for (i in 0..3) {
            val x = size.width * (0.24f + i * 0.17f)
            drawCircle(color = tint, radius = 0.9.dp.toPx(), center = Offset(x, dotY))
        }
        drawLine(
            color = tint,
            start = Offset(size.width * 0.28f, size.height * 0.6f),
            end = Offset(size.width * 0.72f, size.height * 0.6f),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun GearVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val rOuter = size.minDimension * 0.44f
        val rInner = size.minDimension * 0.28f
        val stroke = 1.6.dp.toPx()
        drawCircle(color = tint, radius = rInner * 0.85f, center = c, style = Stroke(width = stroke))
        for (i in 0 until 6) {
            val angleRad = Math.toRadians((i * 60).toDouble())
            val start = Offset(
                c.x + (rInner * cos(angleRad)).toFloat(),
                c.y + (rInner * sin(angleRad)).toFloat()
            )
            val end = Offset(
                c.x + (rOuter * cos(angleRad)).toFloat(),
                c.y + (rOuter * sin(angleRad)).toFloat()
            )
            drawLine(tint, start, end, stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun SunVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val stroke = 1.5.dp.toPx()
        drawCircle(color = tint, radius = size.minDimension * 0.21f, center = c, style = Stroke(width = stroke))
        val rIn = size.minDimension * 0.34f
        val rOut = size.minDimension * 0.46f
        for (i in 0 until 8) {
            val angleRad = Math.toRadians((i * 45).toDouble())
            val start = Offset(
                c.x + (rIn * cos(angleRad)).toFloat(),
                c.y + (rIn * sin(angleRad)).toFloat()
            )
            val end = Offset(
                c.x + (rOut * cos(angleRad)).toFloat(),
                c.y + (rOut * sin(angleRad)).toFloat()
            )
            drawLine(tint, start, end, stroke, StrokeCap.Round)
        }
    }
}

private fun commonPrefixLen(a: String, b: String): Int {
    val limit = minOf(a.length, b.length)
    var i = 0
    while (i < limit && a[i] == b[i]) i++
    return i
}

private fun commonSuffixLen(a: String, b: String, maxLen: Int): Int {
    var i = 0
    while (i < maxLen && a[a.length - 1 - i] == b[b.length - 1 - i]) i++
    return i
}

private inline fun safeSend(block: () -> Unit) {
    try {
        block()
    } catch (_: Exception) {
    }
}

private fun launchDiscoverable(launch: (Intent) -> Unit) {
    try {
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
        }
        launch(intent)
    } catch (_: Exception) {
    }
}
