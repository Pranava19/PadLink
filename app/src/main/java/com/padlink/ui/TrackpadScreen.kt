package com.padlink.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LEFT_BUTTON = 1
private const val RIGHT_BUTTON = 2
private const val TAP_TIMEOUT_MS = 250L
private const val SCROLL_PX_PER_NOTCH = 28f
private const val INTER_KEY_DELAY_MS = 15L
private const val CURSOR_KEY_DELAY_MS = 25L

private val BgColor = Color(0xFF121316)
private val BarColor = Color(0xFF1C1E22)
private val SurfaceColor = Color(0xFF181A1E)
private val ScrollStripColor = Color(0xFF202329)
private val PadColor = Color(0xFF23262D)
private val PadPressedColor = Color(0xFF343944)
private val ChipBg = Color(0xFF252830)
private val ChipActiveBg = Color(0xFF2D4A66)
private val ChipBorder = Color(0xFF343842)
private val BorderColor = Color(0xFF2E323A)
private val TextPrimary = Color(0xFFE8EAED)
private val TextSecondary = Color(0xFF9AA0A6)
private val AccentColor = Color(0xFF64B5F6)
private val AccentText = Color(0xFF90CAF9)

private val BannerGreenBg = Color(0xFF1B3A24)
private val BannerGreenDot = Color(0xFF4CAF50)
private val BannerOrangeBg = Color(0xFF3D2E14)
private val BannerOrangeDot = Color(0xFFFFB74D)
private val BannerRedBg = Color(0xFF3E1C1E)
private val BannerRedDot = Color(0xFFEF5350)

private val EXTRA_NAV_KEYS = listOf(
    "Esc" to KeyMap.KEY_ESC,
    "Tab" to KeyMap.KEY_TAB,
    "Del" to KeyMap.KEY_DELETE,
    "Home" to KeyMap.KEY_HOME,
    "End" to KeyMap.KEY_END,
    "PgUp" to KeyMap.KEY_PAGE_UP,
    "PgDn" to KeyMap.KEY_PAGE_DOWN
)

private val EXTRA_FN_KEYS = listOf(
    "F1" to KeyMap.KEY_F1,
    "F2" to KeyMap.KEY_F2,
    "F3" to KeyMap.KEY_F3,
    "F4" to KeyMap.KEY_F4,
    "F5" to KeyMap.KEY_F5,
    "F6" to KeyMap.KEY_F6,
    "F7" to KeyMap.KEY_F7,
    "F8" to KeyMap.KEY_F8,
    "F9" to KeyMap.KEY_F9,
    "F10" to KeyMap.KEY_F10,
    "F11" to KeyMap.KEY_F11,
    "F12" to KeyMap.KEY_F12
)

