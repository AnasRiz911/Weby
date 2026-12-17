package dev.anasrizwan.weby.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.RemoteStatus
import dev.anasrizwan.weby.net.RemoteHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** "Call from": choose which paired SIM phone calls, contacts, history and replies go through. Shown with two or more phones. */
@Composable
fun PhonePicker() {
    val peers by LinkState.peers.collectAsStateWithLifecycle()
    if (peers.size < 2) return
    val live by LinkState.peerLive.collectAsStateWithLifecycle()
    val active by LinkState.activePeerId.collectAsStateWithLifecycle()
    val call by LinkState.call.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Call from", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            peers.forEach { p ->
                val l = live[p.id]
                val up = l?.status == RemoteStatus.CONNECTED
                FilterChip(
                    selected = p.id == active,
                    // Switching phones during a call would strand it, so the keypad stays on the phone that has the call.
                    enabled = call.state == "idle" || p.id == active,
                    onClick = { scope.launch(Dispatchers.IO) { RemoteHub.select(p.id) } },
                    label = {
                        Text(
                            (l?.name ?: p.name) + (if (up) "" else " · offline") +
                                (if (up && l != null && l.battery >= 0) " · ${l.battery}%" + (if (l.charging) "⚡" else "") else ""),
                        )
                    },
                )
            }
        }
    }
}
