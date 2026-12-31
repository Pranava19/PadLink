package com.padlink.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.core.input.KeyMap
import com.padlink.data.MacroItem
import com.padlink.data.OsMode
import com.padlink.data.SettingsRepository
import com.padlink.transport.bt.HidDescriptor
import com.padlink.ui.theme.PadLinkColors

@Composable
fun MediaPresentationBar(
    onConsumerTap: (Int) -> Unit,
    onKeyTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PadLinkColors.SurfaceMatte)
            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(12.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MediaChip("Prev") { onConsumerTap(HidDescriptor.CONSUMER_PREV_TRACK) }
        MediaChip("Play/Pause", accent = true) { onConsumerTap(HidDescriptor.CONSUMER_PLAY_PAUSE) }
        MediaChip("Next") { onConsumerTap(HidDescriptor.CONSUMER_NEXT_TRACK) }
        MediaChip("Vol−") { onConsumerTap(HidDescriptor.CONSUMER_VOL_DOWN) }
        MediaChip("Vol+") { onConsumerTap(HidDescriptor.CONSUMER_VOL_UP) }
        MediaChip("Mute") { onConsumerTap(HidDescriptor.CONSUMER_MUTE) }
        MediaChip("Slide ←") { onKeyTap(KeyMap.KEY_LEFT) }
        MediaChip("Slide →") { onKeyTap(KeyMap.KEY_RIGHT) }
        MediaChip("F5 Show", accent = true) { onKeyTap(KeyMap.KEY_F5) }
    }
}

