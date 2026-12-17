package dev.anasrizwan.weby.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.anasrizwan.weby.core.Clip
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.core.RemoteStatus
import dev.anasrizwan.weby.core.Role
import dev.anasrizwan.weby.net.Discovery
import dev.anasrizwan.weby.net.HostServer
import dev.anasrizwan.weby.net.RemoteApi
import dev.anasrizwan.weby.net.RemoteHub
import dev.anasrizwan.weby.net.RemoteHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the device link alive.
 * On the SIM phone it runs the host server; on every other device it keeps the connection to the host.
 */
class LinkService : Service() {
    companion object {
        const val ACTION_ANSWER = "dev.anasrizwan.weby.ANSWER"
        const val ACTION_REJECT = "dev.anasrizwan.weby.REJECT"
        const val ACTION_COPY = "dev.anasrizwan.weby.COPY"
        const val ACTION_REPLY = "dev.anasrizwan.weby.REPLY"
        const val ACTION_REPLY_DECLINE = "dev.anasrizwan.weby.REPLY_DECLINE"
        const val ACTION_CALLBACK = "dev.anasrizwan.weby.CALLBACK"
        const val ACTION_MIC = "dev.anasrizwan.weby.MIC"
        const val ACTION_MARK_READ = "dev.anasrizwan.weby.MARK_READ"

        /** Asks the service to also count as a microphone service while a call's voice is carried (Android 14+ needs it). */
        fun micOn(ctx: Context) {
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, LinkService::class.java).setAction(ACTION_MIC)) }
            catch (_: Exception) {}
        }

        fun start(ctx: Context) {
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, LinkService::class.java))
            } catch (_: Exception) {
                // Background start was refused by the OS; the link resumes the next time the app is opened.
            }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, LinkService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var host: HostServer? = null
    private var running = Role.NONE
    private var multicast: WifiManager.MulticastLock? = null
    private var statusJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A foreground service must call startForeground promptly after being started.
        try {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            if (intent?.action == ACTION_MIC &&
                checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            ServiceCompat.startForeground(this, Notifs.ID_SERVICE, Notifs.service(this, statusText()), type)
        } catch (_: Exception) {
            // Android refused a foreground start from the background (e.g. a notification button tapped while the
            // service was not running). The requested action below still runs; the link resumes when the app opens.
        }

        when (intent?.action) {
            ACTION_ANSWER -> scope.launch(Dispatchers.IO) { RemoteApi.answer() }
            ACTION_REJECT -> scope.launch(Dispatchers.IO) { RemoteApi.hangup() }
            ACTION_REPLY, ACTION_REPLY_DECLINE -> {
                val to = intent.getStringExtra("address")
                val text = androidx.core.app.RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(Notifs.KEY_REPLY)?.toString()?.trim()
                if (to != null && !text.isNullOrEmpty()) {
                    scope.launch(Dispatchers.IO) {
                        if (intent.action == ACTION_REPLY_DECLINE) RemoteApi.hangup()
                        RemoteApi.sendSms(to, text, intent.getStringExtra("peer"))
                    }
                }
                intent.getStringExtra("nid")?.toIntOrNull()?.let { Notifs.cancelId(this, it) }
                if (intent.action == ACTION_REPLY_DECLINE) Notifs.cancelCall(this)
            }
            ACTION_MARK_READ -> intent.getStringExtra("nid")?.toIntOrNull()?.let { Notifs.cancelId(this, it) }
            ACTION_CALLBACK -> intent.getStringExtra("address")?.let { n ->
                scope.launch(Dispatchers.IO) { RemoteApi.dial(n, null, intent.getStringExtra("peer")) }
                Notifs.cancelId(this, n.hashCode())
            }
            ACTION_COPY -> intent.getStringExtra("code")?.let { Clip.copy(this, it, sensitive = true) }
        }

        val role = Prefs.role
        if (role == Role.NONE || (role == Role.HOST && !Prefs.sharingEnabled)) {
            teardown()
            stopSelf()
            return START_NOT_STICKY
        }
        applyRole(role)
        return START_STICKY
    }

    private fun applyRole(role: Role) {
        if (running == role) return
        teardown()
        running = role
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        multicast = wifi?.createMulticastLock("weby-mdns")?.apply {
            setReferenceCounted(false)
            try { acquire() } catch (_: Exception) {}
        }
        when (role) {
            Role.HOST -> host = HostServer(applicationContext, scope).also { it.start() }
            Role.REMOTE -> {
                Discovery.start(applicationContext)
                RemoteHub.start(applicationContext, scope)
            }
            Role.NONE -> {}
        }
        statusJob = scope.launch {
            combine(LinkState.connectedRemotes, LinkState.remoteStatus) { _, _ -> statusText() }
                .distinctUntilChanged()
                .collect { Notifs.updateService(this@LinkService, it) }
        }
    }

    private fun teardown() {
        statusJob?.cancel()
        statusJob = null
        host?.stop()
        host = null
        RemoteHub.stop()
        if (running == Role.REMOTE) Discovery.stop()
        running = Role.NONE
        try { multicast?.release() } catch (_: Exception) {}
        multicast = null
    }

    private fun statusText(): String = when (Prefs.role) {
        Role.HOST -> {
            val n = LinkState.connectedRemotes.value.size
            if (n == 0) "Sharing this phone's SIM · waiting for devices"
            else "Sharing this phone's SIM · $n device${if (n == 1) "" else "s"} connected"
        }
        Role.REMOTE -> when (LinkState.remoteStatus.value) {
            RemoteStatus.CONNECTED -> "Connected to ${LinkState.hostName.value ?: "your SIM phone"}"
            RemoteStatus.UNPAIRED -> "Not paired yet"
            RemoteStatus.CONNECTING -> "Connecting…"
            else -> "Looking for your SIM phone…"
        }
        Role.NONE -> "Weby"
    }

    override fun onDestroy() {
        teardown()
        scope.cancel()
        super.onDestroy()
    }
}
