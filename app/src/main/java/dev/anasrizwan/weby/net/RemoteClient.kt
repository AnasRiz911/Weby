package dev.anasrizwan.weby.net

import android.content.Context
import dev.anasrizwan.weby.core.CallEntry
import dev.anasrizwan.weby.core.CallInfo
import dev.anasrizwan.weby.core.Contact
import dev.anasrizwan.weby.core.DataStore
import dev.anasrizwan.weby.core.Crypto
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Msg
import dev.anasrizwan.weby.core.MessageStore
import dev.anasrizwan.weby.core.Peer
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.core.RemoteStatus
import dev.anasrizwan.weby.core.SimInfo
import dev.anasrizwan.weby.service.Notifs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

class PairingException(message: String) : IOException(message)

/**
 * Runs on every device that borrows a SIM. Keeps one encrypted connection to the paired host
 * (reconnecting with back-off), shows incoming calls/SMS/OTPs and sends commands back.
 */
class RemoteClient(private val ctx: Context, private val scope: CoroutineScope, val peerId: String) {
    companion object {
        /** The client of the SIM phone calls and messages currently go through. */
        val current: RemoteClient? get() = RemoteHub.active()

        /** First-time pairing over Wi-Fi with the 8-digit code shown on the SIM phone. */
        suspend fun pairWith(ip: String, port: Int, code: String): Result<Peer> =
            pairOver(code, ip.trim(), null) {
                val socket = Socket()
                try {
                    socket.connect(InetSocketAddress(ip.trim(), port), 4000)
                    socket.soTimeout = 15_000
                    SecureLink(socket)
                } catch (e: Exception) {
                    try { socket.close() } catch (_: Exception) {}
                    throw e
                }
            }

        /** First-time pairing over Bluetooth (the two phones must already be paired in Android's Bluetooth settings). */
        suspend fun pairWithBluetooth(ctx: Context, address: String, code: String): Result<Peer> =
            pairOver(code, null, address) { BtLink.connect(ctx, address) }

        private suspend fun pairOver(code: String, ip: String?, bt: String?, open: () -> SecureLink): Result<Peer> =
            withContext(Dispatchers.IO) {
                try {
                    open().use { link ->
                        link.sendJson(JSONObject().put("mode", "pair").put("id", Prefs.deviceId).put("name", Prefs.deviceName))
                        val challenge = link.receiveJson()
                        if (challenge.optString("t") == "error") {
                            return@withContext Result.failure(PairingException(friendly(challenge.optString("m"))))
                        }
                        val salt = Crypto.unb64(challenge.getString("salt"))
                        val pk = Crypto.deriveKey(code.filter { it.isDigit() }, salt)
                        link.sendSealed(pk, JSONObject().put("t", "pair_req").put("id", Prefs.deviceId).put("name", Prefs.deviceName))
                        val raw = link.receiveRaw()
                        // A wrong code makes the host answer with a plain JSON error instead of a sealed frame.
                        val plain = runCatching { JSONObject(String(raw, Charsets.UTF_8)) }.getOrNull()
                        if (plain != null && plain.optString("t") == "error") {
                            return@withContext Result.failure(PairingException(friendly(plain.optString("m"))))
                        }
                        val ok = JSONObject(String(Crypto.open(pk, raw), Charsets.UTF_8))
                        val peer = Peer(
                            ok.getString("hostId"),
                            ok.optString("hostName", "Host"),
                            Crypto.unb64(ok.getString("key")),
                            ip,
                            bt,
                        )
                        Prefs.savePeer(peer)
                        Result.success(peer)
                    }
                } catch (e: PairingException) {
                    Result.failure(e)
                } catch (_: Exception) {
                    Result.failure(
                        PairingException(
                            if (bt != null) "Couldn't reach the SIM phone over Bluetooth. Check that Bluetooth is on and the code is current."
                            else "Couldn't reach the SIM phone. Check that both devices are on the same Wi-Fi and the code is current."
                        )
                    )
                }
            }

        private fun friendly(code: String) = when (code) {
            "bad_code" -> "That code isn't right. Check the code on the SIM phone."
            "pairing_closed" -> "Pairing isn't open on the SIM phone. Tap \"Pair a new device\" there first."
            else -> "Pairing failed."
        }
    }

    val pending = ConcurrentHashMap<String, Msg>()
    private var job: Job? = null
    private var pingJob: Job? = null
    private var statusJob: Job? = null
    @Volatile private var link: SecureLink? = null
    @Volatile private var connectedOnce = false