@Composable
private fun MediaChip(label: String, accent: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (accent) PadLinkColors.KeycapActiveBg else PadLinkColors.KeycapElevated)
            .border(
                1.dp,
                if (accent) PadLinkColors.StatusBtCyan.copy(alpha = 0.7f) else PadLinkColors.HairlineBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (accent) PadLinkColors.StatusBtCyan else PadLinkColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun NumpadDialog(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PadLinkColors.BgGraphite,
        title = {
            Text(
                text = "Numpad",
                color = PadLinkColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rows = listOf(
                    listOf('7', '8', '9'),
                    listOf('4', '5', '6'),
                    listOf('1', '2', '3')
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { ch ->
                            NumpadKey(ch.toString(), Modifier.weight(1f)) { onDigit(ch) }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NumpadKey(".", Modifier.weight(1f)) { onDigit('.') }
                    NumpadKey("0", Modifier.weight(1f)) { onDigit('0') }
                    NumpadKey("Bksp", Modifier.weight(1f), accent = false) { onBackspace() }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NumpadKey("Enter", Modifier.weight(1f), accent = true) { onEnter() }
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
private fun NumpadKey(
    label: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (accent) PadLinkColors.StatusBtCyan else PadLinkColors.SurfaceMatte)
            .border(
                1.dp,
                if (accent) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (accent) PadLinkColors.BgGraphite else PadLinkColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun CustomizeQuickKeysDialog(
    selectedKeys: List<String>,
    onUpdateKeys: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val allOptions = SettingsRepository.ALL_QUICK_KEY_OPTIONS
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PadLinkColors.BgGraphite,
        title = {
            Text(
                text = "Customize Quick Keys",
                color = PadLinkColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Enabled (tap ↑/↓ to reorder, × to hide)",
                    color = PadLinkColors.TextSecondary,
                    fontSize = 11.sp
                )
                selectedKeys.forEachIndexed { idx, key ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(PadLinkColors.SurfaceMatte)
                            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = key,
                            color = PadLinkColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        MiniActionChip("↑", enabled = idx > 0) {
                            val list = selectedKeys.toMutableList()
                            val tmp = list[idx - 1]
                            list[idx - 1] = list[idx]
                            list[idx] = tmp
                            onUpdateKeys(list)
                        }
                        MiniActionChip("↓", enabled = idx < selectedKeys.lastIndex) {
                            val list = selectedKeys.toMutableList()
                            val tmp = list[idx + 1]
                            list[idx + 1] = list[idx]
                            list[idx] = tmp
                            onUpdateKeys(list)
                        }
                        MiniActionChip("×", enabled = true) {
                            onUpdateKeys(selectedKeys.filterIndexed { i, _ -> i != idx })
                        }
                    }
                }

                val hidden = allOptions.filterNot { it in selectedKeys }
                if (hidden.isNotEmpty()) {
                    Text(
                        text = "Tap to add",
                        color = PadLinkColors.TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    hidden.chunked(4).forEach { chunk ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            chunk.forEach { key ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(PadLinkColors.KeycapElevated)
                                        .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(8.dp))
                                        .clickable { onUpdateKeys(selectedKeys + key) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = key,
                                        color = PadLinkColors.TextPrimary,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                            repeat(4 - chunk.size) {
                                Box(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onUpdateKeys(SettingsRepository.DEFAULT_QUICK_KEYS) }) {
                Text("Reset", color = PadLinkColors.TextSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = PadLinkColors.StatusBtCyan)
            }
        }
    )
}

@Composable
private fun MiniActionChip(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) PadLinkColors.KeycapElevated else PadLinkColors.BgGraphite)
            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) PadLinkColors.TextPrimary else PadLinkColors.TextSecondary.copy(alpha = 0.4f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private val MACRO_KEY_CHOICES: List<String> =
    ('A'..'Z').map { it.toString() } +
        listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9") +
        listOf("Tab", "Space", "Enter", "Esc", "Del", "Bksp", "PrtSc") +
        listOf("Up", "Down", "Left", "Right") +
        (1..12).map { "F$it" }

fun resolveMacroKeyUsage(keyName: String): Int? = when (keyName) {
    "Tab" -> KeyMap.KEY_TAB
    "Space" -> KeyMap.KEY_SPACE
    "Enter" -> KeyMap.KEY_ENTER
    "Esc" -> KeyMap.KEY_ESC
    "Del" -> KeyMap.KEY_DELETE
    "Bksp" -> KeyMap.KEY_BACKSPACE
    "PrtSc" -> KeyMap.KEY_PRINT_SCREEN
    "Up" -> KeyMap.KEY_UP
    "Down" -> KeyMap.KEY_DOWN
    "Left" -> KeyMap.KEY_LEFT
    "Right" -> KeyMap.KEY_RIGHT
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
    else -> if (keyName.length == 1) KeyMap.charToStroke(keyName[0].lowercaseChar())?.usage else null
}

private fun formatMacroCombo(modifiers: Int, keyName: String, osMode: OsMode): String {
    val parts = buildList {
        if ((modifiers and KeyMap.MOD_LCTRL) != 0) add("Ctrl")
        if ((modifiers and KeyMap.MOD_LSHIFT) != 0) add("Shift")
        if ((modifiers and KeyMap.MOD_LALT) != 0) add("Alt")
        if ((modifiers and KeyMap.MOD_LMETA) != 0) add(if (osMode == OsMode.MACOS) "Cmd" else "Win")
        add(keyName)
    }
    return parts.joinToString("+")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MacroPadDialog(
    macros: List<MacroItem>,
    osMode: OsMode,
    onRunMacro: (MacroItem) -> Unit,
    onSaveMacros: (List<MacroItem>) -> Unit,
    onDismiss: () -> Unit
) {
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PadLinkColors.BgGraphite,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Macro Pad",
                    color = PadLinkColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Tap to run · Long-press any tile to edit",
                    color = PadLinkColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        },
        text = {
            val padded = if (macros.size >= 6) macros.take(6) else SettingsRepository.defaultMacrosForOs(osMode)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                padded.chunked(3).forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEachIndexed { colIdx, item ->
                            val index = rowIdx * 3 + colIdx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(70.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PadLinkColors.SurfaceMatte)
                                    .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(12.dp))
                                    .combinedClickable(
                                        onClick = { onRunMacro(item) },
                                        onLongClick = { editingIndex = index }
                                    )
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = item.label,
                                    color = PadLinkColors.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatMacroCombo(item.modifiers, item.keyName, osMode),
                                    color = PadLinkColors.StatusBtCyan,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onSaveMacros(SettingsRepository.defaultMacrosForOs(osMode)) }) {
                Text("Reset", color = PadLinkColors.TextSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = PadLinkColors.StatusBtCyan)
            }
        }
    )

    val idx = editingIndex
    if (idx != null && idx in 0..5) {
        val currentList = if (macros.size >= 6) macros.take(6) else SettingsRepository.defaultMacrosForOs(osMode)
        EditMacroDialog(
            initial = currentList[idx],
            osMode = osMode,
            onSave = { updated ->
                val mutable = currentList.toMutableList()
                mutable[idx] = updated
                onSaveMacros(mutable)
                editingIndex = null
            },
            onDismiss = { editingIndex = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditMacroDialog(
    initial: MacroItem,
    osMode: OsMode,
    onSave: (MacroItem) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember(initial) { mutableStateOf(initial.label) }
    var mods by remember(initial) { mutableIntStateOf(initial.modifiers) }
    var selectedKey by remember(initial) { mutableStateOf(initial.keyName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PadLinkColors.BgGraphite,
        title = {
            Text(
                text = "Edit Macro",
                color = PadLinkColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(14) },
                    singleLine = true,
                    label = { Text("Label", color = PadLinkColors.TextSecondary, fontSize = 11.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = PadLinkColors.TextPrimary,
                        unfocusedTextColor = PadLinkColors.TextPrimary,
                        focusedBorderColor = PadLinkColors.StatusBtCyan,
                        unfocusedBorderColor = PadLinkColors.HairlineBorder,
                        cursorColor = PadLinkColors.StatusBtCyan
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(text = "Modifiers", color = PadLinkColors.TextSecondary, fontSize = 11.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val modDefs = listOf(
                        "Ctrl" to KeyMap.MOD_LCTRL,
                        "Shift" to KeyMap.MOD_LSHIFT,
                        "Alt" to KeyMap.MOD_LALT,
                        (if (osMode == OsMode.MACOS) "Cmd" else "Win") to KeyMap.MOD_LMETA
                    )
                    modDefs.forEach { (name, bit) ->
                        val active = (mods and bit) != 0
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) PadLinkColors.KeycapActiveBg else PadLinkColors.SurfaceMatte)
                                .border(
                                    1.dp,
                                    if (active) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { mods = mods xor bit },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = name,
                                color = if (active) PadLinkColors.StatusBtCyan else PadLinkColors.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }

                Text(text = "Key: $selectedKey", color = PadLinkColors.TextSecondary, fontSize = 11.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    MACRO_KEY_CHOICES.forEach { key ->
                        val active = selectedKey == key
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) PadLinkColors.KeycapActiveBg else PadLinkColors.SurfaceMatte)
                                .border(
                                    1.dp,
                                    if (active) PadLinkColors.StatusBtCyan else PadLinkColors.HairlineBorder,
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable { selectedKey = key }
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = key,
                                color = if (active) PadLinkColors.StatusBtCyan else PadLinkColors.TextPrimary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = PadLinkColors.TextSecondary)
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
                    val finalLabel = label.trim().ifEmpty { selectedKey }
                    onSave(MacroItem(label = finalLabel, modifiers = mods, keyName = selectedKey))
                }
            ) {
                Text("Save", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
