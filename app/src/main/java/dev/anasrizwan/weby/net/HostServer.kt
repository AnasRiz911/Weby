package dev.anasrizwan.weby.net

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothServerSocket
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dev.anasrizwan.weby.core.Crypto
import dev.anasrizwan.weby.core.LinkBus
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.PairingInfo
import dev.anasrizwan.weby.core.Peer
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.phone.CallController
import dev.anasrizwan.weby.phone.SmsSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Pairing-window control used by the UI on the SIM host. */
object Pairing {
    fun begin(): PairingInfo =
        PairingInfo(Crypto.pairingCode(), System.currentTimeMillis() + HostServer.PAIRING_WINDOW_MS)
            .also { LinkState.pairing.value = it }

    fun cancel() { LinkState.pairing.value = null }
}

/**
 * Runs on the phone that holds the SIM. Accepts connections from paired remotes, executes their commands
 * (dial, answer, hang up, send SMS) and pushes phone events (incoming SMS/OTP, call state) to them.
 */
class HostServer(private val ctx: Context, private val scope: CoroutineScope) {
    companion object {
        const val PORT = 47821
        const val SERVICE_TYPE = "_weby._tcp."
        const val PAIRING_WINDOW_MS = 120_000L
        private const val MAX_PAIR_FAILURES = 5
        private const val MAX_PENDING_HANDSHAKES = 8
    }

    private var server: ServerSocket? = null
    private var btServer: BluetoothServerSocket? = null
    private val sessions = ConcurrentHashMap<String, SecureLink>()
    private val handshakes = AtomicInteger(0)
    private val calls = CallController(ctx)
    private val audio = dev.anasrizwan.weby.audio.HostAudio(ctx, scope) { id, o ->
        sessions[id]?.let { l -> try { l.sendSecure(o) } catch (_: Exception) { l.close() } }
    }
    private var nsd: NsdManager? = null
    private var registration: NsdManager.RegistrationListener? = null
    private val jobs = mutableListOf<Job>()

    fun start() {
        LinkState.hostRunning.value = true
        jobs += scope.launch(Dispatchers.IO) { acceptLoop() }
        jobs += scope.launch(Dispatchers.IO) { btLoop() }
        jobs += scope.launch(Dispatchers.IO) {
            LinkBus.events.collect {
                if (it.optString("t") == "call_state") audio.onCallState(it.optString("state"))
                broadcast(it)
            }
        }
        jobs += scope.launch(Dispatchers.IO) {
            while (true) {
                val st = dev.anasrizwan.weby.core.DeviceStatus.read(ctx)
                LinkState.selfStatus.value = st
                broadcast(JSONObject().put("t", "status").put("d", st.toJson()))
                delay(20_000)
            }
        }
        audio.prepare()
        jobs += scope.launch {
            while (isActive) {
                delay(1000)
                val p = LinkState.pairing.value
                if (p != null && System.currentTimeMillis() > p.expiresAt) LinkState.pairing.value = null
            }
        }
    }

    fun stop() {
        jobs.forEach { it.cancel() }
        jobs.clear()
        try { server?.close() } catch (_: Exception) {}
        try { btServer?.close() } catch (_: Exception) {}
        sessions.values.forEach { it.close() }
        sessions.clear()
        try { registration?.let { nsd?.unregisterService(it) } } catch (_: Exception) {}
        LinkState.hostRunning.value = false
        LinkState.connectedRemotes.value = emptyList()
        LinkState.pairing.value = null
    }

