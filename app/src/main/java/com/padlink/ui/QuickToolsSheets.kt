package com.padlink.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.core.input.KeyMap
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
