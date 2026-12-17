package dev.anasrizwan.weby.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.RemoteStatus
import dev.anasrizwan.weby.core.MessageStore
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.core.Role
import dev.anasrizwan.weby.core.localIpv4
import dev.anasrizwan.weby.net.BtLink
import dev.anasrizwan.weby.net.Discovery
import dev.anasrizwan.weby.net.HostServer
import dev.anasrizwan.weby.net.Pairing
import dev.anasrizwan.weby.net.RemoteClient
import dev.anasrizwan.weby.service.LinkService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DevicesScreen() {
    val role by LinkState.role.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        NameCard()
        DeviceStatusPanel()
        if (role == Role.HOST) HostDevices() else RemoteDevices()

        SectionCard("This device's role", Icons.Rounded.Settings) {
            Text(
                if (role == Role.HOST) "This phone shares its SIM." else "This device uses another phone's SIM.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = { confirmReset = true }) { Text("Change role / reset") }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset this device?") },
            text = { Text("This removes all pairings and synced messages from this device and returns to the welcome screen.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    LinkService.stop(ctx)
                    Prefs.clearPeers()
                    MessageStore.clear()
                    dev.anasrizwan.weby.core.DataStore.clear()
                    Prefs.role = Role.NONE
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NameCard() {
    val name by LinkState.deviceName.collectAsStateWithLifecycle()
    var text by remember(name) { mutableStateOf(name) }
    SectionCard("Device name", Icons.Rounded.Devices) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.take(40) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
            supportingText = { Text("Shown to your other devices. Applies the next time you connect.") },
        )
        if (text.isNotBlank() && text != name) Button(onClick = { Prefs.deviceName = text }) { Text("Save name") }
    }
}

// ---- SIM phone ----------------------------------------------------------------------------------
@Composable
private fun HostDevices() {
    val peers by LinkState.peers.collectAsStateWithLifecycle()
    val connected by LinkState.connectedRemotes.collectAsStateWithLifecycle()
    val pairing by LinkState.pairing.collectAsStateWithLifecycle()

    SectionCard("Paired devices", Icons.Rounded.Link) {
        if (peers.isEmpty()) {
            Text("No devices yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        peers.forEach { p ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (connected.contains(p.name)) "Connected" else "Offline",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { Prefs.removePeer(p.id) }) { Icon(Icons.Rounded.Delete, "Remove ${p.name}") }
            }
        }
    }

    SectionCard("Pair a new device", Icons.Rounded.Link) {
        val p = pairing
        if (p == null) {
            Text(
                "On the other device, choose \"I'll use another phone's SIM\", then enter the code shown here. The code works once and expires after 2 minutes.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = { Pairing.begin() }) { Text("Show pairing code") }
        } else {
            var left by remember(p) { mutableLongStateOf(((p.expiresAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0)) }
            LaunchedEffect(p) {
                while (left > 0) {
                    delay(1000)
                    left = ((p.expiresAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
                }
            }
            Text(
                p.code.chunked(4).joinToString(" "),
                style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary,
            )
            Text("Expires in ${left}s", style = MaterialTheme.typography.bodyMedium)
            val ips = localIpv4()
            if (ips.isNotEmpty()) {
                Text(
                    "If the other device can't find this phone automatically, enter this address there: ${ips.first()}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { Pairing.cancel() }) { Text("Cancel") }
        }
    }
}

// ---- Remote ---------------------------------------------------------------------------------------
@Composable
private fun RemoteDevices() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val peers by LinkState.peers.collectAsStateWithLifecycle()
    val found by LinkState.discovered.collectAsStateWithLifecycle()
    val hostName by LinkState.hostName.collectAsStateWithLifecycle()
    val transport by LinkState.transport.collectAsStateWithLifecycle()
    var code by remember { mutableStateOf("") }
    var manualIp by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var selectedBt by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var btAllowed by remember { mutableStateOf(BtLink.hasPermission(ctx)) }
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        btAllowed = BtLink.hasPermission(ctx)
    }
    val bonded = remember(btAllowed) { BtLink.bonded(ctx) }

    DisposableEffect(Unit) {
        Discovery.start(ctx)
        onDispose { Discovery.stop() }
    }

    var adding by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(peers.size) { adding = false }
    val live by LinkState.peerLive.collectAsStateWithLifecycle()
    val active by LinkState.activePeerId.collectAsStateWithLifecycle()
    if (peers.isNotEmpty() && !adding) {
        peers.forEach { paired ->
            val l = live[paired.id]
            SectionCard(if (peers.size > 1) "SIM phone" else "Your SIM phone", Icons.Rounded.Link) {
                Text(l?.name ?: paired.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    when {
                        l?.status == RemoteStatus.CONNECTED ->
                            "Connected" + (if (paired.id == active && transport.isNotEmpty()) " over $transport" else "") +
                                (if (paired.id == active) " · calls go through this phone" else ".")
                        else -> "Paired, not connected right now. Weby reconnects automatically over Wi-Fi, or Bluetooth if you add it below."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (peers.size > 1 && paired.id != active) {
                        androidx.compose.material3.Button(onClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { dev.anasrizwan.weby.net.RemoteHub.select(paired.id) } }) {
                            Text("Call from this phone")
                        }
                    }
                    OutlinedButton(onClick = { Prefs.removePeer(paired.id) }) { Text("Unpair") }
                }
                if (paired.bt != null) {
                    Text("Bluetooth backup is on for this phone.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { Prefs.setPeerBt(paired.id, null) }) { Text("Remove Bluetooth backup") }
                } else {
                    if (!btAllowed) {
                        OutlinedButton(onClick = { btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }) { Text("Allow Bluetooth backup") }
                    } else {
                        bonded.forEach { (name, address) ->
                            TextButton(onClick = { Prefs.setPeerBt(paired.id, address) }) { Text("Bluetooth backup: use $name") }
                        }
                    }
                }
            }
        }
        SectionCard("Another SIM phone", Icons.Rounded.Link) {
            Text("Add a second phone with its own SIM. Then choose which one to call from on the keypad.", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { adding = true }) { Text("Add another SIM phone") }
        }
        return
    }

    SectionCard("Pair with your SIM phone", Icons.Rounded.Link) {
        Text(
            "On the SIM phone open Weby → Devices → \"Show pairing code\", then pick how to reach it and enter the code.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text("Wi-Fi", style = MaterialTheme.typography.titleSmall)
        if (found.isEmpty()) {
            Text("Looking for SIM phones on this Wi-Fi…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(onClick = { Discovery.rescan(ctx) }) { Text("Search again") }
        found.values.forEach { h ->
            Row(
                Modifier.fillMaxWidth().clickable { selectedId = h.id; selectedBt = null; manualIp = "" }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.RadioButton(selected = selectedId == h.id, onClick = { selectedId = h.id; selectedBt = null; manualIp = "" })
                Column {
                    Text(h.name, style = MaterialTheme.typography.bodyLarge)
                    Text(h.ip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        OutlinedTextField(
            value = manualIp, onValueChange = { manualIp = it.trim(); if (it.isNotBlank()) { selectedId = null; selectedBt = null } },
            label = { Text("Or enter the SIM phone's address") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        )

        Text("Bluetooth", style = MaterialTheme.typography.titleSmall)
        Text(
            "Works without a shared Wi-Fi network. First pair the two phones in Android's Bluetooth settings.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!btAllowed) {
            OutlinedButton(onClick = { btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }) { Text("Allow Bluetooth") }
        } else if (bonded.isEmpty()) {
            Text("No Bluetooth-paired devices found yet.", style = MaterialTheme.typography.bodySmall)
        }
        bonded.forEach { (name, address) ->
            Row(
                Modifier.fillMaxWidth().clickable { selectedBt = address; selectedId = null; manualIp = "" }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.RadioButton(selected = selectedBt == address, onClick = { selectedBt = address; selectedId = null; manualIp = "" })
                Text(name, style = MaterialTheme.typography.bodyLarge)
            }
        }

        OutlinedTextField(
            value = code, onValueChange = { code = it.filter(Char::isDigit).take(8) },
            label = { Text("8-digit pairing code") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        if (peers.isNotEmpty()) TextButton(onClick = { adding = false }) { Text("Cancel") }
        Button(
            enabled = !busy && code.length == 8 && (selectedId != null || manualIp.isNotBlank() || selectedBt != null),
            onClick = {
                busy = true
                error = null
                val bt = selectedBt
                val host = found[selectedId]
                val ip = host?.ip ?: manualIp
                val port = host?.port ?: HostServer.PORT
                scope.launch {
                    val result = if (bt != null) RemoteClient.pairWithBluetooth(ctx, bt, code) else RemoteClient.pairWith(ip, port, code)
                    result
                        .onSuccess { LinkState.toast("Paired with ${it.name}"); code = "" }
                        .onFailure { error = it.message }
                    busy = false
                }
            },
        ) { Text(if (busy) "Pairing…" else "Pair") }
    }
}
