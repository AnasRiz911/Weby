package dev.anasrizwan.weby.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.core.Clip
import dev.anasrizwan.weby.core.DataStore
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.MessageStore
import dev.anasrizwan.weby.core.Msg
import dev.anasrizwan.weby.core.RemoteStatus
import dev.anasrizwan.weby.net.RemoteApi
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Messages tab on a remote device: searchable conversation list and chat threads. */
@Composable
fun MessagesScreen() {
    val msgs by MessageStore.messages.collectAsStateWithLifecycle()
    val contacts by DataStore.contacts.collectAsStateWithLifecycle()
    val status by LinkState.remoteStatus.collectAsStateWithLifecycle()
    var thread by rememberSaveable { mutableStateOf<String?>(null) }

    // "Message" buttons elsewhere in the app ask to open a conversation.
    LaunchedEffect(Unit) {
        UiNav.openThread.collect {
            if (it != null) {
                thread = it
                UiNav.openThread.value = null
            }
        }
    }
    BackHandler(enabled = thread != null) { thread = null }

    val t = thread
    if (t == null) {
        ConversationList(msgs, contacts.size, status) { thread = it }
    } else {
        ThreadView(t, msgs, status) { thread = null }
    }
}

private class Convo(val key: String, val address: String, val title: String, val last: Msg, val snippet: Msg)

@Composable
private fun ConversationList(msgs: List<Msg>, contactCount: Int, status: RemoteStatus, onOpen: (String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val convos = remember(msgs, contactCount, q) {
        val s = q.trim().lowercase()
        msgs.groupBy { DataStore.key(it.address) }.mapNotNull { (key, list) ->
            val last = list.maxBy { it.ts }
            val title = DataStore.nameFor(last.address) ?: last.address
            if (s.isEmpty()) return@mapNotNull Convo(key, last.address, title, last, last)
            val nameHit = title.lowercase().contains(s) || last.address.lowercase().contains(s)
            val bodyHit = list.filter { it.body.lowercase().contains(s) }.maxByOrNull { it.ts }
            when {
                nameHit -> Convo(key, last.address, title, last, last)
                bodyHit != null -> Convo(key, last.address, title, last, bodyHit)
                else -> null
            }
        }.sortedByDescending { it.last.ts }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ConnectionBanner(status, LinkState.hostName.value)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchField(q, { q = it }, "Search messages, names, numbers", Modifier.weight(1f))
            FilledTonalIconButton(onClick = { onOpen("") }) { Icon(Icons.Rounded.Edit, "New message") }
        }
        if (convos.isEmpty()) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (msgs.isEmpty()) "No messages yet. Your SIM phone's messages are copied here (it needs the SMS permission there), and new ones and one-time codes appear as they arrive."
                    else "Nothing matches \"$q\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (msgs.isEmpty()) TextButton(onClick = {
                    scope.launch { if (!RemoteApi.refresh()) LinkState.toast("Not connected to your SIM phone.") }
                }) { Text("Sync now") }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(convos, key = { it.key }) { c ->
                ListItem(
                    modifier = Modifier.clickable { onOpen(c.address) },
                    headlineContent = { Text(c.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            (if (c.snippet.incoming) "" else "You: ") + c.snippet.body,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        Text(
                            DateFormat.getDateInstance(DateFormat.SHORT).format(Date(c.snippet.ts)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun ThreadView(address: String, msgs: List<Msg>, status: RemoteStatus, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var to by rememberSaveable(address) { mutableStateOf(address) }
    var body by rememberSaveable { mutableStateOf("") }
    val list = remember(msgs, to) {
        if (to.isBlank()) emptyList() else {
            val key = DataStore.key(to)
            msgs.filter { DataStore.key(it.address) == key }.sortedBy { it.ts }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            if (address.isEmpty()) {
                OutlinedTextField(
                    value = to, onValueChange = { to = it.take(20) },
                    label = { Text("To (phone number)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f).padding(end = 8.dp), shape = MaterialTheme.shapes.large,
                )
            } else {
                Column(Modifier.weight(1f)) {
                    Text(DataStore.nameFor(address) ?: address, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (DataStore.nameFor(address) != null) Text(address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            reverseLayout = true,
        ) {
            items(list.asReversed(), key = { it.id }) { MessageBubble(it) }
        }

        Surface(tonalElevation = 3.dp) {
            Row(
                Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                    enabled = status == RemoteStatus.CONNECTED && to.filter { it.isDigit() || it == '+' }.length >= 3 && body.isNotBlank(),
                ) { Icon(Icons.AutoMirrored.Rounded.Send, "Send") }
            }
        }
    }
}

@Composable
private fun MessageBubble(m: Msg) {
    val ctx = LocalContext.current
    val mine = !m.incoming
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(0.86f),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(m.ts)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
