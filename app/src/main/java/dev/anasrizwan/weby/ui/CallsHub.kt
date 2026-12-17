package dev.anasrizwan.weby.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.core.CallEntry
import dev.anasrizwan.weby.core.Contact
import dev.anasrizwan.weby.core.DataStore
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.RemoteStatus
import dev.anasrizwan.weby.net.RemoteApi
import kotlinx.coroutines.launch

/** Calls tab on a remote device: keypad, call history and contacts, all searchable. */
@Composable
fun CallsHub() {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val labels = listOf("Keypad", "Recents", "Contacts")
    Column(Modifier.fillMaxSize()) {
        PhonePicker()
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            labels.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = page == i,
                    onClick = { page = i },
                    shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                    label = { Text(label) },
                )
            }
        }
        Box(Modifier.weight(1f)) {
            when (page) {
                0 -> DialerScreen()
                1 -> RecentsScreen()
                else -> ContactsScreen()
            }
        }
    }
}

@Composable
private fun EmptyState(text: String) {
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(onClick = {
            scope.launch {
                if (!RemoteApi.refresh()) LinkState.toast("Not connected to your SIM phone.")
            }
        }) { Text("Sync now") }
    }
}

// ---- Recents ------------------------------------------------------------------------------------
@Composable
fun RecentsScreen() {
    val calls by DataStore.calls.collectAsStateWithLifecycle()
    val contacts by DataStore.contacts.collectAsStateWithLifecycle()
    val status by LinkState.remoteStatus.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    val shown = remember(calls, contacts, q) {
        val s = q.trim().lowercase()
        if (s.isEmpty()) calls else calls.filter { c ->
            (DataStore.nameFor(c.number) ?: c.name ?: "").lowercase().contains(s) || c.number.contains(s)
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        SearchField(q, { q = it }, "Search calls by name or number")
        if (shown.isEmpty()) {
            EmptyState(
                if (calls.isEmpty()) "No call history yet. It is copied from your SIM phone (it needs the Call log permission there)."
                else "No calls match \"$q\".",
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.id }) { CallRow(it, status == RemoteStatus.CONNECTED) }
        }
    }
}

@Composable
private fun CallRow(c: CallEntry, connected: Boolean) {
    val scope = rememberCoroutineScope()
    val title = DataStore.nameFor(c.number) ?: c.name ?: c.number.ifBlank { "Unknown number" }
    val (label, icon, tint) = when (c.type) {
        1 -> Triple("Incoming", Icons.AutoMirrored.Rounded.CallReceived, MaterialTheme.colorScheme.primary)
        2 -> Triple("Outgoing", Icons.AutoMirrored.Rounded.CallMade, MaterialTheme.colorScheme.primary)
        3 -> Triple("Missed", Icons.AutoMirrored.Rounded.CallMissed, MaterialTheme.colorScheme.error)
        5 -> Triple("Declined", Icons.AutoMirrored.Rounded.CallMissed, MaterialTheme.colorScheme.onSurfaceVariant)
        6 -> Triple("Blocked", Icons.Rounded.Block, MaterialTheme.colorScheme.onSurfaceVariant)
        else -> Triple("Call", Icons.Rounded.Call, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    ListItem(
        headlineContent = { Text(title, color = if (c.type == 3) MaterialTheme.colorScheme.error else Color.Unspecified) },
        supportingContent = {
            Text(
                buildString {
                    append(label)
                    if (c.duration > 0) append(" · ").append(formatDuration(c.duration))
                    append(" · ").append(formatWhen(c.ts))
                },
            )
        },
        leadingContent = { Icon(icon, contentDescription = label, tint = tint) },
        trailingContent = {
            IconButton(
                enabled = connected && c.number.isNotBlank(),
                onClick = { scope.launch { if (!RemoteApi.dial(c.number, null)) LinkState.toast("Not connected to your SIM phone.") } },
            ) { Icon(Icons.Rounded.Call, contentDescription = "Call $title") }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

// ---- Contacts -----------------------------------------------------------------------------------
@Composable
fun ContactsScreen() {
    val contacts by DataStore.contacts.collectAsStateWithLifecycle()
    val status by LinkState.remoteStatus.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    val shown = remember(contacts, q) {
        val s = q.trim().lowercase()
        val digits = s.filter { it.isDigit() }
        if (s.isEmpty()) contacts else contacts.filter {
            it.name.lowercase().contains(s) || (digits.isNotEmpty() && it.number.filter(Char::isDigit).contains(digits))
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        SearchField(q, { q = it }, "Search contacts")
        if (shown.isEmpty()) {
            EmptyState(
                if (contacts.isEmpty()) "No contacts yet. They are copied from your SIM phone (it needs the Contacts permission there)."
                else "No contacts match \"$q\".",
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown) { ContactRow(it, status == RemoteStatus.CONNECTED) }
        }
    }
}

@Composable
private fun ContactRow(c: Contact, connected: Boolean) {
    val scope = rememberCoroutineScope()
    ListItem(
        headlineContent = { Text(c.name.ifBlank { c.number }) },
        supportingContent = { Text(c.number) },
        leadingContent = { Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = {
            Row {
                IconButton(onClick = { UiNav.openThread.value = c.number }) {
                    Icon(Icons.AutoMirrored.Rounded.Message, contentDescription = "Message ${c.name}")
                }
                IconButton(
                    enabled = connected,
                    onClick = { scope.launch { if (!RemoteApi.dial(c.number, null)) LinkState.toast("Not connected to your SIM phone.") } },
                ) { Icon(Icons.Rounded.Call, contentDescription = "Call ${c.name}") }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