    // What this phone last reported. Only the active phone's values are shown; switching phones copies them over.
    @Volatile private var cStatus = RemoteStatus.SEARCHING
    @Volatile private var cTransport = ""
    @Volatile private var cHostName: String? = null
    @Volatile private var cSims: List<SimInfo> = emptyList()
    @Volatile private var cCall = CallInfo()
    @Volatile private var cStarted = 0L
    @Volatile private var cHostDev: dev.anasrizwan.weby.core.DeviceStatus? = null
    @Volatile private var cCaps = ""

    val connected: Boolean get() = link != null

    val isFront: Boolean get() = LinkState.activePeerId.value == peerId

    private fun live() {
        val name = cHostName ?: Prefs.peers().firstOrNull { it.id == peerId }?.name ?: "SIM phone"
        LinkState.peerLive.value = LinkState.peerLive.value + (peerId to dev.anasrizwan.weby.core.PeerLive(
            name, cStatus, cHostDev?.battery ?: -1, cHostDev?.charging ?: false,
        ))
    }
    private fun setStatus(v: RemoteStatus) { cStatus = v; if (isFront) LinkState.remoteStatus.value = v; live() }
    private fun setTransport(v: String) { cTransport = v; if (isFront) LinkState.transport.value = v }
    private fun setHostName(v: String?) { cHostName = v; if (isFront) LinkState.hostName.value = v; live() }
    private fun setSims(v: List<SimInfo>) { cSims = v; if (isFront) LinkState.sims.value = v }
    private fun setCall(v: CallInfo) { cCall = v; if (isFront) LinkState.call.value = v }
    private fun setStarted(v: Long) { cStarted = v; if (isFront) LinkState.callStartedAt.value = v }
    private fun setHostDev(v: dev.anasrizwan.weby.core.DeviceStatus?) { cHostDev = v; if (isFront) LinkState.hostDeviceStatus.value = v; live() }
    private fun setCaps(v: String) { cCaps = v; if (isFront) LinkState.audioCaps.value = v }

    /** Shows this phone's last known state in the UI (it just became the active phone). */
    fun publish() {
        LinkState.remoteStatus.value = cStatus
        LinkState.transport.value = cTransport
        LinkState.hostName.value = cHostName
        LinkState.sims.value = cSims
        LinkState.call.value = cCall
        LinkState.callStartedAt.value = cStarted
        LinkState.hostDeviceStatus.value = cHostDev
        LinkState.audioCaps.value = cCaps
    }

    fun start() {
        live()
        job = scope.launch(Dispatchers.IO) { loop() }
    }

    fun stop() {
        job?.cancel()
        pingJob?.cancel()
        statusJob?.cancel()
        link?.close()
        LinkState.peerLive.value = LinkState.peerLive.value - peerId
    }

    @Volatile private var warned = mutableSetOf<String>()

    fun requestPage(what: String, offset: Int = 0) {
        send(JSONObject().put("t", "list").put("what", what).put("offset", offset))
    }

    fun requestSync() {
        requestPage("contacts")
        requestPage("calls")
        requestPage("sms")
    }

    /** Blocking network write: never call from the main thread (use [RemoteApi]). */
    fun send(o: JSONObject): Boolean {
        val l = link ?: return false
        return try {
            l.sendSecure(o)
            true
        } catch (_: Exception) {
            l.close()
            false
        }
    }