    // ---- accepting -----------------------------------------------------------------------------
    private fun acceptLoop() {
        try {
            val s = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(PORT))
            }
            server = s
            registerNsd()
            while (!s.isClosed) {
                val c = s.accept()
                if (handshakes.get() >= MAX_PENDING_HANDSHAKES) {
                    c.close()
                    continue
                }
                scope.launch(Dispatchers.IO) { handle(SecureLink(c), c) }
            }
        } catch (e: Exception) {
            if (server?.isClosed != true) LinkState.toast("Couldn't start sharing: ${e.message}")
        }
    }

    private fun registerNsd() {
        val mgr = ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
        nsd = mgr
        val info = NsdServiceInfo().apply {
            serviceName = "Weby-" + Prefs.deviceId.take(8)
            serviceType = SERVICE_TYPE
            port = PORT
            setAttribute("id", Prefs.deviceId)
            setAttribute("name", Prefs.deviceName)
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
        }
        registration = l
        mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, l)
    }

    /** Bluetooth listener: starts as soon as Bluetooth is on and the permission is granted, and keeps retrying. */
    private suspend fun btLoop() {
        while (currentCoroutineContext().isActive) {
            val adapter = BtLink.adapter(ctx)
            if (adapter != null && adapter.isEnabled && BtLink.hasPermission(ctx)) {
                try { acceptBluetooth(adapter) } catch (_: Exception) {}
            }
            delay(5000)
        }
    }

    @SuppressLint("MissingPermission")
    private fun acceptBluetooth(adapter: BluetoothAdapter) {
        val s = adapter.listenUsingInsecureRfcommWithServiceRecord("Weby", BtLink.SERVICE_UUID)
        btServer = s
        try {
            while (true) {
                val c = s.accept()
                if (handshakes.get() >= MAX_PENDING_HANDSHAKES) {
                    c.close()
                    continue
                }
                val link = SecureLink(c)
                scope.launch(Dispatchers.IO) { handle(link, null) }
                // Bluetooth sockets have no read timeout, so drop links that never finish the handshake.
                scope.launch {
                    delay(10_000)
                    if (!link.authenticated) link.close()
                }
            }
        } finally {
            try { s.close() } catch (_: Exception) {}
            btServer = null
        }
    }

    private fun handle(link: SecureLink, socket: Socket?) {
        handshakes.incrementAndGet()
        var counted = true
        try {
            socket?.soTimeout = 10_000
            socket?.tcpNoDelay = true
            val hello = link.receiveJson()
            val peer: Peer? = when (hello.optString("mode")) {
                "pair" -> { pair(link); null }
                "auth" -> auth(link, hello)
                else -> null
            }
            if (peer == null) return
            handshakes.decrementAndGet()
            counted = false
            socket?.soTimeout = 45_000
            runSession(peer, link)
        } catch (_: Exception) {
        } finally {
            if (counted) handshakes.decrementAndGet()
            link.close()
        }
    }

    // ---- handshakes ----------------------------------------------------------------------------
    private fun error(link: SecureLink, msg: String) {
        link.sendJson(JSONObject().put("t", "error").put("m", msg))
    }

    private fun pair(link: SecureLink) {
        val p = LinkState.pairing.value
        if (p == null || System.currentTimeMillis() > p.expiresAt) {
            error(link, "pairing_closed")
            return
        }
        val salt = Crypto.random(16)
        link.sendJson(
            JSONObject().put("t", "pair_challenge").put("hostId", Prefs.deviceId)
                .put("hostName", Prefs.deviceName).put("salt", Crypto.b64(salt))
        )
        val pk = Crypto.deriveKey(p.code, salt)
        val req = try {
            link.receiveSealed(pk)
        } catch (_: Exception) {
            if (p.failures.incrementAndGet() >= MAX_PAIR_FAILURES) LinkState.pairing.value = null
            error(link, "bad_code")
            return
        }
        val id = req.getString("id")
        val name = req.optString("name", "Device").take(40)
        val sessionKey = Crypto.random(32)
        Prefs.savePeer(Peer(id, name, sessionKey, link.remoteAddress))
        link.sendSealed(
            pk,
            JSONObject().put("t", "pair_ok").put("key", Crypto.b64(sessionKey))
                .put("hostId", Prefs.deviceId).put("hostName", Prefs.deviceName)
        )
        LinkState.pairing.value = null
        LinkState.toast("Paired with $name")
    }

    private fun auth(link: SecureLink, hello: JSONObject): Peer? {
        val peer = Prefs.peers().firstOrNull { it.id == hello.optString("id") }
        if (peer == null) {
            error(link, "not_paired")
            return null
        }
        val nonce = Crypto.b64(Crypto.random(16))
        link.sendJson(JSONObject().put("t", "auth_challenge").put("n", nonce))
        val resp = try { link.receiveSealed(peer.key) } catch (_: Exception) { return null }
        if (resp.optString("t") != "auth" || resp.optString("n") != nonce) return null
        link.sendSealed(
            peer.key,
            JSONObject().put("t", "ready").put("hostName", Prefs.deviceName).put("sims", simsJson())
        )
        link.key = peer.key
        link.resetSeq()
        link.authenticated = true
        return peer
    }

    private fun simsJson(): JSONArray {
        val arr = JSONArray()
        calls.sims().forEach { arr.put(JSONObject().put("i", it.index).put("l", it.label)) }
        return arr
    }

    // ---- session -------------------------------------------------------------------------------
    private fun publishRemotes() {
        LinkState.connectedRemotes.value =
            Prefs.peers().filter { sessions.containsKey(it.id) }.map { it.name }
    }

    private fun runSession(peer: Peer, link: SecureLink) {
        sessions.put(peer.id, link)?.close()
        publishRemotes()
        try {
            link.sendSecure(LinkBus.callEvent())
            link.sendSecure(audio.capsEvent())
            LinkState.selfStatus.value?.let { link.sendSecure(JSONObject().put("t", "status").put("d", it.toJson())) }
            audio.prepare()
            while (true) handleCommand(peer, link, link.receiveSecure())
        } catch (_: Exception) {
        } finally {
            if (sessions[peer.id] === link) { sessions.remove(peer.id); audio.peerLeft(peer.id); LinkState.remoteDeviceStatuses.value = LinkState.remoteDeviceStatuses.value - peer.id }
            publishRemotes()
        }
    }

    private fun handleCommand(peer: Peer, link: SecureLink, m: JSONObject) {
        val rid = m.optString("rid")
        when (m.optString("t")) {
            "ping" -> link.sendSecure(JSONObject().put("t", "pong"))
            "sync" -> link.sendSecure(LinkBus.callEvent())
            "status" -> LinkState.remoteDeviceStatuses.value =
                LinkState.remoteDeviceStatuses.value + (peer.id to dev.anasrizwan.weby.core.DeviceStatus.fromJson(m.getJSONObject("d")))
            "au" -> audio.onUplink(peer.id, m.optString("d"))
            "audio_take" -> audio.take(peer.id)
            "dial" -> { audio.take(peer.id); ack(link, rid, calls.dial(m.optString("number"), if (m.has("sim")) m.getInt("sim") else null)) }
            "answer" -> { audio.take(peer.id); ack(link, rid, calls.answer()) }
            "hangup" -> ack(link, rid, calls.hangup())
            "list" -> {
                val what = m.optString("what")
                val offset = m.optInt("offset")
                link.sendSecure(
                    dev.anasrizwan.weby.phone.PhoneData.page(ctx, what, offset).put("t", "page").put("what", what).put("offset", offset)
                )
            }
            "sms_send" -> ack(link, rid, SmsSender.send(ctx, m.optString("to"), m.optString("body")))
        }
    }

    private fun ack(link: SecureLink, rid: String, r: Result<Unit>) {
        link.sendSecure(
            JSONObject().put("t", "ack").put("rid", rid).put("ok", r.isSuccess)
                .put("err", r.exceptionOrNull()?.message ?: "")
        )
    }

    private fun broadcast(event: JSONObject) {
        sessions.values.forEach { s ->
            try { s.sendSecure(JSONObject(event.toString())) } catch (_: Exception) { s.close() }
        }
    }
}
