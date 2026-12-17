package dev.anasrizwan.weby.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.adb.Adb
import dev.anasrizwan.weby.adb.AdbSetup
import androidx.compose.runtime.LaunchedEffect
import dev.anasrizwan.weby.audio.HostAudio
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** SIM phone: one-time setup of call audio (hear and speak on the other device). Uses this phone's own Wireless debugging. */
@Composable
fun CallAudioCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by LinkState.audioSetup.collectAsStateWithLifecycle()
    var paired by remember { mutableStateOf(Prefs.adbPaired) }
    var muteMic by remember { mutableStateOf(Prefs.audioMuteMic) }
    var busy by remember { mutableStateOf(false) }
    var secure by remember { mutableStateOf(AdbSetup.hasSecureSettings(ctx)) }
    var auto by remember { mutableStateOf(Prefs.autoDebug) }

    SectionCard("Call audio on your other devices", Icons.Rounded.GraphicEq) {
        if (!Adb.supported) {
            Text("Needs Android 11 or newer on this phone. Until then, calls keep their voice on this phone (or its Bluetooth headset).")
            return@SectionCard
        }
        Text(
            if (paired) "Paired. During a call placed or answered from another device, its speaker and microphone carry the voice. " +
                "Keep Wi-Fi and Wireless debugging on."
            else "Optional, one time: pair Weby with this phone's own Wireless debugging so a call's voice can play on your other device. " +
                "Nothing leaves this phone; the key stays in Weby's private storage.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!paired) {
                Text("1. Developer options → turn on Wireless debugging (needs Wi-Fi).", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = {
                    try { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    catch (_: Exception) { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }, modifier = Modifier.fillMaxWidth()) { Text("Open developer settings") }
                Text("2. Tap \"Pair device with pairing code\", then come back to the notification and type the 6 digits there.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { AdbSetup.showPairingNotification(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Show the code field")
                }
                // Becomes true once the notification flow finishes pairing.
                OutlinedButton(onClick = { paired = Prefs.adbPaired }, modifier = Modifier.fillMaxWidth()) { Text("I've paired it") }
            } else {
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { HostAudio.current?.selfTest() ?: "Turn sharing on first." }
                            LinkState.audioSetup.value = r
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "Testing…" else "Test call audio") }
                OutlinedButton(
                    onClick = {
                        val r = HostAudio.current?.lastReport.orEmpty().ifEmpty { "No call-audio attempt yet. Run the test or make a call first." }
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r)
                        ctx.startActivity(Intent.createChooser(send, "Share audio report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Share audio report") }
                if (!secure) {
                    Text("Optional: if a banking app objects to debugging, let Weby switch it on only during calls and off afterwards. Needs Wireless debugging on once, right now.", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { try { AdbSetup.grantSecureSettings(ctx) } catch (_: Throwable) { false } }
                                secure = ok; auto = Prefs.autoDebug
                                LinkState.audioSetup.value = if (ok) "Done. Turn on the switch below if you want debugging on only during calls."
                                else "Turn on Wi-Fi and Wireless debugging, then try again."
                                busy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Switch debugging on only during calls") }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Switch(checked = auto, onCheckedChange = { auto = it; Prefs.autoDebug = it })
                        Text("Switch Wireless debugging on only during calls (off otherwise). Leave this off to keep debugging on, the most reliable way to get call audio.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Switch(checked = muteMic, onCheckedChange = { muteMic = it; Prefs.audioMuteMic = it })
                    Text("Also mute this phone's microphone during bridged calls (try if the caller hears this room; a few phones then lose the other device's voice).", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = { AdbSetup.forget(ctx); paired = false }, modifier = Modifier.fillMaxWidth()) {
                    Text("Forget pairing")
                }
            }
        }
        Text(
            "Works only on phones whose firmware allows call-audio access to Wireless debugging (Android 13+ best; 11-12 limited). " +
                "If yours does not, Weby tells you and the voice stays on this phone.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
