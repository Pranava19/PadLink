package com.padlink.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padlink.ui.theme.PadLinkColors

@Composable
fun PairingOnboardingSheet(
    onOpenDiscoverable: () -> Unit,
    onDone: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = PadLinkColors.BgGraphite,
        titleContentColor = PadLinkColors.TextPrimary,
        textContentColor = PadLinkColors.TextSecondary,
        title = {
            Text(
                text = "Quick Bluetooth Pairing",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = PadLinkColors.TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StepCard(
                    step = "1",
                    title = "Pair from your PC, Mac, or TV",
                    body = "Tap Make Discoverable below, then open Bluetooth settings on your computer and add this phone."
                )
                StepCard(
                    step = "2",
                    title = "Connect inside PadLink",
                    body = "Once paired, tap the BT status pill inside PadLink and pick your host—avoid tapping the host inside Android Bluetooth settings."
                )
                Text(
                    text = "Zero internet permissions · No companion PC software · No cloud or telemetry",
                    color = PadLinkColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenDiscoverable) {
                Text("Make Discoverable", color = PadLinkColors.StatusBtCyan, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(
                    containerColor = PadLinkColors.StatusBtCyan,
                    contentColor = PadLinkColors.BgGraphite
                ),
                shape = RoundedCornerShape(10.dp),
                onClick = onDone
            ) {
                Text("Got it", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun StepCard(step: String, title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PadLinkColors.SurfaceMatte)
            .border(1.dp, PadLinkColors.HairlineBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Step $step · $title",
            color = PadLinkColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = body,
            color = PadLinkColors.TextSecondary,
            fontSize = 12.sp
        )
    }
}