@Composable
fun TrackpadScreen(
    transportManager: TransportManager,
    settingsRepository: SettingsRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val longPressTimeoutMs = LocalViewConfiguration.current.longPressTimeoutMillis
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    val connectionState by transportManager.state.collectAsStateWithLifecycle()
    val activeTransport by transportManager.activeTransport.collectAsStateWithLifecycle()
    val btHidState by transportManager.btHidState.collectAsStateWithLifecycle()
    val usbState by transportManager.usbState.collectAsStateWithLifecycle()

    val savedSensitivity by settingsRepository.sensitivity.collectAsStateWithLifecycle(
        initialValue = SettingsRepository.DEFAULT_SENSITIVITY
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

    var liveValue by remember { mutableStateOf(TextFieldValue("")) }
    var previousText by remember { mutableStateOf("") }
    var laptopCursorPos by remember { mutableIntStateOf(0) }
    var activeModifiers by remember { mutableIntStateOf(0) }
    var showExtraKeys by remember { mutableStateOf(false) }
    var showDevicesDialog by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var leftPressed by remember { mutableStateOf(false) }
    var rightPressed by remember { mutableStateOf(false) }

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
    val currentSensitivity by rememberUpdatedState(savedSensitivity)

    // Strict FIFO queue for live-sync keystrokes with ~15 ms spacing.
    val keyQueue = remember(transportManager) {
        Channel<Pair<KeyStroke, Int>>(Channel.UNLIMITED)
    }

    LaunchedEffect(keyQueue) {
        for ((stroke, mods) in keyQueue) {
            if (!currentConnected) continue
            safeSend { transportManager.send(InputEvent.KeyTap(stroke.usage, mods)) }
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

    // Auto-focus the live-sync text box on launch so the soft keyboard opens automatically.
    LaunchedEffect(Unit) {
        delay(150L)
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
            // Ignore if window/keyboard controller is not ready yet.
        }
    }

    val sendSpecialKey: (Int) -> Unit = { usage ->
        val mods = activeModifiers
        activeModifiers = 0
        if (currentConnected) {
            keyQueue.trySend(KeyStroke(usage, false) to mods)
        }
    }

    val transportBadge = if (activeTransport == TransportMode.USB) "USB" else "BT"
    val isBtReady = activeTransport == TransportMode.BLUETOOTH &&
        connectionState is ConnectionState.Idle &&
        btHidState is HidState.Registered

    val bannerBg = when {
        connectionState is ConnectionState.Connected -> BannerGreenBg
        connectionState is ConnectionState.Connecting || isBtReady -> BannerOrangeBg
        else -> BannerRedBg
    }
    val statusDotColor = when {
        connectionState is ConnectionState.Connected -> BannerGreenDot
        connectionState is ConnectionState.Connecting || isBtReady -> BannerOrangeDot
        else -> BannerRedDot
    }
    val statusText = when (val s = connectionState) {
        is ConnectionState.Connected -> "[$transportBadge] ${s.label}"
        ConnectionState.Connecting -> "[$transportBadge] Connecting"
        ConnectionState.Idle -> if (isBtReady) "[$transportBadge] Ready" else "[$transportBadge] Idle"
        is ConnectionState.Unavailable -> "[$transportBadge] ${s.reason}"
    }

    val compactPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = BgColor
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            // 1. Compact Top Status Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bannerBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Text(
                    text = statusText,
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        if (isImeVisible) {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        } else {
                            try {
                                focusRequester.requestFocus()
                                keyboardController?.show()
                            } catch (_: Exception) {
                                // Ignore keyboard show errors.
                            }
                        }
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                    contentPadding = compactPadding,
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = if (isImeVisible) "Hide KB" else "Show KB",
                        fontSize = 11.sp
                    )
                }
                OutlinedButton(
                    onClick = { showDevicesDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                    contentPadding = compactPadding,
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(text = "Devices", fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = { showSettings = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                    contentPadding = compactPadding,
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(text = "Settings", fontSize = 11.sp)
                }
            }

            HorizontalDivider(color = BorderColor, thickness = 1.dp)

            // 2. Top Editable Live-Sync Text Box (no manual Send button)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BarColor)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                OutlinedTextField(
                    value = liveValue,
                    onValueChange = { newValue ->
                        liveValue = newValue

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
                            // Move laptop cursor directly from laptopCursorPos to deleteEndPos (no bounce back).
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

                            // Delete removed characters.
                            repeat(deletedCount) {
                                keyQueue.trySend(KeyStroke(KeyMap.KEY_BACKSPACE, false) to 0)
                            }

                            // Insert added characters.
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

                            laptopCursorPos = prefixLen + insertedSlice.length
                        } else {
                            laptopCursorPos = prefixLen + insertedSlice.length
                        }
                    },
                    singleLine = false,
                    maxLines = 2,
                    placeholder = {
                        Text(
                            text = if (isConnected) "Type here to live-sync..." else "Connect to type",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = if (liveValue.text.isNotEmpty()) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        previousText = ""
                                        laptopCursorPos = 0
                                        liveValue = TextFieldValue("")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "×",
                                    color = TextSecondary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        null
                    },
                    visualTransformation = VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = AccentColor,
                        unfocusedBorderColor = BorderColor,
                        cursorColor = AccentColor,
                        focusedContainerColor = SurfaceColor,
                        unfocusedContainerColor = SurfaceColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }

            HorizontalDivider(color = BorderColor, thickness = 1.dp)

            // 3. Full Trackpad Region
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceColor)
                        .border(1.dp, BorderColor, RoundedCornerShape(14.dp))
                        .pointerInput(transportManager, touchSlop, longPressTimeoutMs) {
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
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
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
                                        lastUptimeMs = event.changes
                                            .maxOfOrNull { it.uptimeMillis }
                                            ?: lastUptimeMs
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.size > maxPointers) {
                                            maxPointers = pressed.size
                                            if (maxPointers > 1) {
                                                longPressJob?.cancel()
                                                longPressJob = null
                                            }
                                        }

                                        when {
                                            pressed.size == 1 -> {
                                                val change = pressed[0]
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
                                                                    InputEvent.MouseMove(
                                                                        intDx,
                                                                        intDy
                                                                    )
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                change.consume()
                                            }

                                            pressed.size >= 2 -> {
                                                var sumDx = 0f
                                                var sumDy = 0f
                                                var count = 0
                                                for (change in pressed) {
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
                                                        // Natural scrolling: drag up -> negative wheel (scroll down)
                                                        remScroll += avgDy / SCROLL_PX_PER_NOTCH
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
                                        for (change in pressed) {
                                            prevPositions[change.id] = change.position
                                        }
                                    } while (pressed.isNotEmpty())
                                } finally {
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
                                    durationMs <= TAP_TIMEOUT_MS &&
                                    totalMove <= touchSlop
                                ) {
                                    when {
                                        maxPointers == 1 && !hasMoved -> {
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
                                            safeSend {
                                                transportManager.send(
                                                    InputEvent.MouseButton(RIGHT_BUTTON, true)
                                                )
                                                transportManager.send(
                                                    InputEvent.MouseButton(RIGHT_BUTTON, false)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isConnected) {
                            "Drag to move · Tap left-click · 2-finger tap right-click\n2-finger drag to scroll · Long-press to drag"
                        } else {
                            "Not connected — open Devices to pair BT or USB"
                        },
                        color = TextSecondary.copy(alpha = 0.48f),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // Slim vertical scroll strip along the right edge (42 dp)
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ScrollStripColor)
                        .border(1.dp, BorderColor, RoundedCornerShape(14.dp))
                        .pointerInput(transportManager) {
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                val pointerId = firstDown.id
                                var prevY = firstDown.position.y
                                var remScroll = 0f

                                do {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    val active = pressed.firstOrNull { it.id == pointerId }
                                        ?: pressed.firstOrNull()
                                    if (active != null) {
                                        val dy = active.position.y - prevY
                                        prevY = active.position.y
                                        if (currentConnected && dy != 0f) {
                                            // Natural scrolling: drag up -> negative wheel (scroll down)
                                            remScroll += dy / SCROLL_PX_PER_NOTCH
                                            val notch = remScroll.toInt()
                                            if (notch != 0) {
                                                remScroll -= notch
                                                safeSend {
                                                    transportManager.send(InputEvent.Scroll(notch))
                                                }
                                            }
                                        }
                                        active.consume()
                                    }
                                } while (pressed.isNotEmpty())
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        repeat(6) {
                            Box(
                                modifier = Modifier
                                    .width(14.dp)
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(BorderColor)
                            )
                        }
                    }
                }
            }

            // 4. Left / Right Click Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MouseButtonPad(
                    label = "Left Click",
                    pressed = leftPressed,
                    buttonBit = LEFT_BUTTON,
                    isConnected = currentConnected,
                    onSendEvent = { transportManager.send(it) },
                    onPressedChange = { leftPressed = it },
                    modifier = Modifier.weight(1f)
                )
                MouseButtonPad(
                    label = "Right Click",
                    pressed = rightPressed,
                    buttonBit = RIGHT_BUTTON,
                    isConnected = currentConnected,
                    onSendEvent = { transportManager.send(it) },
                    onPressedChange = { rightPressed = it },
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = BorderColor, thickness = 1.dp)

            // 5. Modifiers + Arrows Bar (always visible directly below Left / Right click)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BarColor)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KeyChip(
                        label = "Shift",
                        active = (activeModifiers and KeyMap.MOD_LSHIFT) != 0,
                        onClick = { activeModifiers = activeModifiers xor KeyMap.MOD_LSHIFT }
                    )
                    KeyChip(
                        label = "Alt",
                        active = (activeModifiers and KeyMap.MOD_LALT) != 0,
                        onClick = { activeModifiers = activeModifiers xor KeyMap.MOD_LALT }
                    )
                    KeyChip(
                        label = "Win",
                        active = (activeModifiers and KeyMap.MOD_LMETA) != 0,
                        onClick = { activeModifiers = activeModifiers xor KeyMap.MOD_LMETA }
                    )
                    KeyChip(
                        label = "Ctrl",
                        active = (activeModifiers and KeyMap.MOD_LCTRL) != 0,
                        onClick = { activeModifiers = activeModifiers xor KeyMap.MOD_LCTRL }
                    )
                    KeyChip(label = "←", onClick = { sendSpecialKey(KeyMap.KEY_LEFT) })
                    KeyChip(label = "↑", onClick = { sendSpecialKey(KeyMap.KEY_UP) })
                    KeyChip(label = "↓", onClick = { sendSpecialKey(KeyMap.KEY_DOWN) })
                    KeyChip(label = "→", onClick = { sendSpecialKey(KeyMap.KEY_RIGHT) })
                }

                // More / Extra Keys drawer toggle button
                KeyChip(
                    label = if (showExtraKeys) "▴" else "▾",
                    active = showExtraKeys,
                    onClick = { showExtraKeys = !showExtraKeys }
                )
            }

            // 6. Collapsible Extra Keys Drawer (hidden by default)
            if (showExtraKeys) {
                HorizontalDivider(color = BorderColor, thickness = 1.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceColor)
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EXTRA_NAV_KEYS.forEach { (label, usage) ->
                            KeyChip(label = label, onClick = { sendSpecialKey(usage) })
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EXTRA_FN_KEYS.forEach { (label, usage) ->
                            KeyChip(label = label, onClick = { sendSpecialKey(usage) })
                        }
                    }
                }
            }
        }
    }

    if (showDevicesDialog) {
        val btSummary = when (val bt = btHidState) {
            is HidState.Unavailable -> "Unavailable: ${bt.reason}"
            HidState.Idle -> "Idle (initializing)"
            HidState.Registered -> "Ready (registered — pair or connect laptop)"
            is HidState.Connecting -> "Connecting: ${safeDeviceLabel(bt.device)}"
            is HidState.Connected -> "Connected: ${safeDeviceLabel(bt.device)}"
        }
        val usbSummary = when (val u = usbState) {
            is ConnectionState.Connected -> "Connected (${u.label})"
            ConnectionState.Connecting -> "Connecting"
            ConnectionState.Idle -> "Idle"
            is ConnectionState.Unavailable -> "Unavailable: ${u.reason}"
        }

        AlertDialog(
            onDismissRequest = { showDevicesDialog = false },
            containerColor = BarColor,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Devices") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Bluetooth",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )
                    Text(text = btSummary, fontSize = 12.sp)
                    if (btHidState is HidState.Unavailable) {
                        Text(
                            text = "Bluetooth mode unavailable. USB mode will be used.",
                            fontSize = 12.sp,
                            color = AccentColor
                        )
                    }

                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.BLUETOOTH_ADVERTISE
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                advertisePermissionLauncher.launch(
                                    Manifest.permission.BLUETOOTH_ADVERTISE
                                )
                            } else {
                                launchDiscoverable(discoverableLauncher::launch)
                            }
                        }
                    ) {
                        Text("Make discoverable")
                    }

                    if (btHidState is HidState.Connected || btHidState is HidState.Connecting) {
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { transportManager.disconnectBt() }
                        ) {
                            Text("Disconnect Bluetooth")
                        }
                    }

                    Text(
                        text = "Paired devices",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )

                    if (pairedDevices.isEmpty()) {
                        Text(text = "No paired devices found.", fontSize = 12.sp)
                    } else {
                        pairedDevices.forEach { device ->
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = TextPrimary
                                ),
                                onClick = {
                                    transportManager.connectBt(device)
                                    showDevicesDialog = false
                                }
                            ) {
                                Text(
                                    text = safeDeviceLabel(device),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = BorderColor)

                    Text(
                        text = "USB (adb reverse tcp:5555 tcp:5555)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )
                    Text(text = usbSummary, fontSize = 12.sp)
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { transportManager.reconnectUsb() }
                    ) {
                        Text("Reconnect USB", color = TextPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDevicesDialog = false }) {
                    Text("Close", color = AccentColor)
                }
            }
        )
    }
}

