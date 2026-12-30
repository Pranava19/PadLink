package com.padlink.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.core.input.InputEvent
import com.padlink.core.input.KeyMap
import com.padlink.core.input.KeyStroke
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val INTER_KEY_DELAY_MS = 15L

private val PanelBg = Color(0xFF1A1C20)
private val SegmentBg = Color(0xFF252830)
private val SegmentActiveBg = Color(0xFF2D4A66)
private val PanelBorder = Color(0xFF2E323A)
private val PanelText = Color(0xFFE8EAED)
private val PanelHint = Color(0xFF9AA0A6)
private val PanelAccent = Color(0xFF64B5F6)

private enum class TypingMode {
    DRAFT,
    LIVE
}

@Composable
fun TypingPanel(
    onSendEvent: (InputEvent) -> Unit,
    isConnected: Boolean,
    activeModifiers: Int,
    onConsumeModifiers: () -> Unit,
    initialDraftMode: Boolean = true,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(if (initialDraftMode) TypingMode.DRAFT else TypingMode.LIVE) }
    var draftText by remember { mutableStateOf("") }
    var isSendingDraft by remember { mutableStateOf(false) }

    var liveText by remember { mutableStateOf("") }
    var prevLiveText by remember { mutableStateOf("") }

    val currentConnected by rememberUpdatedState(isConnected)
    val currentSendEvent by rememberUpdatedState(onSendEvent)
    val currentActiveModifiers by rememberUpdatedState(activeModifiers)
    val currentConsumeModifiers by rememberUpdatedState(onConsumeModifiers)

    // Strict FIFO queue so rapid Live Mirror typing/backspaces never interleave.
    val liveQueue = remember { Channel<Pair<KeyStroke, Int>>(Channel.UNLIMITED) }

    LaunchedEffect(liveQueue) {
        for ((stroke, mods) in liveQueue) {
            if (!currentConnected) continue
            try {
                currentSendEvent(InputEvent.KeyTap(stroke.usage, mods))
            } catch (_: Exception) {
                // Never crash on typing panel send errors.
            }
            delay(INTER_KEY_DELAY_MS)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelBg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Segmented toggle: Draft & Send / Live Mirror
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(SegmentBg)
                .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ModeSegment(
                label = "Draft & Send",
                selected = mode == TypingMode.DRAFT,
                onClick = { mode = TypingMode.DRAFT },
                modifier = Modifier.weight(1f)
            )
            ModeSegment(
                label = "Live Mirror",
                selected = mode == TypingMode.LIVE,
                onClick = { mode = TypingMode.LIVE },
                modifier = Modifier.weight(1f)
            )
        }

        if (mode == TypingMode.DRAFT) {
            OutlinedTextField(
                value = draftText,
                onValueChange = { draftText = it },
                placeholder = { Text("Type text to send...", color = PanelHint, fontSize = 13.sp) },
                singleLine = false,
                maxLines = 3,
                colors = textFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { draftText = "" },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PanelText),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear")
                }
                Button(
                    enabled = isConnected && !isSendingDraft && draftText.isNotEmpty(),
                    onClick = {
                        val textToSend = draftText
                        val extraMods = currentActiveModifiers
                        if (extraMods != 0) currentConsumeModifiers()
                        isSendingDraft = true
                        scope.launch {
                            try {
                                for ((index, ch) in textToSend.withIndex()) {
                                    if (!currentConnected) break
                                    val stroke = KeyMap.charToStroke(ch) ?: continue
                                    val mods = (if (stroke.shift) KeyMap.MOD_LSHIFT else 0) or
                                        (if (index == 0) extraMods else 0)
                                    try {
                                        currentSendEvent(InputEvent.KeyTap(stroke.usage, mods))
                                    } catch (_: Exception) {
                                        break
                                    }
                                    delay(INTER_KEY_DELAY_MS)
                                }
                                draftText = ""
                            } finally {
                                isSendingDraft = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Send")
                }
            }
        } else {
            OutlinedTextField(
                value = liveText,
                onValueChange = { newText ->
                    val oldText = prevLiveText
                    val prefixLen = commonPrefixLength(oldText, newText)
                    val deletions = oldText.length - prefixLen
                    val insertions = newText.substring(prefixLen)

                    prevLiveText = newText
                    liveText = newText

                    if (currentConnected) {
                        var extraMods = currentActiveModifiers
                        if (deletions > 0) {
                            repeat(deletions) {
                                val mods = extraMods
                                if (mods != 0) {
                                    extraMods = 0
                                    currentConsumeModifiers()
                                }
                                liveQueue.trySend(KeyStroke(KeyMap.KEY_BACKSPACE, false) to mods)
                            }
                        }
                        for (ch in insertions) {
                            val stroke = KeyMap.charToStroke(ch) ?: continue
                            val mods = (if (stroke.shift) KeyMap.MOD_LSHIFT else 0) or extraMods
                            if (extraMods != 0) {
                                extraMods = 0
                                currentConsumeModifiers()
                            }
                            liveQueue.trySend(stroke to mods)
                        }
                    }
                },
                placeholder = {
                    Text("Live typing sends immediately...", color = PanelHint, fontSize = 13.sp)
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    autoCorrectEnabled = false
                ),
                singleLine = false,
                maxLines = 3,
                colors = textFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isConnected) "Mirroring active" else "Not connected",
                    color = PanelHint,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        prevLiveText = ""
                        liveText = ""
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PanelText)
                ) {
                    Text("Clear")
                }
            }
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) SegmentActiveBg else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) PanelAccent else PanelHint,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = PanelText,
    unfocusedTextColor = PanelText,
    focusedBorderColor = PanelAccent,
    unfocusedBorderColor = PanelBorder,
    cursorColor = PanelAccent
)

private fun commonPrefixLength(a: String, b: String): Int {
    val max = minOf(a.length, b.length)
    var i = 0
    while (i < max && a[i] == b[i]) {
        i++
    }
    return i
}