    private suspend fun loop() {
        var backoff = 1000L
        while (currentCoroutineContext().isActive) {
            val peer = Prefs.peers().firstOrNull { it.id == peerId } ?: return
            connectedOnce = false
            setStatus(RemoteStatus.SEARCHING)
            try {
                session(peer)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            link = null
            setTransport("")
            pingJob?.cancel()
            statusJob?.cancel()
            setHostDev(null)
            setCall(CallInfo())
            if (isFront) {
                Notifs.cancelCall(ctx)
                dev.anasrizwan.weby.audio.RemoteAudio.stop(ctx)
            }
            setStatus(RemoteStatus.SEARCHING)
            backoff = if (connectedOnce) 1000L else minOf(backoff * 2, 15_000L)
            delay(backoff)
        }
    }

    private class Conn(val link: SecureLink, val socket: Socket?, val ip: String?, val transport: String)

    /** Wi-Fi first; if the SIM phone can't be reached that way, fall back to Bluetooth. */
    private fun connect(peer: Peer): Conn? {
        val found = LinkState.discovered.value[peer.id]
        val ip = found?.ip ?: peer.ip
        if (ip != null) {
            val s = Socket()
            try {
                s.connect(InetSocketAddress(ip, found?.port ?: HostServer.PORT), 4000)
                s.soTimeout = 10_000
                s.tcpNoDelay = true
                return Conn(SecureLink(s), s, ip, "Wi-Fi")
            } catch (_: Exception) {
                try { s.close() } catch (_: Exception) {}
            }
        }
        val addr = peer.bt
        if (addr != null && BtLink.hasPermission(ctx)) {
            try {
                return Conn(BtLink.connect(ctx, addr), null, null, "Bluetooth")
            } catch (_: Exception) {
            }
        }
        return null
    }

    @Volatile private var lastRx = 0L

    private fun session(peer: Peer) {
        setStatus(RemoteStatus.CONNECTING)
        val c = connect(peer) ?: return
        val l = c.link
        val socket = c.socket
        val ip = c.ip
        try {
            l.sendJson(JSONObject().put("mode", "auth").put("id", Prefs.deviceId).put("name", Prefs.deviceName))
            val challenge = l.receiveJson()
            if (challenge.optString("t") == "error") {
                if (challenge.optString("m") == "not_paired") {
                    Prefs.removePeer(peer.id)
                    LinkState.toast("The SIM phone no longer has this device paired. Pair again to continue.")
                }
                return
            }
            l.sendSealed(peer.key, JSONObject().put("t", "auth").put("n", challenge.getString("n")))
            val ready = l.receiveSealed(peer.key)
            l.key = peer.key
            l.resetSeq()
            link = l
            socket?.soTimeout = 45_000
            connectedOnce = true
            lastRx = System.currentTimeMillis()

            setHostName(ready.optString("hostName", peer.name))
            val sims = ready.optJSONArray("sims")
            setSims((0 until (sims?.length() ?: 0)).map {
                val o = sims!!.getJSONObject(it)
                SimInfo(o.getInt("i"), o.getString("l"))
            })
            setTransport(c.transport)
            setStatus(RemoteStatus.CONNECTED)
            if (ip != null && ip != peer.ip) Prefs.updatePeerIp(peer.id, ip)

            statusJob?.cancel()
            statusJob = scope.launch(Dispatchers.IO) {
                while (isActive) {
                    val st = dev.anasrizwan.weby.core.DeviceStatus.read(ctx)
                    LinkState.selfStatus.value = st
                    try { l.sendSecure(JSONObject().put("t", "status").put("d", st.toJson())) } catch (_: Exception) { break }
                    delay(20_000)
                }
            }
            pingJob = scope.launch(Dispatchers.IO) {
                while (isActive) {
                    delay(15_000)
                    // The host answers every ping; if nothing has arrived for a minute the link is dead (Bluetooth has no read timeout).
                    if (System.currentTimeMillis() - lastRx > 60_000) {
                        l.close()
                        break
                    }
                    send(JSONObject().put("t", "ping"))
                }
            }
            send(JSONObject().put("t", "sync"))
            warned = mutableSetOf()
            if (isFront) requestSync()
            while (true) {
                val event = l.receiveSecure()
                lastRx = System.currentTimeMillis()
                handleEvent(event)
            }
        } finally {
            l.close()
        }
    }

    private fun handleEvent(o: JSONObject) {
        when (o.optString("t")) {
            "call_state" -> {
                val state = o.optString("state", "idle")
                val number = if (o.isNull("number")) null else o.optString("number")
                val was = cCall.state
                // A call on another SIM phone brings that phone to the front, so the call screen and audio follow it.
                if (state != "idle" && !isFront) { setCall(CallInfo(state, number)); RemoteHub.select(peerId) }
                setCall(CallInfo(state, number))
                if (state == "active" && was != "active") setStarted(System.currentTimeMillis())
                if (state == "idle") setStarted(0L)
                if (state == "idle" && was != "idle" && isFront) {
                    scope.launch(Dispatchers.IO) {
                        delay(1500)
                        requestPage("calls")
                    }
                }
                if (isFront) when (state) {
                    "ringing" -> { Notifs.cancelOngoing(ctx); Notifs.incomingCall(ctx, number, cHostName) }
                    "active", "dialing" -> { Notifs.cancelCall(ctx); Notifs.ongoingCall(ctx, number, state == "dialing") }
                    else -> { Notifs.cancelCall(ctx); Notifs.cancelOngoing(ctx) }
                }
            }
            "status" -> setHostDev(dev.anasrizwan.weby.core.DeviceStatus.fromJson(o.getJSONObject("d")))
            "audio_caps" -> setCaps(o.optString("state"))
            "au" -> if (isFront) dev.anasrizwan.weby.audio.RemoteAudio.play(o.optString("d"))
            "audio_on" -> if (isFront) dev.anasrizwan.weby.audio.RemoteAudio.start(
                ctx, listen = o.optBoolean("listen", true), speak = o.optBoolean("speak", true),
            )
            "audio_off" -> if (isFront) dev.anasrizwan.weby.audio.RemoteAudio.stop(ctx, o.optString("why"))
            "sms_in" -> {
                val m = Msg(
                    id = o.getString("id"),
                    address = o.getString("from"),
                    body = o.getString("body"),
                    ts = o.getLong("ts"),
                    incoming = true,
                    otp = o.optString("otp").takeIf { it.isNotEmpty() },
                )
                MessageStore.add(m)
                if (!LinkState.appVisible) Notifs.incomingSms(ctx, m, peerId, if (Prefs.peers().size > 1) cHostName else null)
            }
            "page" -> {
                if (!isFront) return
                val what = o.optString("what")
                val off = o.optInt("offset")
                val err = o.optString("err")
                if (err.isNotEmpty()) {
                    if (err.startsWith("permission_") && warned.add(what)) {
                        LinkState.toast("Allow the ${if (what == "calls") "call log" else what} permission on the SIM phone to sync it here.")
                    }
                    return
                }
                val arr = o.optJSONArray("items") ?: JSONArray()
                val more = o.optBoolean("more")
                when (what) {
                    "contacts" -> DataStore.contactsPage(off, (0 until arr.length()).map {
                        arr.getJSONObject(it).let { c -> Contact(c.optString("n"), c.optString("p")) }
                    }, more)
                    "calls" -> DataStore.callsPage(off, (0 until arr.length()).map {
                        arr.getJSONObject(it).let { c ->
                            CallEntry(
                                c.getString("id"), c.optString("p"), c.optString("n").takeIf { s -> s.isNotEmpty() },
                                c.optInt("ty"), c.optLong("ts"), c.optLong("d"),
                            )
                        }
                    }, more)
                    "sms" -> MessageStore.addAll((0 until arr.length()).map {
                        arr.getJSONObject(it).let { m ->
                            Msg(m.getString("id"), m.optString("a"), m.optString("b"), m.optLong("ts"), m.optBoolean("in"))
                        }
                    })
                }
                if (more) requestPage(what, o.optInt("next", off + arr.length()))
            }
            "ack" -> {
                val sent = pending.remove(o.optString("rid"))
                if (o.optBoolean("ok")) sent?.let { MessageStore.add(it) }
                else LinkState.toast(o.optString("err").ifEmpty { "That didn't work on the SIM phone." })
            }
        }
    }
}

/** Main-thread-safe wrappers for UI code. Each returns false if the host isn't connected. */
object RemoteApi {
    private fun client(peer: String? = null) =
        peer?.takeIf { it.isNotEmpty() }?.let { RemoteHub.client(it) } ?: RemoteHub.active()

    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        client()?.let { it.requestSync(); true } ?: false
    }

