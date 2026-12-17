package dev.anasrizwan.weby.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.audio.RemoteAudio
import dev.anasrizwan.weby.core.DataStore
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.net.RemoteApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen call screen for the device that has no SIM: shown over the lock screen for incoming and outgoing calls,
 * like a phone's own dialer. Closes itself when the call ends.
 */
class CallActivity : ComponentActivity() {
    companion object {
        fun launch(ctx: Context) {
            try {
                ctx.startActivity(
                    Intent(ctx, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                )
            } catch (_: Exception) {
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        setContent { WebyTheme { CallScreen(onDone = { finish() }, onOpenApp = {
            startActivity(Intent(this, dev.anasrizwan.weby.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }) } }
    }
}

private val Green = Color(0xFF2E7D32)

@Composable
private fun CallScreen(onDone: () -> Unit, onOpenApp: () -> Unit) {
    val call by LinkState.call.collectAsStateWithLifecycle()
    val live by LinkState.audioLive.collectAsStateWithLifecycle()
    val note by LinkState.audioNote.collectAsStateWithLifecycle()
    val caps by LinkState.audioCaps.collectAsStateWithLifecycle()
    val speaker by LinkState.audioSpeaker.collectAsStateWithLifecycle()
    val muted by LinkState.audioMuted.collectAsStateWithLifecycle()
    val inLevel by LinkState.audioInLevel.collectAsStateWithLifecycle()
    val outLevel by LinkState.audioOutLevel.collectAsStateWithLifecycle()
    val startedAt by LinkState.callStartedAt.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    // Close a moment after the call ends; a call that never started (e.g. link lost) also closes.
    var seenCall by remember { mutableLongStateOf(0L) }
    LaunchedEffect(call.state) {
        if (call.state != "idle") seenCall = System.currentTimeMillis()
        else { delay(1200); onDone() }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }

    val number = call.number
    val name = number?.let { DataStore.nameFor(it) }
    val title = name ?: number ?: "Unknown number"
    val status = when (call.state) {
        "ringing" -> "Incoming call · Weby"
        "dialing" -> "Calling…"
        "active" -> if (startedAt > 0) formatClock((now - startedAt) / 1000) else "On a call"
        else -> "Call ended"
    }

    Surface(
        modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        Box(
            Modifier.size(120.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                (title.firstOrNull { it.isLetterOrDigit() } ?: '?').uppercase(),
                fontSize = 52.sp, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        if (name != null && number != null) Text(number, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Text(status, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

        Spacer(Modifier.height(24.dp))
        AudioPanel(call.state, live, note, caps, inLevel, outLevel)

        Spacer(Modifier.weight(1f))

        if (call.state == "active" || call.state == "dialing") {
            if (live) Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { LinkState.audioMuted.value = !muted }, modifier = Modifier.size(64.dp)) {
                    Icon(if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, if (muted) "Unmute" else "Mute")
                }
                FilledTonalIconButton(onClick = { RemoteAudio.setSpeaker(ctx, !speaker) }, modifier = Modifier.size(64.dp)) {
                    Icon(if (speaker) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeDown, if (speaker) "Speaker on" else "Earpiece")
                }
            }
            if (!live && call.state == "active") {
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = { scope.launch { RemoteApi.takeAudio() } }) { Text("Try audio on this device again") }
            }
            Spacer(Modifier.height(24.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (call.state == "ringing") {
                FilledIconButton(
                    onClick = { scope.launch { RemoteApi.answer() } }, modifier = Modifier.size(76.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Green, contentColor = Color.White),
                ) { Icon(Icons.Rounded.Call, "Answer", Modifier.size(32.dp)) }
            }
            FilledIconButton(
                onClick = { scope.launch { RemoteApi.hangup() } }, modifier = Modifier.size(76.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Icon(Icons.Rounded.CallEnd, if (call.state == "ringing") "Decline" else "Hang up", Modifier.size(32.dp)) }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            FilledTonalButton(onClick = {
                number?.let { UiNav.openThread.value = it }
                onOpenApp()
            }) {
                Icon(Icons.Rounded.Message, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Message / open Weby")
            }
        }
    }
    }
}

/** Says plainly whether voice is flowing, in which direction, and if not, why not. */
@Composable
private fun AudioPanel(state: String, live: Boolean, note: String, caps: String, inLevel: Float, outLevel: Float) {
    val ain by animateFloatAsState(if (live) inLevel else 0f, label = "in")
    val aout by animateFloatAsState(if (live) outLevel else 0f, label = "out")
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (live) {
            Text("Audio is on this device", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Meter("Hearing the caller", ain)
            Meter("Sending your voice", aout)
        } else {
            Text("Audio is NOT on this device", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
            val full = when {
                    note.isNotEmpty() -> note
                    caps == "" -> "The SIM phone did not report call-audio support. Update Weby on the SIM phone to the latest version."
                    caps == "unsupported_os" -> "The SIM phone runs Android 10 or older, which cannot share call audio. Use Bluetooth earbuds on the SIM phone."
                    caps == "not_paired" -> "Call audio is not set up on the SIM phone yet. On that phone: Weby → Status → Call audio."
                    caps == "helper_down" -> "The SIM phone's audio helper is not running. Turn on Wi-Fi and Wireless debugging on that phone."
                    state == "ringing" -> "Answer to start the audio."
                    else -> "Audio starts when the call connects."
                }
            Text(full.substringBefore("\n\nDetails:"), style = MaterialTheme.typography.bodyMedium)
            if ("\n\nDetails:" in full) {
                Text(
                    full.substringAfter("\n\nDetails:").trim(), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state == "active") Text(
                "The call itself still works: the voice is on the SIM phone (or its Bluetooth headset). You can keep controlling the call here.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Meter(label: String, value: Float) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        LinearProgressIndicator(progress = { value }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape))
    }
}

private fun formatClock(sec: Long): String = "%02d:%02d".format(sec / 60, sec % 60)

/** Android 14+ can switch off full-screen call screens for apps that are not the phone app; offer the setting. */
@Composable
fun FullScreenNotice() {
    val ctx = LocalContext.current
    if (Build.VERSION.SDK_INT < 34) return
    val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
    if (nm.canUseFullScreenIntent()) return
    FilledTonalButton(
        onClick = {
            try {
                ctx.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, android.net.Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Exception) {
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Allow full-screen incoming calls") }
}
