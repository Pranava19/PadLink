package com.padlink.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import com.padlink.data.AppUpdateInfo
import com.padlink.data.OsMode
import com.padlink.data.SettingsRepository
import com.padlink.data.ThreeFingerTapAction
import com.padlink.data.TwoFingerTapAction
import com.padlink.data.UpdateChecker
import com.padlink.transport.bt.HidDescriptor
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
private const val PINCH_PX_PER_STEP = 26f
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
    val snackbarHostState = remember { SnackbarHostState() }

    val connectionState by transportManager.state.collectAsStateWithLifecycle()
    val btHidState by transportManager.btHidState.collectAsStateWithLifecycle()
    val lastError by transportManager.lastError.collectAsStateWithLifecycle()
    val isHidRegistered by transportManager.isHidRegistered.collectAsStateWithLifecycle()

    val savedSensitivity by settingsRepository.sensitivity.collectAsStateWithLifecycle(SettingsRepository.DEFAULT_SENSITIVITY)
    val savedScrollSpeed by settingsRepository.scrollSpeed.collectAsStateWithLifecycle(SettingsRepository.DEFAULT_SCROLL_SPEED)
    val savedDraftMode by settingsRepository.draftMode.collectAsStateWithLifecycle(false)
    val savedTapToClick by settingsRepository.tapToClick.collectAsStateWithLifecycle(true)
    val savedNaturalScroll by settingsRepository.naturalScroll.collectAsStateWithLifecycle(true)
    val savedHapticFeedback by settingsRepository.hapticFeedback.collectAsStateWithLifecycle(true)
    val savedScrollTickHaptics by settingsRepository.scrollTickHaptics.collectAsStateWithLifecycle(true)
    val savedKeepScreenOn by settingsRepository.keepScreenOn.collectAsStateWithLifecycle(true)
    val savedOledDimMode by settingsRepository.oledDimMode.collectAsStateWithLifecycle(false)
    val savedOsMode by settingsRepository.osMode.collectAsStateWithLifecycle(OsMode.WINDOWS)
    val savedMacros by settingsRepository.macros.collectAsStateWithLifecycle(SettingsRepository.defaultMacrosForOs(OsMode.WINDOWS))
    val savedLeftHanded by settingsRepository.leftHandedMode.collectAsStateWithLifecycle(false)
    val savedPointerAccel by settingsRepository.pointerAcceleration.collectAsStateWithLifecycle(true)
    val savedTwoFingerAction by settingsRepository.twoFingerTapAction.collectAsStateWithLifecycle(TwoFingerTapAction.RIGHT_CLICK)
    val savedThreeFingerAction by settingsRepository.threeFingerTapAction.collectAsStateWithLifecycle(ThreeFingerTapAction.MIDDLE_CLICK)
    val savedOnboardingCompleted by settingsRepository.onboardingCompleted.collectAsStateWithLifecycle(true)

    DisposableEffect(hostView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                hostView.requestUnbufferedDispatch(InputDevice.SOURCE_TOUCHSCREEN)
            } catch (_: Exception) {
            }
        }
        onDispose { }
    }

    DisposableEffect(hostView, savedKeepScreenOn) {
        hostView.keepScreenOn = savedKeepScreenOn
        onDispose { }
    }

    var showDevicesDialog by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showMacroPad by remember { mutableStateOf(false) }
    var showOnboarding by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var updateCheckStatus by remember { mutableStateOf<String?>(null) }
    var scrollInertiaJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        availableUpdate = UpdateChecker.checkForUpdate()
    }

    LaunchedEffect(savedOnboardingCompleted) {
        if (!savedOnboardingCompleted) {
            showOnboarding = true
        }
    }

    var isTrackpadTouched by remember { mutableStateOf(false) }
    var leftPressed by remember { mutableStateOf(false) }
    var rightPressed by remember { mutableStateOf(false) }
    var dragLocked by remember { mutableStateOf(false) }

    // Tap-to-click visual ripple (fires only on tap end, never during ACTION_MOVE).
    var rippleCenter by remember { mutableStateOf<Offset?>(null) }
    val rippleProgress = remember { Animatable(0f) }

    var draftMode by remember { mutableStateOf(savedDraftMode) }
    var textValue by remember { mutableStateOf(TextFieldValue("")) }
    var previousText by remember { mutableStateOf("") }
    var laptopCursorPos by remember { mutableIntStateOf(0) }
    var activeModifiers by remember { mutableIntStateOf(0) }
    var isSendingDraft by remember { mutableStateOf(false) }

    DisposableEffect(transportManager) {
        onDispose {
            scrollInertiaJob?.cancel()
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
    val currentScrollTickHaptics by rememberUpdatedState(savedScrollTickHaptics)
    val currentOsMode by rememberUpdatedState(savedOsMode)
    val currentPointerAccel by rememberUpdatedState(savedPointerAccel)
    val currentTwoFingerAction by rememberUpdatedState(savedTwoFingerAction)
    val currentThreeFingerAction by rememberUpdatedState(savedThreeFingerAction)

    LaunchedEffect(isConnected) {
        if (!isConnected && dragLocked) dragLocked = false
    }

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
        if (granted) launchDiscoverable(discoverableLauncher::launch)
    }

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
            osMode = savedOsMode,
            sensitivity = savedSensitivity,
            leftHandedMode = savedLeftHanded,
            pointerAcceleration = savedPointerAccel,
            twoFingerTapAction = savedTwoFingerAction,
            threeFingerTapAction = savedThreeFingerAction,
            tapHaptics = savedHapticFeedback,
            scrollTickHaptics = savedScrollTickHaptics,
            keepScreenOn = savedKeepScreenOn,
            oledDimMode = savedOledDimMode,
            draftMode = savedDraftMode,
            updateCheckStatus = updateCheckStatus,
            isCheckingUpdates = isCheckingUpdates,
            onOsModeChange = { scope.launch { settingsRepository.setOsMode(it) } },
            onSensitivityChange = { scope.launch { settingsRepository.setSensitivity(it) } },
            onLeftHandedModeChange = { scope.launch { settingsRepository.setLeftHandedMode(it) } },
            onPointerAccelerationChange = { scope.launch { settingsRepository.setPointerAcceleration(it) } },
            onTwoFingerTapActionChange = { scope.launch { settingsRepository.setTwoFingerTapAction(it) } },
            onThreeFingerTapActionChange = { scope.launch { settingsRepository.setThreeFingerTapAction(it) } },
            onTapHapticsChange = { scope.launch { settingsRepository.setHapticFeedback(it) } },
            onScrollTickHapticsChange = { scope.launch { settingsRepository.setScrollTickHaptics(it) } },
            onKeepScreenOnChange = { scope.launch { settingsRepository.setKeepScreenOn(it) } },
            onOledDimModeChange = { scope.launch { settingsRepository.setOledDimMode(it) } },
            onDraftModeChange = {
                draftMode = it
                scope.launch { settingsRepository.setDraftMode(it) }
            },
            onCheckForUpdates = {
                if (!isCheckingUpdates) {
                    isCheckingUpdates = true
                    updateCheckStatus = null
                    scope.launch {
                        val found = UpdateChecker.checkForUpdate()
                        isCheckingUpdates = false
                        if (found != null) {
                            availableUpdate = found
                            updateCheckStatus = "Update available: ${found.versionTag}"
                            showSettings = false
                        } else {
                            updateCheckStatus = "You're up to date"
                        }
                    }
                }
            },
            onShowOnboarding = {
                showSettings = false
                showOnboarding = true
            },
            onBack = { showSettings = false },
            modifier = modifier
        )
        return
    }

    val isBtReady = connectionState is ConnectionState.Idle && btHidState is HidState.Registered
    val statusDotColor = when {
        connectionState is ConnectionState.Connected -> PadLinkColors.StatusBtCyan
        connectionState is ConnectionState.Connecting || isBtReady -> PadLinkColors.StatusAmber
        else -> PadLinkColors.StatusSlate
    }
    val statusLabel = when (connectionState) {
        is ConnectionState.Connected -> "BT"
        ConnectionState.Connecting -> "Connecting…"
        ConnectionState.Idle -> if (isBtReady) "BT Ready" else "Offline"
        is ConnectionState.Unavailable -> "Offline"
    }

    val isConnecting = connectionState is ConnectionState.Connecting
    val pulseTransition = rememberInfiniteTransition(label = "bt_dot_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bt_dot_alpha"
    )
    val effectiveDotAlpha = if (isConnecting) pulseAlpha else 1f

    val bgColor = if (savedOledDimMode) Color.Black else PadLinkColors.BgGraphite
    val surfaceColor = if (savedOledDimMode) Color(0xFF0A0B0D) else PadLinkColors.SurfaceMatte
    val borderColor = if (savedOledDimMode) Color(0xFF15181E) else PadLinkColors.HairlineBorder

    val subtleHaptic = {
        if (savedHapticFeedback) {
            hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val keyClickHaptic = {
        if (currentHapticEnabled) {
            hostView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    val scrollTickHaptic = {
        if (currentScrollTickHaptics) {
            hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val triggerRipple: (Offset) -> Unit = { pos ->
        rippleCenter = pos
        scope.launch {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(1f, animationSpec = tween(260))
            rippleCenter = null
        }
    }

    val toggleModifier: (Int) -> Unit = { mask ->
        subtleHaptic()
        activeModifiers = activeModifiers xor mask
    }

    val sendZoomStep: (Boolean) -> Unit = { zoomIn ->
        if (currentConnected) {
            if (currentOsMode == OsMode.MACOS) {
                val usage = if (zoomIn) 0x2E else 0x2D // '=' / '-'
                safeSend {
                    transportManager.send(InputEvent.KeyTap(usage, KeyMap.MOD_LMETA))
                }
            } else {
                safeSend {
                    transportManager.send(InputEvent.Modifier(KeyMap.MOD_LCTRL, true))
                    transportManager.send(InputEvent.Scroll(dy = if (zoomIn) 1 else -1))
                    transportManager.send(InputEvent.Modifier(KeyMap.MOD_LCTRL, false))
                }
            }
        }
    }

    val handleThreeFingerTap = {
        when (currentThreeFingerAction) {
            ThreeFingerTapAction.MIDDLE_CLICK -> {
                safeSend {
                    transportManager.send(InputEvent.MouseButton(MIDDLE_BUTTON, true))
                    transportManager.send(InputEvent.MouseButton(MIDDLE_BUTTON, false))
                }
            }
            ThreeFingerTapAction.TASK_VIEW -> {
                val (usage, mods) = when (currentOsMode) {
                    OsMode.WINDOWS -> KeyMap.KEY_TAB to KeyMap.MOD_LMETA
                    OsMode.MACOS -> KeyMap.KEY_UP to KeyMap.MOD_LCTRL
                    OsMode.LINUX -> KeyMap.KEY_TAB to KeyMap.MOD_LALT
                }
                keyQueue.trySend(KeyStroke(usage, false) to mods)
            }
            ThreeFingerTapAction.PLAY_PAUSE -> {
                safeSend {
                    transportManager.send(InputEvent.ConsumerTap(HidDescriptor.CONSUMER_PLAY_PAUSE))
                }
            }
        }
    }

    val handlePaste: () -> Unit = {
        subtleHaptic()
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = clipboard?.primaryClip
            val desc = clipboard?.primaryClipDescription
            if (clip == null || clip.itemCount == 0) {
                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            } else {
                val item = clip.getItemAt(0)
                val mime = desc?.let { if (it.mimeTypeCount > 0) it.getMimeType(0) else null }
                val hasImageMime = desc?.hasMimeType("image/*") == true || mime?.startsWith("image/") == true
                val imageUri = item.uri
                val resolverType = if (imageUri != null) {
                    try { context.contentResolver.getType(imageUri) } catch (_: Exception) { null }
                } else null
                val isImage = hasImageMime || resolverType?.startsWith("image/") == true

                if (isImage) {
                    scope.launch {
                        if (imageUri != null) {
                            val result = snackbarHostState.showSnackbar(
                                message = "Bluetooth HID supports text only. Share image?",
                                actionLabel = "Share",
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                try {
                                    val shareType = resolverType?.takeIf { it.startsWith("image/") }
                                        ?: mime?.takeIf { it.startsWith("image/") }
                                        ?: "image/*"
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = shareType
                                        putExtra(Intent.EXTRA_STREAM, imageUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share image"))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "No app available to share image", Toast.LENGTH_SHORT).show()
                                }
                            }
                        } else {
                            snackbarHostState.showSnackbar(
                                message = "Bluetooth HID supports text only.",
                                duration = SnackbarDuration.Short
                            )
                        }
                    }
                } else {
                    val pastedText = item.coerceToText(context)?.toString().orEmpty()
                    when {
                        pastedText.isEmpty() ->
                            Toast.makeText(context, "Clipboard has no text", Toast.LENGTH_SHORT).show()
                        !currentConnected ->
                            Toast.makeText(context, "Connect to a Bluetooth host first", Toast.LENGTH_SHORT).show()
                        else -> {
                            for (ch in pastedText) {
                                val stroke = if (ch == '\n' || ch == '\r') {
                                    KeyStroke(KeyMap.KEY_ENTER, false)
                                } else {
                                    KeyMap.charToStroke(ch) ?: continue
                                }
                                keyQueue.trySend(stroke to (if (stroke.shift) KeyMap.MOD_LSHIFT else 0))
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to read clipboard", Toast.LENGTH_SHORT).show()
        }
    }

    val activeTrackpadBorder = when {
        !isTrackpadTouched -> borderColor
        isConnected -> PadLinkColors.StatusBtCyan.copy(alpha = if (savedOledDimMode) 0.4f else 0.6f)
        else -> PadLinkColors.TouchBorderFallback
    }

    val primaryModMask = if (savedOsMode == OsMode.MACOS) KeyMap.MOD_LMETA else KeyMap.MOD_LCTRL
    val primaryModLabel = if (savedOsMode == OsMode.MACOS) "Cmd" else "Ctrl"

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = bgColor,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = PadLinkColors.SurfaceMatte,
                    contentColor = PadLinkColors.TextPrimary,
                    actionColor = PadLinkColors.StatusBtCyan,
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 1. Minimal Top Action Bar (40.dp): BT pill | Keyboard Toggle | Settings gear
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(PadLinkColors.SurfaceMatte)
                        .clickable {
                            subtleHaptic()
                            showDevicesDialog = true
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusDotColor.copy(alpha = effectiveDotAlpha))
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

                // One-tap Paste (types text over BT HID; offers share sheet for images)
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PadLinkColors.SurfaceMatte)
                        .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(10.dp))
                        .clickable(onClick = handlePaste)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Paste",
                        color = PadLinkColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                ChromeIconButton(36.dp, active = imeVisible, onClick = {
                    subtleHaptic()
                    if (imeVisible) {
                        keyboardController?.hide()
                    } else {
                        try { focusRequester.requestFocus() } catch (_: Exception) {}
                        keyboardController?.show()
                    }
                }) { tint -> KeyboardVectorIcon(tint) }

                ChromeIconButton(36.dp, onClick = {
                    subtleHaptic()
                    showDevicesDialog = true
                }) { tint -> GearVectorIcon(tint) }
            }

            // 2. Flexible Trackpad + Scroll Rail (mirrored if Left-Handed mode is on)
            val scrollRail: @Composable () -> Unit = {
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
                                            val pxPerNotch = BASE_SCROLL_PX_PER_NOTCH / currentScrollSpeed
                                            remScroll += (dy * dir) / pxPerNotch
                                            val notch = remScroll.toInt()
                                            if (notch != 0) {
                                                remScroll -= notch
                                                scrollTickHaptic()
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

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (savedLeftHanded) scrollRail()

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .background(surfaceColor)
                        .border(1.dp, activeTrackpadBorder, RoundedCornerShape(18.dp))
                        .pointerInput(transportManager, touchSlop, longPressTimeoutMs) {
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                scrollInertiaJob?.cancel()
                                scrollInertiaJob = null
                                isTrackpadTouched = true
                                val tapPos = firstDown.position
                                val gestureStartMs = firstDown.uptimeMillis
                                var lastUptimeMs = firstDown.uptimeMillis
                                var lastScrollTimeMs = firstDown.uptimeMillis
                                var scrollVelNotchPerFrame = 0f
                                var maxPointers = 1
                                var totalMove = 0f
                                var hasMoved = false
                                var isScrolling = false
                                var remX = 0f
                                var remY = 0f
                                var remScrollY = 0f
                                var remScrollX = 0f
                                var prevPinchDist = -1f
                                var remPinch = 0f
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
                                            transportManager.send(InputEvent.MouseButton(LEFT_BUTTON, true))
                                        }
                                    }
                                }

                                try {
                                    do {
                                        val event = awaitPointerEvent()
                                        val changes = event.changes
                                        var pressedCount = 0
                                        var singlePressed = changes.firstOrNull()
                                        var p1: Offset? = null
                                        var p2: Offset? = null
                                        for (i in changes.indices) {
                                            val c = changes[i]
                                            if (c.uptimeMillis > lastUptimeMs) lastUptimeMs = c.uptimeMillis
                                            if (c.pressed) {
                                                if (pressedCount == 0) {
                                                    singlePressed = c
                                                    p1 = c.position
                                                } else if (pressedCount == 1) {
                                                    p2 = c.position
                                                }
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
                                                prevPinchDist = -1f
                                                val change = singlePressed
                                                val prev = prevPositions[change.id]
                                                if (prev != null && maxPointers == 1) {
                                                    val dx = change.position.x - prev.x
                                                    val dy = change.position.y - prev.y
                                                    val dist = hypot(dx, dy)
                                                    totalMove += dist
                                                    if (totalMove > touchSlop) {
                                                        hasMoved = true
                                                        if (!dragActive.get()) {
                                                            longPressJob?.cancel()
                                                            longPressJob = null
                                                        }
                                                    }
                                                    if (hasMoved && currentConnected && (dx != 0f || dy != 0f)) {
                                                        val accel = if (currentPointerAccel) {
                                                            (1f + (dist / 18f).coerceAtMost(1.8f))
                                                        } else 1f
                                                        val scale = currentSensitivity * accel
                                                        remX += dx * scale
                                                        remY += dy * scale
                                                        val intDx = remX.toInt()
                                                        val intDy = remY.toInt()
                                                        if (intDx != 0 || intDy != 0) {
                                                            remX -= intDx
                                                            remY -= intDy
                                                            safeSend {
                                                                transportManager.send(InputEvent.MouseMove(intDx, intDy))
                                                            }
                                                        }
                                                    }
                                                }
                                                change.consume()
                                            }

                                            pressedCount >= 2 -> {
                                                // Two-finger pinch-to-zoom detection
                                                if (pressedCount == 2 && p1 != null && p2 != null) {
                                                    val curDist = hypot(p2.x - p1.x, p2.y - p1.y)
                                                    if (prevPinchDist >= 0f) {
                                                        val deltaDist = curDist - prevPinchDist
                                                        remPinch += deltaDist
                                                        if (abs(remPinch) >= PINCH_PX_PER_STEP) {
                                                            val zoomIn = remPinch > 0f
                                                            remPinch = 0f
                                                            isScrolling = true
                                                            sendZoomStep(zoomIn)
                                                        }
                                                    }
                                                    prevPinchDist = curDist
                                                }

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
                                                    if (totalMove > touchSlop) isScrolling = true
                                                    if (isScrolling && currentConnected) {
                                                        val dir = if (currentNaturalScroll) 1f else -1f
                                                        val pxPerNotch = BASE_SCROLL_PX_PER_NOTCH / currentScrollSpeed
                                                        val notchStepY = (avgDy * dir) / pxPerNotch
                                                        val notchStepX = (-avgDx * dir) / pxPerNotch
                                                        val dt = (lastUptimeMs - lastScrollTimeMs).coerceAtLeast(1L).toFloat()
                                                        lastScrollTimeMs = lastUptimeMs
                                                        val instantVel = (notchStepY / dt) * 16f
                                                        scrollVelNotchPerFrame = scrollVelNotchPerFrame * 0.5f + instantVel * 0.5f
                                                        remScrollY += notchStepY
                                                        remScrollX += notchStepX
                                                        val vNotch = remScrollY.toInt()
                                                        val hNotch = remScrollX.toInt()
                                                        if (vNotch != 0 || hNotch != 0) {
                                                            remScrollY -= vNotch
                                                            remScrollX -= hNotch
                                                            scrollTickHaptic()
                                                            safeSend {
                                                                transportManager.send(InputEvent.Scroll(dy = vNotch, dx = hNotch))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        prevPositions.clear()
                                        for (i in changes.indices) {
                                            val change = changes[i]
                                            if (change.pressed) prevPositions[change.id] = change.position
                                        }
                                    } while (pressedCount > 0)
                                } finally {
                                    isTrackpadTouched = false
                                    gestureEnded.set(true)
                                    longPressJob?.cancel()
                                    if (dragActive.compareAndSet(true, false)) {
                                        safeSend {
                                            transportManager.send(InputEvent.MouseButton(LEFT_BUTTON, false))
                                        }
                                    }
                                    // Gentle 2-finger scroll inertia deceleration on release
                                    if (isScrolling && currentConnected && abs(scrollVelNotchPerFrame) > 0.25f) {
                                        val initialVel = scrollVelNotchPerFrame.coerceIn(-4f, 4f)
                                        scrollInertiaJob = scope.launch {
                                            var vel = initialVel
                                            var acc = 0f
                                            while (currentConnected && abs(vel) > 0.12f) {
                                                delay(16L)
                                                acc += vel
                                                val notch = acc.toInt()
                                                if (notch != 0) {
                                                    acc -= notch
                                                    safeSend {
                                                        transportManager.send(InputEvent.Scroll(dy = notch, dx = 0))
                                                    }
                                                }
                                                vel *= 0.86f
                                            }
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
                                            keyClickHaptic()
                                            triggerRipple(tapPos)
                                            safeSend {
                                                transportManager.send(InputEvent.MouseButton(LEFT_BUTTON, true))
                                                transportManager.send(InputEvent.MouseButton(LEFT_BUTTON, false))
                                            }
                                        }

                                        maxPointers == 2 && !isScrolling -> {
                                            keyClickHaptic()
                                            triggerRipple(tapPos)
                                            val btn = if (currentTwoFingerAction == TwoFingerTapAction.MIDDLE_CLICK) {
                                                MIDDLE_BUTTON
                                            } else RIGHT_BUTTON
                                            safeSend {
                                                transportManager.send(InputEvent.MouseButton(btn, true))
                                                transportManager.send(InputEvent.MouseButton(btn, false))
                                            }
                                        }

                                        maxPointers == 3 && !isScrolling -> {
                                            keyClickHaptic()
                                            triggerRipple(tapPos)
                                            handleThreeFingerTap()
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

                        // Subtle matte tap-to-click ripple
                        val rc = rippleCenter
                        if (rc != null) {
                            val p = rippleProgress.value
                            drawCircle(
                                color = PadLinkColors.StatusBtCyan.copy(alpha = (1f - p) * 0.35f),
                                radius = 12.dp.toPx() + (28.dp.toPx() * p),
                                center = rc,
                                style = Stroke(width = 1.6.dp.toPx())
                            )
                        }
                    }

                    val hintAlpha by animateFloatAsState(
                        targetValue = if (isTrackpadTouched) 0f else if (pairedDevices.isEmpty() && !isConnected) 0.58f else 0.36f,
                        animationSpec = tween(durationMillis = 140),
                        label = "trackpad_hint_alpha"
                    )
                    Text(
                        text = when {
                            isConnected -> "Trackpad · Pinch zoom · 2-finger scroll"
                            pairedDevices.isEmpty() -> "Tap BT to pair a laptop"
                            else -> "Tap BT pill to connect"
                        },
                        color = PadLinkColors.TextSecondary.copy(alpha = hintAlpha),
                        fontSize = if (pairedDevices.isEmpty() && !isConnected) 13.sp else 11.sp,
                        fontWeight = if (pairedDevices.isEmpty() && !isConnected) FontWeight.Medium else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(if (pairedDevices.isEmpty() && !isConnected) Alignment.Center else Alignment.BottomCenter)
                            .padding(bottom = if (pairedDevices.isEmpty() && !isConnected) 0.dp else 10.dp)
                    )
                }

                if (!savedLeftHanded) scrollRail()
            }

            // 3. Compact Mouse Controls Strip (40.dp, swaps L/R in Left-Handed mode)
            val leftBtn: @Composable (Modifier) -> Unit = { m ->
                UnifiedMouseButton(
                    label = "Left",
                    pressed = leftPressed || dragLocked,
                    buttonBit = LEFT_BUTTON,
                    isConnected = currentConnected,
                    hapticEnabled = savedHapticFeedback,
                    onSendEvent = { event ->
                        if (dragLocked && event is InputEvent.MouseButton && !event.down) {
                        } else transportManager.send(event)
                    },
                    onPressedChange = { leftPressed = it },
                    modifier = m
                )
            }
            val rightBtn: @Composable (Modifier) -> Unit = { m ->
                UnifiedMouseButton(
                    label = "Right",
                    pressed = rightPressed,
                    buttonBit = RIGHT_BUTTON,
                    isConnected = currentConnected,
                    hapticEnabled = savedHapticFeedback,
                    onSendEvent = { transportManager.send(it) },
                    onPressedChange = { rightPressed = it },
                    modifier = m
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (savedLeftHanded) rightBtn(Modifier.weight(1f)) else leftBtn(Modifier.weight(1f))

                Box(
                    modifier = Modifier
                        .width(56.dp)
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
                                safeSend { transportManager.send(InputEvent.MouseButton(LEFT_BUTTON, next)) }
                            } else dragLocked = false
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

                if (savedLeftHanded) leftBtn(Modifier.weight(1f)) else rightBtn(Modifier.weight(1f))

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

            // 4. Clean 4-Button Equal-Width Modifier Strip: Win | Shift | Ctrl | Alt
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val osLabel = if (savedOsMode == OsMode.MACOS) "Opt" else "Win"
                QuickChip(
                    label = osLabel,
                    active = (activeModifiers and KeyMap.MOD_LMETA) != 0,
                    modifier = Modifier.weight(1f)
                ) { toggleModifier(KeyMap.MOD_LMETA) }
                QuickChip(
                    label = "Shift",
                    active = (activeModifiers and KeyMap.MOD_LSHIFT) != 0,
                    modifier = Modifier.weight(1f)
                ) { toggleModifier(KeyMap.MOD_LSHIFT) }
                QuickChip(
                    label = primaryModLabel,
                    active = (activeModifiers and primaryModMask) != 0,
                    modifier = Modifier.weight(1f)
                ) { toggleModifier(primaryModMask) }
                QuickChip(
                    label = "Alt",
                    active = (activeModifiers and KeyMap.MOD_LALT) != 0,
                    modifier = Modifier.weight(1f)
                ) { toggleModifier(KeyMap.MOD_LALT) }
            }

            // 5. Native Phone Keyboard Input Bar (Pinned Bottom, with suggestions/autocorrect)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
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
                                repeat(moveDelta) { keyQueue.trySend(KeyStroke(KeyMap.KEY_RIGHT, false) to 0) }
                            } else if (moveDelta < 0) {
                                repeat(-moveDelta) { keyQueue.trySend(KeyStroke(KeyMap.KEY_LEFT, false) to 0) }
                            }
                            repeat(deletedCount) { keyQueue.trySend(KeyStroke(KeyMap.KEY_BACKSPACE, false) to 0) }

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
                                Text("✕", color = PadLinkColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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

                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isConnected) PadLinkColors.StatusBtCyan else PadLinkColors.KeycapElevated)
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
                                            keyQueue.trySend(stroke to (if (stroke.shift) KeyMap.MOD_LSHIFT else 0))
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

    availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            containerColor = PadLinkColors.BgGraphite,
            titleContentColor = PadLinkColors.TextPrimary,
            textContentColor = PadLinkColors.TextSecondary,
            title = {
                Text(
                    text = "Update available (${update.versionTag})",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PadLinkColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = if (update.releaseNotes.isNotBlank()) {
                        update.releaseNotes
                    } else {
                        "A newer version of PadLink is available on GitHub Releases."
                    },
                    fontSize = 12.sp,
                    color = PadLinkColors.TextSecondary
                )
            },
            dismissButton = {
                TextButton(onClick = { availableUpdate = null }) {
                    Text("Later", color = PadLinkColors.TextSecondary)
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PadLinkColors.StatusBtCyan,
                        contentColor = PadLinkColors.BgGraphite
                    ),
                    shape = RoundedCornerShape(10.dp),
                    onClick = {
                        val url = update.downloadUrl
                        availableUpdate = null
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {
                            Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Download", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showOnboarding) {
        PairingOnboardingSheet(
            onOpenDiscoverable = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED
                ) {
                    advertisePermissionLauncher.launch(Manifest.permission.BLUETOOTH_ADVERTISE)
                } else launchDiscoverable(discoverableLauncher::launch)
            },
            onDone = {
                showOnboarding = false
                scope.launch { settingsRepository.setOnboardingCompleted(true) }
            }
        )
    }

    if (showMacroPad) {
        MacroPadDialog(
            macros = savedMacros,
            osMode = savedOsMode,
            onRunMacro = { item ->
                subtleHaptic()
                if (currentConnected) {
                    resolveMacroKeyUsage(item.keyName)?.let { usage ->
                        keyQueue.trySend(KeyStroke(usage, false) to item.modifiers)
                    }
                } else {
                    Toast.makeText(context, "Connect to a Bluetooth host first", Toast.LENGTH_SHORT).show()
                }
            },
            onSaveMacros = { updated ->
                scope.launch { settingsRepository.setMacros(updated) }
            },
            onDismiss = { showMacroPad = false }
        )
    }

    if (showDevicesDialog) {
        DevicesSheet(
            btHidState = btHidState,
            adapterEnabled = transportManager.isBluetoothEnabled(),
            isHidRegistered = isHidRegistered,
            lastError = lastError,
            pairedDevices = pairedDevices,
            sensitivity = savedSensitivity,
            scrollSpeed = savedScrollSpeed,
            tapToClick = savedTapToClick,
            naturalScroll = savedNaturalScroll,
            hapticFeedback = savedHapticFeedback,
            scrollTickHaptics = savedScrollTickHaptics,
            leftHandedMode = savedLeftHanded,
            pointerAcceleration = savedPointerAccel,
            onDiscoverable = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED
                ) {
                    advertisePermissionLauncher.launch(Manifest.permission.BLUETOOTH_ADVERTISE)
                } else launchDiscoverable(discoverableLauncher::launch)
            },
            onConnectBt = { device ->
                val addr = try { device.address } catch (_: Exception) { null }
                if (!addr.isNullOrBlank()) {
                    scope.launch { settingsRepository.setLastDeviceAddress(addr) }
                }
                transportManager.switchBtDevice(device)
            },
            onDisconnectBt = { transportManager.disconnectBt() },
            onSensitivityChange = { scope.launch { settingsRepository.setSensitivity(it) } },
            onScrollSpeedChange = { scope.launch { settingsRepository.setScrollSpeed(it) } },
            onTapToClickChange = { scope.launch { settingsRepository.setTapToClick(it) } },
            onNaturalScrollChange = { scope.launch { settingsRepository.setNaturalScroll(it) } },
            onHapticFeedbackChange = { scope.launch { settingsRepository.setHapticFeedback(it) } },
            onScrollTickHapticsChange = { scope.launch { settingsRepository.setScrollTickHaptics(it) } },
            onLeftHandedModeChange = { scope.launch { settingsRepository.setLeftHandedMode(it) } },
            onPointerAccelerationChange = { scope.launch { settingsRepository.setPointerAcceleration(it) } },
            onOpenMacroPad = {
                showDevicesDialog = false
                showMacroPad = true
            },
            onOpenAdvancedSettings = {
                showDevicesDialog = false
                showSettings = true
            },
            onDismiss = { showDevicesDialog = false }
        )
    }
}

private fun quickKeyUsage(label: String): Int? = when (label) {
    "Bksp" -> KeyMap.KEY_BACKSPACE
    "Enter" -> KeyMap.KEY_ENTER
    "Esc" -> KeyMap.KEY_ESC
    "Tab" -> KeyMap.KEY_TAB
    "Del" -> KeyMap.KEY_DELETE
    "Home" -> KeyMap.KEY_HOME
    "End" -> KeyMap.KEY_END
    "PgUp" -> KeyMap.KEY_PAGE_UP
    "PgDn" -> KeyMap.KEY_PAGE_DOWN
    "Up" -> KeyMap.KEY_UP
    "Down" -> KeyMap.KEY_DOWN
    "Left" -> KeyMap.KEY_LEFT
    "Right" -> KeyMap.KEY_RIGHT
    "PrtSc" -> KeyMap.KEY_PRINT_SCREEN
    "F1" -> KeyMap.KEY_F1
    "F2" -> KeyMap.KEY_F2
    "F3" -> KeyMap.KEY_F3
    "F4" -> KeyMap.KEY_F4
    "F5" -> KeyMap.KEY_F5
    "F6" -> KeyMap.KEY_F6
    "F7" -> KeyMap.KEY_F7
    "F8" -> KeyMap.KEY_F8
    "F9" -> KeyMap.KEY_F9
    "F10" -> KeyMap.KEY_F10
    "F11" -> KeyMap.KEY_F11
    "F12" -> KeyMap.KEY_F12
    else -> null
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
    val hostView = LocalView.current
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
                    if (currentHaptic) hostView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    if (currentConnected) safeSend { currentSendEvent(InputEvent.MouseButton(buttonBit, true)) }
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        onPressedChange(false)
                        if (currentConnected) safeSend { currentSendEvent(InputEvent.MouseButton(buttonBit, false)) }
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) PadLinkColors.KeycapActiveBg else PadLinkColors.SurfaceMatte)
            .border(
                if (active) 1.2.dp else 1.dp,
                if (active) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (active) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(PadLinkColors.StatusBtCyan)
                )
            }
            Text(
                text = label,
                color = if (active) PadLinkColors.StatusBtCyan else PadLinkColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
        }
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
    val border = if (active) PadLinkColors.StatusBtCyan.copy(alpha = 0.7f) else PadLinkColors.HairlineBorder
    val tint = if (active) PadLinkColors.StatusBtCyan else PadLinkColors.TextPrimary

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
private fun MediaVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.2f)
            lineTo(size.width * 0.8f, size.height * 0.5f)
            lineTo(size.width * 0.28f, size.height * 0.8f)
            close()
        }
        drawPath(path, color = tint)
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
            drawLine(
                tint,
                Offset(c.x + (rInner * cos(angleRad)).toFloat(), c.y + (rInner * sin(angleRad)).toFloat()),
                Offset(c.x + (rOuter * cos(angleRad)).toFloat(), c.y + (rOuter * sin(angleRad)).toFloat()),
                stroke,
                StrokeCap.Round
            )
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
            drawLine(
                tint,
                Offset(c.x + (rIn * cos(angleRad)).toFloat(), c.y + (rIn * sin(angleRad)).toFloat()),
                Offset(c.x + (rOut * cos(angleRad)).toFloat(), c.y + (rOut * sin(angleRad)).toFloat()),
                stroke,
                StrokeCap.Round
            )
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
