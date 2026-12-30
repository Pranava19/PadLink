package com.padlink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.padlink.transport.bt.BtSupport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompatScreen(
    btSupport: BtSupport,
    onRecheck: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(title = { Text("PadLink") })
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val statusText = when (btSupport) {
                BtSupport.Checking -> "Checking"
                BtSupport.Supported -> "Supported"
                is BtSupport.Unsupported -> "Unsupported: ${btSupport.reason}"
            }

            Text(text = statusText)

            if (btSupport is BtSupport.Unsupported) {
                Text(text = "Bluetooth mode unavailable. USB mode will be used.")
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(onClick = onRecheck) {
                Text(text = "Re-check")
            }
        }
    }
}
