package com.padlink.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.view.InputDevice
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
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
import com.padlink.core.transport.TransportMode
import com.padlink.data.SettingsRepository
import com.padlink.transport.bt.HidState
import com.padlink.ui.theme.PadLinkColors
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val INTER_KEY_DELAY_MS = 15L
private const val CURSOR_KEY_DELAY_MS = 25L

private enum class PadLinkTab(val label: String) {
    MOUSE("Mouse"),
    KEYBOARD("Keyboard"),
    GAMEPAD("Gamepad")
}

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

    val connectionState by transportManager.state.collectAsStateWithLifecycle()
    val activeTransport by transportManager.activeTransport.collectAsStateWithLifecycle()
    val btHidState by transportManager.btHidState.collectAsStateWithLifecycle()
    val usbState by transportManager.usbState.collectAsStateWithLifecycle()

    val savedSensitivity by settingsRepository.sensitivity.collectAsStateWithLifecycle(
        initialValue = SettingsRepository.DEFAULT_SENSITIVITY
    )
    val savedScrollSpeed by settingsRepository.scrollSpeed.collectAsStateWithLifecycle(
        initialValue = SettingsRepository.DEFAULT_SCROLL_SPEED
    )
    val savedTransportMode by settingsRepository.transportMode.collectAsStateWithLifecycle(
        initialValue = TransportMode.AUTO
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

    var activeTab by rememberSaveable { mutableStateOf(PadLinkTab.MOUSE) }
    var showDevicesDialog by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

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

    val isConnected = connectionState is ConnectionState.Connected
    val currentConnected by rememberUpdatedState(isConnected)

    // Shared FIFO queue for live-sync & shortcut keystrokes (15 ms typing / 25 ms cursor & backspace).
    val keyQueue = remember(transportManager) {
        Channel<Pair<KeyStroke, Int>>(Channel.UNLIMITED)
    }

    LaunchedEffect(keyQueue) {
        for ((stroke, mods) in keyQueue) {
            if (!currentConnected) continue
            try {
                transportManager.send(InputEvent.KeyTap(stroke.usage, mods))
            } catch (_: Exception) {
                // Ignore send errors; transport surfaces state.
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
            transportMode = savedTransportMode,
            sensitivity = savedSensitivity,
            quickKeys = savedQuickKeys,
            draftMode = savedDraftMode,
            onSelectTransportMode = { mode ->
                transportManager.setMode(mode)
                scope.launch { settingsRepository.setTransportMode(mode) }
            },
            onReconnectUsb = { transportManager.reconnectUsb() },
            onSensitivityChange = { value ->
                scope.launch { settingsRepository.setSensitivity(value) }
            },
            onQuickKeysChange = { keys ->
                scope.launch { settingsRepository.setQuickKeys(keys) }
            },
            onDraftModeChange = { enabled ->
                scope.launch { settingsRepository.setDraftMode(enabled) }
            },
            onBack = { showSettings = false },
            modifier = modifier
        )
        return
    }

    val isBtReady = activeTransport == TransportMode.BLUETOOTH &&
        connectionState is ConnectionState.Idle &&
        btHidState is HidState.Registered

    val statusDotColor = when {
        connectionState is ConnectionState.Connected && activeTransport == TransportMode.USB ->
            PadLinkColors.StatusUsbEmerald
        connectionState is ConnectionState.Connected ->
            PadLinkColors.StatusBtCyan
        connectionState is ConnectionState.Connecting || isBtReady ->
            PadLinkColors.StatusAmber
        else ->
            PadLinkColors.StatusSlate
    }

    val statusLabel = when (connectionState) {
        is ConnectionState.Connected ->
            if (activeTransport == TransportMode.USB) "USB" else "BT"
        ConnectionState.Connecting ->
            if (activeTransport == TransportMode.USB) "USB…" else "BT…"
        ConnectionState.Idle ->
            if (isBtReady) "BT Ready" else "Offline"
        is ConnectionState.Unavailable ->
            "Offline"
    }

    val subtleHaptic = {
        if (savedHapticFeedback) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val fullScreenGamepad = activeTab == PadLinkTab.GAMEPAD && isLandscape

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = PadLinkColors.BgGraphite
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            if (!fullScreenGamepad) {
                // Shared Top Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Live connection pill (opens Devices sheet)
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(PadLinkColors.SurfaceMatte)
                            .border(1.dp, PadLinkColors.HairlineBorder, CircleShape)
                            .clickable {
                                subtleHaptic()
                                showDevicesDialog = true
                            }
                            .padding(horizontal = 12.dp),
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

                    // Subtle center page title / USB low-latency badge
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (activeTransport == TransportMode.USB && isConnected) {
                                "USB · Low Latency"
                            } else {
                                activeTab.label
                            },
                            color = PadLinkColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }

                    // Quick Reconnect button
                    ChromeIconButton(
                        size = 44.dp,
                        onClick = {
                            subtleHaptic()
                            if (activeTransport == TransportMode.USB) {
                                transportManager.reconnectUsb()
                            } else {
                                transportManager.reconnectBt()
                            }
                        }
                    ) { tint -> ReconnectVectorIcon(tint) }

                    // Devices & Settings button
                    ChromeIconButton(
                        size = 44.dp,
                        onClick = {
                            subtleHaptic()
                            showDevicesDialog = true
                        }
                    ) { tint -> GearVectorIcon(tint) }

                    // Keep Screen On toggle button
                    ChromeIconButton(
                        size = 44.dp,
                        active = savedKeepScreenOn,
                        onClick = {
                            subtleHaptic()
                            scope.launch { settingsRepository.setKeepScreenOn(!savedKeepScreenOn) }
                        }
                    ) { tint -> SunVectorIcon(tint) }
                }
            }

            // Active page content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTab) {
                    PadLinkTab.MOUSE -> MouseScreen(
                        transportManager = transportManager,
                        activeTransport = activeTransport,
                        isConnected = isConnected,
                        sensitivity = savedSensitivity,
                        scrollSpeed = savedScrollSpeed,
                        tapToClick = savedTapToClick,
                        naturalScroll = savedNaturalScroll,
                        hapticEnabled = savedHapticFeedback,
                        onSelectSensitivity = { value ->
                            scope.launch { settingsRepository.setSensitivity(value) }
                        }
                    )

                    PadLinkTab.KEYBOARD -> KeyboardScreen(
                        isConnected = isConnected,
                        defaultDraftMode = savedDraftMode,
                        hapticEnabled = savedHapticFeedback,
                        customQuickKeys = savedQuickKeys,
                        onQuickKeysChange = { keys ->
                            scope.launch { settingsRepository.setQuickKeys(keys) }
                        },
                        onEnqueueKey = { stroke, mods ->
                            keyQueue.trySend(stroke to mods)
                        }
                    )

                    PadLinkTab.GAMEPAD -> GamepadScreen(
                        transportManager = transportManager,
                        isConnected = isConnected,
                        sensitivity = savedSensitivity,
                        hapticEnabled = savedHapticFeedback,
                        statusDotColor = statusDotColor,
                        statusLabel = statusLabel,
                        onExitGamepad = {
                            subtleHaptic()
                            activeTab = PadLinkTab.MOUSE
                        }
                    )
                }
            }

            if (!fullScreenGamepad) {
                HorizontalDivider(color = PadLinkColors.HairlineBorder, thickness = 1.dp)

                // Shared Bottom Navigation Bar (3 tabs: Mouse | Keyboard | Gamepad)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .background(PadLinkColors.SurfaceMatte)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BottomNavTab(
                        label = PadLinkTab.MOUSE.label,
                        selected = activeTab == PadLinkTab.MOUSE,
                        compact = false,
                        onClick = {
                            subtleHaptic()
                            activeTab = PadLinkTab.MOUSE
                        },
                        icon = { tint -> MouseTabIcon(tint) },
                        modifier = Modifier.weight(1f)
                    )
                    BottomNavTab(
                        label = PadLinkTab.KEYBOARD.label,
                        selected = activeTab == PadLinkTab.KEYBOARD,
                        compact = false,
                        onClick = {
                            subtleHaptic()
                            activeTab = PadLinkTab.KEYBOARD
                        },
                        icon = { tint -> KeyboardTabIcon(tint) },
                        modifier = Modifier.weight(1f)
                    )
                    BottomNavTab(
                        label = PadLinkTab.GAMEPAD.label,
                        selected = activeTab == PadLinkTab.GAMEPAD,
                        compact = false,
                        onClick = {
                            subtleHaptic()
                            activeTab = PadLinkTab.GAMEPAD
                        },
                        icon = { tint -> GamepadTabIcon(tint) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showDevicesDialog) {
        DevicesSheet(
            activeTransport = activeTransport,
            btHidState = btHidState,
            usbState = usbState,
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
            onReconnectUsb = { transportManager.reconnectUsb() },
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
private fun ChromeIconButton(
    size: androidx.compose.ui.unit.Dp = 44.dp,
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
            .clip(RoundedCornerShape(if (size < 38.dp) 9.dp else 12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(if (size < 38.dp) 9.dp else 12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon(tint)
    }
}

@Composable
private fun BottomNavTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val bg = if (selected) PadLinkColors.KeycapActiveBg else Color.Transparent
    val border = if (selected) PadLinkColors.StatusBtCyan.copy(alpha = 0.5f) else Color.Transparent
    val tint = if (selected) PadLinkColors.StatusBtCyan else PadLinkColors.TextSecondary

    Row(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(if (compact) 8.dp else 12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(if (compact) 8.dp else 12.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        icon(tint)
        if (!compact) {
            Text(
                text = label,
                color = tint,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

@Composable
private fun MouseTabIcon(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width * 0.2f, size.height * 0.08f),
            size = Size(size.width * 0.6f, size.height * 0.84f),
            cornerRadius = CornerRadius(size.width * 0.3f, size.width * 0.3f),
            style = Stroke(width = 1.6.dp.toPx())
        )
        drawLine(
            color = tint,
            start = Offset(size.width * 0.5f, size.height * 0.25f),
            end = Offset(size.width * 0.5f, size.height * 0.45f),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun KeyboardTabIcon(tint: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width * 0.06f, size.height * 0.2f),
            size = Size(size.width * 0.88f, size.height * 0.6f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = 1.6.dp.toPx())
        )
        val dotY = size.height * 0.41f
        for (i in 0..3) {
            val x = size.width * (0.24f + i * 0.17f)
            drawCircle(color = tint, radius = 1.dp.toPx(), center = Offset(x, dotY))
        }
        drawLine(
            color = tint,
            start = Offset(size.width * 0.28f, size.height * 0.6f),
            end = Offset(size.width * 0.72f, size.height * 0.6f),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun GamepadTabIcon(tint: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width * 0.06f, size.height * 0.24f),
            size = Size(size.width * 0.88f, size.height * 0.54f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = 1.6.dp.toPx())
        )
        // Left D-pad cross
        val cx = size.width * 0.30f
        val cy = size.height * 0.51f
        val arm = 2.6.dp.toPx()
        drawLine(tint, Offset(cx - arm, cy), Offset(cx + arm, cy), 1.5.dp.toPx(), StrokeCap.Round)
        drawLine(tint, Offset(cx, cy - arm), Offset(cx, cy + arm), 1.5.dp.toPx(), StrokeCap.Round)
        // Right action dots
        drawCircle(tint, 1.2.dp.toPx(), Offset(size.width * 0.66f, size.height * 0.44f))
        drawCircle(tint, 1.2.dp.toPx(), Offset(size.width * 0.76f, size.height * 0.57f))
    }
}

@Composable
private fun ReconnectVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val stroke = 1.7.dp.toPx()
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
        drawLine(tint, Offset(tipX, tipY), Offset(tipX - 4.dp.toPx(), tipY), stroke, StrokeCap.Round)
        drawLine(tint, Offset(tipX, tipY), Offset(tipX, tipY - 4.dp.toPx()), stroke, StrokeCap.Round)
    }
}

@Composable
private fun GearVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val rOuter = size.minDimension * 0.44f
        val rInner = size.minDimension * 0.28f
        val stroke = 1.7.dp.toPx()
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
    Canvas(modifier = Modifier.size(18.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val stroke = 1.6.dp.toPx()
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

private fun launchDiscoverable(launch: (Intent) -> Unit) {
    try {
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
        }
        launch(intent)
    } catch (_: Exception) {
        // Ignore if system refuses the discoverable prompt.
    }
}
