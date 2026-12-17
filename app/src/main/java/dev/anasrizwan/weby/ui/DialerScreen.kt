package dev.anasrizwan.weby.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.RemoteStatus
import dev.anasrizwan.weby.net.RemoteApi
import kotlinx.coroutines.launch

@Composable
fun DialerScreen() {
    val scope = rememberCoroutineScope()
    val status by LinkState.remoteStatus.collectAsStateWithLifecycle()
    val call by LinkState.call.collectAsStateWithLifecycle()
    val sims by LinkState.sims.collectAsStateWithLifecycle()
    val hostName by LinkState.hostName.collectAsStateWithLifecycle()
    var number by rememberSaveable { mutableStateOf("") }
    var sim by rememberSaveable { mutableIntStateOf(-1) }
    val connected = status == RemoteStatus.CONNECTED

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ConnectionBanner(status, hostName)

        FullScreenNotice()
        AnimatedVisibility(visible = call.state != "idle") { InCallCard(call.state, call.number) }

        Text(
            text = number.ifEmpty { "Enter a number" },
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp),
            color = if (number.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).animateContentSize(),
        )

        if (sims.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sims.forEach { s ->
                    FilterChip(selected = sim == s.index, onClick = { sim = if (sim == s.index) -1 else s.index }, label = { Text(s.label) })
                }
            }
        }

        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("*", "0", "#"))
        rows.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                r.forEach { k -> KeyButton(k) { if (number.length < 20) number += k } }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.size(72.dp))
            val callSource = remember { MutableInteractionSource() }
            FilledIconButton(
                onClick = {
                    scope.launch {
                        if (!RemoteApi.dial(number, if (sim >= 0) sim else null)) LinkState.toast("Not connected to your SIM phone.")
                    }
                },
                enabled = connected && number.length >= 3 && call.state == "idle",
                interactionSource = callSource,
                modifier = Modifier.size(72.dp).pressScale(callSource),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White),
            ) { Icon(Icons.Rounded.Call, contentDescription = "Call", Modifier.size(32.dp)) }
            IconButton(onClick = { number = number.dropLast(1) }, enabled = number.isNotEmpty(), modifier = Modifier.size(72.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Delete")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Calls are placed by your SIM phone. Pair Bluetooth earbuds or a headset with that phone and the call audio plays in them. Emergency numbers must be dialled on the SIM phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun KeyButton(label: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = source,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(72.dp).pressScale(source),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun ConnectionBanner(status: RemoteStatus, hostName: String?) {
    val transport by LinkState.transport.collectAsStateWithLifecycle()
    val hostSt by LinkState.hostDeviceStatus.collectAsStateWithLifecycle()
    val (text, good) = when (status) {
        RemoteStatus.CONNECTED -> "Connected to ${hostName ?: "your SIM phone"}" + (if (transport.isNotEmpty()) " · $transport" else "") + shortStatus(hostSt) to true
        RemoteStatus.CONNECTING -> "Connecting…" to false
        RemoteStatus.SEARCHING -> "Looking for your SIM phone (Wi-Fi or Bluetooth)…" to false
        RemoteStatus.UNPAIRED -> "Not paired. Open the Devices tab to pair." to false
        RemoteStatus.OFF -> "Starting…" to false
    }
    StatusPill(text, good)
}

@Composable
private fun InCallCard(state: String, number: String?) {
    val scope = rememberCoroutineScope()
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                when (state) {
                    "ringing" -> "Incoming call"
                    "dialing" -> "Calling…"
                    else -> "On a call"
                },
                style = MaterialTheme.typography.labelLarge,
            )
            Text(number ?: "Unknown number", style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                if (state == "ringing") {
                    FilledIconButton(
                        onClick = { scope.launch { RemoteApi.answer() } },
                        modifier = Modifier.size(64.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White),
                    ) { Icon(Icons.Rounded.Call, "Answer") }
                }
                FilledIconButton(
                    onClick = { scope.launch { RemoteApi.hangup() } },
                    modifier = Modifier.size(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                ) { Icon(Icons.Rounded.CallEnd, if (state == "ringing") "Decline" else "Hang up") }
            }
            val live by LinkState.audioLive.collectAsStateWithLifecycle()
            val note by LinkState.audioNote.collectAsStateWithLifecycle()
            val speaker by LinkState.audioSpeaker.collectAsStateWithLifecycle()
            val muted by LinkState.audioMuted.collectAsStateWithLifecycle()
            val ctx = androidx.compose.ui.platform.LocalContext.current
            if (live) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.material3.FilledTonalIconButton(onClick = { dev.anasrizwan.weby.audio.RemoteAudio.setSpeaker(ctx, !speaker) }) {
                        Icon(if (speaker) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeDown, if (speaker) "Speaker on" else "Earpiece")
                    }
                    androidx.compose.material3.FilledTonalIconButton(onClick = { LinkState.audioMuted.value = !muted }) {
                        Icon(if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, if (muted) "Unmute" else "Mute")
                    }
                }
                Text("You are hearing and speaking on this device.", style = MaterialTheme.typography.bodySmall)
            } else {
                if (state == "active") {
                    androidx.compose.material3.FilledTonalButton(onClick = { scope.launch { RemoteApi.takeAudio() } }) {
                        Text("Use this device for audio")
                    }
                }
                Text(
                    note.ifEmpty { "Audio plays on the SIM phone: its Bluetooth headset if one is connected, otherwise its speaker or earpiece. Set up call audio on the SIM phone to hear calls here." },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