    suspend fun dial(number: String, sim: Int?, peer: String? = null): Boolean = withContext(Dispatchers.IO) {
        peer?.takeIf { it.isNotEmpty() }?.let { RemoteHub.select(it) }
        client()?.send(JSONObject().put("t", "dial").put("rid", Prefs.newId()).put("number", number).apply {
            if (sim != null) put("sim", sim)
        }) ?: false
    }

    suspend fun answer(): Boolean = withContext(Dispatchers.IO) {
        client()?.send(JSONObject().put("t", "answer").put("rid", Prefs.newId())) ?: false
    }

    suspend fun takeAudio(): Boolean = withContext(Dispatchers.IO) {
        client()?.send(JSONObject().put("t", "audio_take")) ?: false
    }

    suspend fun hangup(): Boolean = withContext(Dispatchers.IO) {
        client()?.send(JSONObject().put("t", "hangup").put("rid", Prefs.newId())) ?: false
    }

    suspend fun sendSms(to: String, body: String, peer: String? = null): Boolean = withContext(Dispatchers.IO) {
        val c = client(peer) ?: return@withContext false
        val rid = Prefs.newId()
        c.pending[rid] = Msg(rid, to, body, System.currentTimeMillis(), incoming = false)
        c.send(JSONObject().put("t", "sms_send").put("rid", rid).put("to", to).put("body", body))
    }
}
