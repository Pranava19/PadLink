package com.padlink.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.core.input.KeyMap

private val BarBg = Color(0xFF1C1E22)
private val KeyBg = Color(0xFF252830)
private val KeyActiveBg = Color(0xFF2D4A66)
private val KeyBorder = Color(0xFF343842)
private val KeyActiveBorder = Color(0xFF64B5F6)
private val KeyText = Color(0xFFE8EAED)
private val KeyActiveText = Color(0xFF90CAF9)

@Composable
fun QuickKeysBar(
    activeModifiers: Int,
    onToggleModifier: (Int) -> Unit,
    onKeyTap: (usage: Int, extraModifiers: Int) -> Unit,
    customKeys: List<String> = listOf("B", "N", "?"),
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(BarBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Toggleable modifiers
        QuickKeyChip(
            label = "Ctrl",
            active = (activeModifiers and KeyMap.MOD_LCTRL) != 0,
            onClick = { onToggleModifier(KeyMap.MOD_LCTRL) }
        )
        QuickKeyChip(
            label = "Shift",
            active = (activeModifiers and KeyMap.MOD_LSHIFT) != 0,
            onClick = { onToggleModifier(KeyMap.MOD_LSHIFT) }
        )
        QuickKeyChip(
            label = "Alt",
            active = (activeModifiers and KeyMap.MOD_LALT) != 0,
            onClick = { onToggleModifier(KeyMap.MOD_LALT) }
        )

        // Common & shortcut keys
        QuickKeyChip(
            label = "Esc",
            onClick = { onKeyTap(KeyMap.KEY_ESC, 0) }
        )
        QuickKeyChip(
            label = "Tab",
            onClick = { onKeyTap(KeyMap.KEY_TAB, 0) }
        )
        QuickKeyChip(
            label = "Space",
            onClick = { onKeyTap(KeyMap.KEY_SPACE, 0) }
        )
        QuickKeyChip(
            label = "Bksp",
            onClick = { onKeyTap(KeyMap.KEY_BACKSPACE, 0) }
        )
        QuickKeyChip(
            label = "Enter",
            onClick = { onKeyTap(KeyMap.KEY_ENTER, 0) }
        )

        // Arrow keys
        QuickKeyChip(
            label = "←",
            onClick = { onKeyTap(KeyMap.KEY_LEFT, 0) }
        )
        QuickKeyChip(
            label = "↑",
            onClick = { onKeyTap(KeyMap.KEY_UP, 0) }
        )
        QuickKeyChip(
            label = "↓",
            onClick = { onKeyTap(KeyMap.KEY_DOWN, 0) }
        )
        QuickKeyChip(
            label = "→",
            onClick = { onKeyTap(KeyMap.KEY_RIGHT, 0) }
        )

        // Customizable pinned quick keys
        customKeys.forEach { label ->
            val ch = label.firstOrNull() ?: return@forEach
            val stroke = KeyMap.charToStroke(ch) ?: return@forEach
            val extraMods = if (!ch.isLetter() && stroke.shift) KeyMap.MOD_LSHIFT else 0
            QuickKeyChip(
                label = label,
                onClick = { onKeyTap(stroke.usage, extraMods) }
            )
        }
    }
}

@Composable
private fun QuickKeyChip(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val bg = if (active) KeyActiveBg else KeyBg
    val border = if (active) KeyActiveBorder else KeyBorder
    val textColor = if (active) KeyActiveText else KeyText

    Box(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
