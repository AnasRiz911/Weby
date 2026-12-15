package dev.anasrizwan.weby.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.core.Clip
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.MessageStore
import dev.anasrizwan.weby.core.Msg
import dev.anasrizwan.weby.core.RemoteStatus
import dev.anasrizwan.weby.net.RemoteApi
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun MessagesScreen() {
    val scope = rememberCoroutineScope()
    val msgs by MessageStore.messages.collectAsStateWithLifecycle()
    val status by LinkState.remoteStatus.collectAsStateWithLifecycle()
    var to by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            ConnectionBanner(status, LinkState.hostName.value)
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            reverseLayout = true,
        ) {
            if (msgs.isEmpty()) {
                item {
                    Text(
                        "Messages and one-time codes sent to your SIM will appear here as they arrive.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            items(msgs.asReversed(), key = { it.id }) { MessageBubble(it) { to = it.address } }
        }

        Surface(tonalElevation = 3.dp) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = to, onValueChange = { to = it.take(20) },
                    label = { Text("To (phone number)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = body, onValueChange = { body = it.take(1000) },
                        label = { Text("Message") }, maxLines = 3,
                        modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.large,
                    )
                    FilledIconButton(
                        onClick = {
                            scope.launch {
                                if (RemoteApi.sendSms(to, body)) body = ""
                                else LinkState.toast("Not connected to your SIM phone.")
                            }
                        },
                        enabled = status == RemoteStatus.CONNECTED && to.length >= 3 && body.isNotBlank(),
                    ) { Icon(Icons.AutoMirrored.Rounded.Send, "Send") }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(m: Msg, onReply: () -> Unit) {
    val ctx = LocalContext.current
    val mine = !m.incoming
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(0.86f),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    (if (mine) "To " else "") + m.address,
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                )
                Text(m.body, style = MaterialTheme.typography.bodyMedium)
                m.otp?.let { code ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(code, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = {
                            Clip.copy(ctx, code, sensitive = true)
                            LinkState.toast("Code copied")
                        }) {
                            Icon(Icons.Rounded.ContentCopy, null, Modifier.padding(end = 4.dp))
                            Text("Copy")
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(m.ts)),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (m.incoming) TextButton(onClick = onReply) { Text("Reply") }
                }
            }
        }
    }
}
