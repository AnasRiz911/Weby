package dev.anasrizwan.weby.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SignalCellularOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.core.DeviceStatus
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Role
import kotlinx.coroutines.delay

/** Battery and connections of this device and of the devices it is linked to, refreshed every 20 seconds. */
@Composable
fun DeviceStatusPanel() {
    val role by LinkState.role.collectAsStateWithLifecycle()
    val me by LinkState.selfStatus.collectAsStateWithLifecycle()
    val host by LinkState.hostDeviceStatus.collectAsStateWithLifecycle()
    val remotes by LinkState.remoteDeviceStatuses.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Show something right away, before the first background refresh.
    LaunchedEffect(Unit) {
        while (true) {
            LinkState.selfStatus.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { DeviceStatus.read(ctx) }
            delay(15_000)
        }
    }
    SectionCard("Battery and connections", Icons.Rounded.PhoneAndroid) {
        StatusBlock("This device", me)
        if (role == Role.HOST) {
            if (remotes.isEmpty()) Text("Other devices appear here while they are connected.", style = MaterialTheme.typography.bodySmall)
            remotes.values.forEach { StatusBlock(it.name.ifEmpty { "Other device" }, it) }
        } else {
            StatusBlock("SIM phone", host)
        }
    }
}

@Composable
private fun StatusBlock(title: String, s: DeviceStatus?) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(5_000) } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (s == null) {
            Text("Not connected yet", style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        val low = s.battery in 0..15 && !s.charging
        StatusRow(
            if (s.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryFull,
            if (s.battery >= 0) "${s.battery}%" + (if (s.charging) " · charging" + (if (s.plug.isNotEmpty()) " (${s.plug})" else "") else if (low) " · low" else "")
            else "Battery unknown",
            warn = low,
        )
        val net = buildString {
            if (s.noSim) append("No SIM") else {
                append(s.operator.ifEmpty { "Mobile" })
                if (s.cellType.isNotEmpty()) append(" · ${s.cellType}")
                if (s.cellLevel >= 0) append(" · ${bars(s.cellLevel)}")
                if (s.roaming) append(" · roaming")
                if (!s.dataOn) append(" · data off")
            }
        }
        StatusRow(if (s.noSim || s.airplane) Icons.Rounded.SignalCellularOff else Icons.Rounded.SignalCellularAlt, if (s.airplane) "Airplane mode" else net, warn = s.airplane)
        StatusRow(
            if (s.wifiOn) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
            when {
                !s.wifiOn -> "Wi-Fi off"
                s.wifiConnected -> "Wi-Fi connected" + (if (s.wifiLevel >= 0) " · ${bars(s.wifiLevel)}" else "")
                else -> "Wi-Fi on, not connected"
            },
            warn = !s.wifiOn,
        )
        StatusRow(
            if (s.btOn) Icons.Rounded.Bluetooth else Icons.Rounded.BluetoothDisabled,
            if (!s.btOn) "Bluetooth off" else if (s.btAudio) "Bluetooth on · audio device connected" else "Bluetooth on",
        )
        if (s.powerSave) StatusRow(Icons.Rounded.BatterySaver, "Battery saver on")
        val age = ((now - s.at) / 1000).coerceAtLeast(0)
        Text(
            if (age < 45) "Updated just now" else "Updated ${age / 60 + 1} min ago",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusRow(icon: ImageVector, text: String, warn: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}

private fun bars(level: Int) = "▂▄▆█".take(level.coerceIn(0, 4)).ifEmpty { "no signal" }

/** "SIM phone 43% ⚡" for the short status pill above the keypad. */
fun shortStatus(s: DeviceStatus?): String = if (s == null || s.battery < 0) "" else
    " · ${s.battery}%" + (if (s.charging) "⚡" else "") + (if (s.cellType.isNotEmpty()) " ${s.cellType}" else "")