@Composable
private fun KeyChip(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val bg = if (active) ChipActiveBg else ChipBg
    val border = if (active) AccentColor else ChipBorder
    val textColor = if (active) AccentText else TextPrimary

    Box(
        modifier = Modifier
            .height(32.dp)
            .widthIn(min = 34.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun MouseButtonPad(
    label: String,
    pressed: Boolean,
    buttonBit: Int,
    isConnected: Boolean,
    onSendEvent: (InputEvent) -> Unit,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentConnected by rememberUpdatedState(isConnected)
    val currentSendEvent by rememberUpdatedState(onSendEvent)

    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) PadPressedColor else PadColor)
            .border(1.dp, BorderColor, RoundedCornerShape(10.dp))
            .pointerInput(buttonBit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    onPressedChange(true)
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
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun commonPrefixLen(a: String, b: String): Int {
    val max = minOf(a.length, b.length)
    var i = 0
    while (i < max && a[i] == b[i]) {
        i++
    }
    return i
}

private fun commonSuffixLen(a: String, b: String, maxLen: Int): Int {
    var i = 0
    while (i < maxLen && a[a.length - 1 - i] == b[b.length - 1 - i]) {
        i++
    }
    return i
}

private inline fun safeSend(block: () -> Unit) {
    try {
        block()
    } catch (_: Exception) {
        // Never crash on touch-dispatch input send errors.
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

private fun safeDeviceLabel(device: BluetoothDevice): String {
    return try {
        val name = device.name
        if (!name.isNullOrBlank()) "$name (${device.address})" else device.address
    } catch (_: SecurityException) {
        "Bluetooth device"
    } catch (_: Exception) {
        "Bluetooth device"
    }
}
