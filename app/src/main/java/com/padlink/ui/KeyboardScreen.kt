package com.padlink.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.core.input.KeyMap
import com.padlink.core.input.KeyStroke
import com.padlink.ui.theme.PadLinkColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val NAV_KEYS = listOf(
    "Esc" to KeyMap.KEY_ESC,
    "Tab" to KeyMap.KEY_TAB,
    "Home" to KeyMap.KEY_HOME,
    "End" to KeyMap.KEY_END,
    "PgUp" to KeyMap.KEY_PAGE_UP,
    "PgDn" to KeyMap.KEY_PAGE_DOWN,
    "Del" to KeyMap.KEY_DELETE
)

private val FN_KEYS = listOf(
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
fun KeyboardScreen(
    isConnected: Boolean,
    defaultDraftMode: Boolean,
    hapticEnabled: Boolean,
    customQuickKeys: List<String>,
    onQuickKeysChange: (List<String>) -> Unit,
    onEnqueueKey: (KeyStroke, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentConnected by rememberUpdatedState(isConnected)

    var draftMode by remember { mutableStateOf(defaultDraftMode) }
    var liveValue by remember { mutableStateOf(TextFieldValue("")) }
    var previousText by remember { mutableStateOf("") }
    var laptopCursorPos by remember { mutableIntStateOf(0) }
    var draftText by remember { mutableStateOf("") }
    var isSendingDraft by remember { mutableStateOf(false) }
    var activeModifiers by remember { mutableIntStateOf(0) }
    var showAddKeyDialog by remember { mutableStateOf(false) }

    val sendKey: (Int, Int) -> Unit = { usage, extraMods ->
        if (hapticEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        val mods = activeModifiers or extraMods
        activeModifiers = 0
        if (currentConnected) {
            onEnqueueKey(KeyStroke(usage, false), mods)
        }
    }

    val sendShortcut: (Int, Int) -> Unit = { usage, mods ->
        if (hapticEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        activeModifiers = 0
        if (currentConnected) {
            onEnqueueKey(KeyStroke(usage, false), mods)
        }
    }

    val toggleModifier: (Int) -> Unit = { mask ->
        if (hapticEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        activeModifiers = activeModifiers xor mask
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Live / Draft Input Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PadLinkColors.SurfaceMatte)
                .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(14.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(PadLinkColors.BgGraphite)
                        .border(1.dp, PadLinkColors.HairlineBorder, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ModePill("Live", !draftMode) { draftMode = false }
                    ModePill("Draft", draftMode) { draftMode = true }
                }

                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(PadLinkColors.KeycapElevated)
                        .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            if (draftMode) {
                                draftText = ""
                            } else {
                                liveValue = TextFieldValue("")
                                previousText = ""
                                laptopCursorPos = 0
                            }
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Clear",
                        color = PadLinkColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (draftMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "Type full line, then Send…",
                                color = PadLinkColors.TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = fieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = isConnected && !isSendingDraft && draftText.isNotEmpty(),
                        onClick = {
                            val toSend = draftText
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
                                        onEnqueueKey(stroke, mods)
                                        delay(15L)
                                    }
                                    draftText = ""
                                } finally {
                                    isSendingDraft = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PadLinkColors.StatusBtCyan,
                            contentColor = PadLinkColors.BgGraphite
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("Send", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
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
                            val deleteEndPos = prefixLen + deletedCount
                            val moveDelta = deleteEndPos - laptopCursorPos
                            if (moveDelta > 0) {
                                repeat(moveDelta) {
                                    onEnqueueKey(KeyStroke(KeyMap.KEY_RIGHT, false), 0)
                                }
                            } else if (moveDelta < 0) {
                                repeat(-moveDelta) {
                                    onEnqueueKey(KeyStroke(KeyMap.KEY_LEFT, false), 0)
                                }
                            }

                            repeat(deletedCount) {
                                onEnqueueKey(KeyStroke(KeyMap.KEY_BACKSPACE, false), 0)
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
                                onEnqueueKey(stroke, mods)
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
                            text = if (isConnected) "Type to sync immediately…" else "Connect to type",
                            color = PadLinkColors.TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    visualTransformation = VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    shape = RoundedCornerShape(10.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 2. Highlighted Failing-Key Quick Strip + Custom Quick Keys
        SectionCard(title = "Quick Keys") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                customQuickKeys.forEach { label ->
                    ShortcutKey(label) {
                        parseQuickKeyCombo(label)?.let { (usage, mods) ->
                            sendKey(usage, mods)
                        }
                    }
                }
                ShortcutKey("<") {
                    KeyMap.charToStroke('<')?.let { s ->
                        sendKey(s.usage, if (s.shift) KeyMap.MOD_LSHIFT else 0)
                    }
                }
                ShortcutKey(">") {
                    KeyMap.charToStroke('>')?.let { s ->
                        sendKey(s.usage, if (s.shift) KeyMap.MOD_LSHIFT else 0)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PadLinkColors.KeycapActiveBg)
                        .border(1.dp, PadLinkColors.StatusBtCyan.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .clickable { showAddKeyDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+",
                        color = PadLinkColors.StatusBtCyan,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WideKeycap("Space", modifier = Modifier.weight(1.6f)) {
                    sendKey(KeyMap.KEY_SPACE, 0)
                }
                WideKeycap("Backspace", modifier = Modifier.weight(1.2f)) {
                    sendKey(KeyMap.KEY_BACKSPACE, 0)
                }
                WideKeycap("Enter", accent = true, modifier = Modifier.weight(1.2f)) {
                    sendKey(KeyMap.KEY_ENTER, 0)
                }
            }
        }

        // 3. Modifier Latch Bar
        SectionCard(title = "Modifiers") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LatchPill("Ctrl", (activeModifiers and KeyMap.MOD_LCTRL) != 0, Modifier.weight(1f)) {
                    toggleModifier(KeyMap.MOD_LCTRL)
                }
                LatchPill("Alt", (activeModifiers and KeyMap.MOD_LALT) != 0, Modifier.weight(1f)) {
                    toggleModifier(KeyMap.MOD_LALT)
                }
                LatchPill("Shift", (activeModifiers and KeyMap.MOD_LSHIFT) != 0, Modifier.weight(1f)) {
                    toggleModifier(KeyMap.MOD_LSHIFT)
                }
                LatchPill("Win", (activeModifiers and KeyMap.MOD_LMETA) != 0, Modifier.weight(1f)) {
                    toggleModifier(KeyMap.MOD_LMETA)
                }
            }
        }

        // 4. System & Editing Shortcuts
        SectionCard(title = "Shortcuts") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ShortcutKey("Ctrl+C") {
                    KeyMap.charToStroke('c')?.let { sendShortcut(it.usage, KeyMap.MOD_LCTRL) }
                }
                ShortcutKey("Ctrl+V") {
                    KeyMap.charToStroke('v')?.let { sendShortcut(it.usage, KeyMap.MOD_LCTRL) }
                }
                ShortcutKey("Ctrl+Z") {
                    KeyMap.charToStroke('z')?.let { sendShortcut(it.usage, KeyMap.MOD_LCTRL) }
                }
                ShortcutKey("Alt+Tab") {
                    sendShortcut(KeyMap.KEY_TAB, KeyMap.MOD_LALT)
                }
                ShortcutKey("Win+D") {
                    KeyMap.charToStroke('d')?.let { sendShortcut(it.usage, KeyMap.MOD_LMETA) }
                }
                ShortcutKey("Win+Shift+S") {
                    KeyMap.charToStroke('s')?.let {
                        sendShortcut(it.usage, KeyMap.MOD_LMETA or KeyMap.MOD_LSHIFT)
                    }
                }
                ShortcutKey("Ctrl+Shift+Esc") {
                    sendShortcut(KeyMap.KEY_ESC, KeyMap.MOD_LCTRL or KeyMap.MOD_LSHIFT)
                }
                ShortcutKey("PrtSc") {
                    sendShortcut(KeyMap.KEY_PRINT_SCREEN, 0)
                }
            }
        }

        // 5. Navigation & Arrow Cluster
        SectionCard(title = "Navigation") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NAV_KEYS.take(4).forEach { (label, usage) ->
                            WideKeycap(label, modifier = Modifier.weight(1f)) { sendKey(usage, 0) }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NAV_KEYS.drop(4).forEach { (label, usage) ->
                            WideKeycap(label, modifier = Modifier.weight(1f)) { sendKey(usage, 0) }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                // Comfortable Arrow Key D-pad
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ArrowKey("↑") { sendKey(KeyMap.KEY_UP, 0) }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ArrowKey("←") { sendKey(KeyMap.KEY_LEFT, 0) }
                        ArrowKey("↓") { sendKey(KeyMap.KEY_DOWN, 0) }
                        ArrowKey("→") { sendKey(KeyMap.KEY_RIGHT, 0) }
                    }
                }
            }
        }

        // 6. Function Keys Row (F1–F12)
        SectionCard(title = "Function Keys") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FN_KEYS.forEach { (label, usage) ->
                    ShortcutKey(label) { sendKey(usage, 0) }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }

    if (showAddKeyDialog) {
        var input by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddKeyDialog = false },
            containerColor = PadLinkColors.BgGraphite,
            titleContentColor = PadLinkColors.TextPrimary,
            textContentColor = PadLinkColors.TextSecondary,
            title = { Text("Custom Quick Keys", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Add a key (e.g. A, /) or combo (e.g. Ctrl+S, Alt+F4). Tap a pinned key below to remove it.",
                        fontSize = 12.sp,
                        color = PadLinkColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            input = it
                            error = null
                        },
                        singleLine = true,
                        placeholder = { Text("e.g. Ctrl+S or /", color = PadLinkColors.TextSecondary) },
                        shape = RoundedCornerShape(10.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) {
                        Text(error!!, color = PadLinkColors.FaceRose, fontSize = 11.sp)
                    }
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PadLinkColors.StatusBtCyan,
                            contentColor = PadLinkColors.BgGraphite
                        ),
                        shape = RoundedCornerShape(10.dp),
                        onClick = {
                            val trimmed = input.trim()
                            when {
                                trimmed.isEmpty() -> error = "Enter a key or combo."
                                parseQuickKeyCombo(trimmed) == null -> error = "Unsupported key/combo."
                                customQuickKeys.any { it.equals(trimmed, ignoreCase = true) } ->
                                    error = "Already pinned."
                                else -> {
                                    onQuickKeysChange(customQuickKeys + trimmed)
                                    input = ""
                                    error = null
                                }
                            }
                        }
                    ) {
                        Text("Add", fontWeight = FontWeight.SemiBold)
                    }
                    if (customQuickKeys.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            customQuickKeys.forEachIndexed { idx, label ->
                                OutlinedButton(
                                    shape = RoundedCornerShape(8.dp),
                                    onClick = {
                                        onQuickKeysChange(
                                            customQuickKeys.filterIndexed { i, _ -> i != idx }
                                        )
                                    }
                                ) {
                                    Text("$label ×", color = PadLinkColors.TextPrimary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddKeyDialog = false }) {
                    Text("Done", color = PadLinkColors.StatusBtCyan)
                }
            }
        )
    }
}

private fun parseQuickKeyCombo(spec: String): Pair<Int, Int>? {
    val parts = spec.split("+").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    var mods = 0
    for (i in 0 until parts.lastIndex) {
        when (parts[i].lowercase()) {
            "ctrl", "control" -> mods = mods or KeyMap.MOD_LCTRL
            "alt" -> mods = mods or KeyMap.MOD_LALT
            "shift" -> mods = mods or KeyMap.MOD_LSHIFT
            "win", "meta", "super" -> mods = mods or KeyMap.MOD_LMETA
            else -> return null
        }
    }
    val keyPart = parts.last()
    val special = when (keyPart.lowercase()) {
        "esc", "escape" -> KeyMap.KEY_ESC
        "tab" -> KeyMap.KEY_TAB
        "enter", "return" -> KeyMap.KEY_ENTER
        "space" -> KeyMap.KEY_SPACE
        "bksp", "backspace" -> KeyMap.KEY_BACKSPACE
        "del", "delete" -> KeyMap.KEY_DELETE
        "home" -> KeyMap.KEY_HOME
        "end" -> KeyMap.KEY_END
        "pgup", "pageup" -> KeyMap.KEY_PAGE_UP
        "pgdn", "pagedown" -> KeyMap.KEY_PAGE_DOWN
        "prtsc", "printscreen" -> KeyMap.KEY_PRINT_SCREEN
        "left" -> KeyMap.KEY_LEFT
        "right" -> KeyMap.KEY_RIGHT
        "up" -> KeyMap.KEY_UP
        "down" -> KeyMap.KEY_DOWN
        "f1" -> KeyMap.KEY_F1
        "f2" -> KeyMap.KEY_F2
        "f3" -> KeyMap.KEY_F3
        "f4" -> KeyMap.KEY_F4
        "f5" -> KeyMap.KEY_F5
        "f6" -> KeyMap.KEY_F6
        "f7" -> KeyMap.KEY_F7
        "f8" -> KeyMap.KEY_F8
        "f9" -> KeyMap.KEY_F9
        "f10" -> KeyMap.KEY_F10
        "f11" -> KeyMap.KEY_F11
        "f12" -> KeyMap.KEY_F12
        else -> null
    }
    if (special != null) return special to mods
    if (keyPart.length == 1) {
        val ch = keyPart[0]
        val stroke = KeyMap.charToStroke(ch) ?: return null
        val extra = if (!ch.isLetter() && stroke.shift) KeyMap.MOD_LSHIFT else 0
        return stroke.usage to (mods or extra)
    }
    return null
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PadLinkColors.SurfaceMatte)
            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title.uppercase(),
            color = PadLinkColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        )
        content()
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(CircleShape)
            .background(if (selected) PadLinkColors.KeycapActiveBg else PadLinkColors.BgGraphite)
            .border(
                1.dp,
                if (selected) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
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

@Composable
private fun WideKeycap(
    label: String,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(1f, tween(60), label = "wide_key_scale")
    Box(
        modifier = modifier
            .height(46.dp)
            .scale(scale)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (accent) PadLinkColors.KeycapActiveBg else PadLinkColors.KeycapElevated
            )
            .border(
                1.dp,
                if (accent) PadLinkColors.StatusBtCyan.copy(alpha = 0.65f)
                else PadLinkColors.HairlineBorder,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (accent) PadLinkColors.StatusBtCyan else PadLinkColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun LatchPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) PadLinkColors.KeycapActiveBg else PadLinkColors.KeycapElevated)
            .border(
                1.dp,
                if (active) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                RoundedCornerShape(10.dp)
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
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(PadLinkColors.StatusBtCyan)
                )
            }
            Text(
                text = label,
                color = if (active) PadLinkColors.StatusBtCyan else PadLinkColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ShortcutKey(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(44.dp)
            .widthIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(PadLinkColors.KeycapElevated)
            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = PadLinkColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun ArrowKey(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(PadLinkColors.KeycapElevated)
            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = PadLinkColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = PadLinkColors.TextPrimary,
    unfocusedTextColor = PadLinkColors.TextPrimary,
    focusedBorderColor = PadLinkColors.StatusBtCyan.copy(alpha = 0.65f),
    unfocusedBorderColor = PadLinkColors.HairlineBorder,
    cursorColor = PadLinkColors.StatusBtCyan,
    focusedContainerColor = PadLinkColors.BgGraphite,
    unfocusedContainerColor = PadLinkColors.BgGraphite
)

private fun commonPrefixLen(a: String, b: String): Int {
    val max = minOf(a.length, b.length)
    var i = 0
    while (i < max && a[i] == b[i]) i++
    return i
}

private fun commonSuffixLen(a: String, b: String, maxLen: Int): Int {
    var i = 0
    while (i < maxLen && a[a.length - 1 - i] == b[b.length - 1 - i]) i++
    return i
}
