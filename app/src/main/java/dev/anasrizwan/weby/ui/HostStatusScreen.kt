package dev.anasrizwan.weby.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.service.LinkService

@Composable
fun HostStatusScreen() {
    val ctx = LocalContext.current
    val running by LinkState.hostRunning.collectAsStateWithLifecycle()
    val remotes by LinkState.connectedRemotes.collectAsStateWithLifecycle()
    var sharing by remember { mutableStateOf(Prefs.sharingEnabled) }
    var missing by remember { mutableStateOf(missingPermissions(ctx, hostPermissions())) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        missing = missingPermissions(ctx, hostPermissions())
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard("This is your SIM phone", Icons.Rounded.SimCard) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PulseDot(
                    active = running && sharing,
                    color = if (running && sharing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
                Text(
                    when {
                        !sharing -> "Sharing is paused"
                        running -> "Sharing is on"
                        else -> "Starting…"
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Text(
                "Calls are placed by this phone using its SIM. Other devices only control them, so keep this phone charged and on Wi-Fi.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Share calls, SMS and OTPs", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = sharing, onCheckedChange = {
                    sharing = it
                    Prefs.sharingEnabled = it
                    if (it) LinkService.start(ctx) else LinkService.stop(ctx)
                })
            }
        }

        CallAudioCard()

        SectionCard("Connected devices", Icons.Rounded.Devices) {
            if (remotes.isEmpty()) {
                Text(
                    "No device is connected right now. Open the Devices tab to pair one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                remotes.forEach { Text("•  $it", style = MaterialTheme.typography.bodyLarge) }
            }
        }

        if (missing.isNotEmpty()) {
            SectionCard("Permissions needed", Icons.Rounded.Security) {
                Text(
                    "Weby needs phone and SMS access on this phone to place calls and forward messages. It never uploads them anywhere. They only go to your paired devices.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { launcher.launch(missing.toTypedArray()) }) { Text("Grant permissions") }
            }
        }

        if (android.os.Build.VERSION.SDK_INT >= 36) {
            SectionCard("About OTPs on newer Android", Icons.Rounded.Security) {
                Text(
                    "Recent Android versions delay SMS delivery to apps that aren't the default messaging app or a verified companion for some one-time-code messages. If a code reaches your other devices late, that is Android's protection, not Weby. Open the code on this phone, or see the README for options.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
