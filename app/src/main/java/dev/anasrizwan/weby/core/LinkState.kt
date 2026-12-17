package dev.anasrizwan.weby.core

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/** Observable app state shared between the background service and the UI. */
/** One paired SIM phone as the remote sees it. */
data class PeerLive(val name: String, val status: RemoteStatus, val battery: Int = -1, val charging: Boolean = false)

object LinkState {
    val role = MutableStateFlow(Role.NONE)
    val deviceName = MutableStateFlow("")
    val peers = MutableStateFlow<List<Peer>>(emptyList())

    // Host
    val hostRunning = MutableStateFlow(false)
    val connectedRemotes = MutableStateFlow<List<String>>(emptyList())
    val pairing = MutableStateFlow<PairingInfo?>(null)

    // Remote
    val remoteStatus = MutableStateFlow(RemoteStatus.OFF)
    val hostName = MutableStateFlow<String?>(null)
    val sims = MutableStateFlow<List<SimInfo>>(emptyList())
    val call = MutableStateFlow(CallInfo())
    val discovered = MutableStateFlow<Map<String, DiscoveredHost>>(emptyMap())

    /** Remote: which paired SIM phone calls, messages and contacts currently go through. */
    val activePeerId = MutableStateFlow<String?>(null)
    /** Remote: every paired SIM phone and whether it is reachable. */
    val peerLive = MutableStateFlow<Map<String, PeerLive>>(emptyMap())

    /** This device's own battery and connections, refreshed every 20 s. */
    val selfStatus = MutableStateFlow<DeviceStatus?>(null)
    /** Remote: the SIM phone's status. */
    val hostDeviceStatus = MutableStateFlow<DeviceStatus?>(null)
    /** Host: the status of each connected device, by device id. */
    val remoteDeviceStatuses = MutableStateFlow<Map<String, DeviceStatus>>(emptyMap())

    /** Host: call-audio helper status line for the UI ("" = not set up). */
    val audioSetup = MutableStateFlow("")
    val audioReady = MutableStateFlow(false)

    /** Remote: this device is carrying the current call's voice. */
    val audioLive = MutableStateFlow(false)
    val audioNote = MutableStateFlow("")
    val audioSpeaker = MutableStateFlow(true)
    val audioMuted = MutableStateFlow(false)
    /** 0..1 loudness of what this device plays (caller) and sends (you); drives the call screen's meters. */
    val audioInLevel = MutableStateFlow(0f)
    val audioOutLevel = MutableStateFlow(0f)
    /** What the SIM phone says about call audio: "", "ready", "not_paired", "unsupported_os", "helper_down". */
    val audioCaps = MutableStateFlow("")
    val callStartedAt = MutableStateFlow(0L)

    /** "Wi-Fi" or "Bluetooth" while connected, otherwise empty. */
    val transport = MutableStateFlow("")

    /** One-shot messages for the UI snackbar. */
    val toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    fun toast(text: String) { toasts.tryEmit(text) }

    @Volatile var appVisible: Boolean = false
}

/** In-process event bus: broadcast receivers push phone events here, the host server forwards them to remotes. */
object LinkBus {
    val events = MutableSharedFlow<JSONObject>(extraBufferCapacity = 64)

    @Volatile var callState: String = "idle"
        private set
    @Volatile var callNumber: String? = null
        private set
    @Volatile private var pendingOutgoing: String? = null
    @Volatile private var lastIncoming: String? = null

    fun beginOutgoing(number: String) {
        pendingOutgoing = number
        publishCall("dialing", number)
    }

    /** Translate Android's PHONE_STATE broadcast into Weby's call states. */
    fun onPhoneState(state: String, number: String?) {
        val s = when (state) {
            "RINGING" -> "ringing"
            "OFFHOOK" -> "active"
            else -> "idle"
        }
        if (s == "ringing" && number != null) lastIncoming = number
        val n = when (s) {
            "ringing" -> number ?: lastIncoming
            "active" -> pendingOutgoing ?: lastIncoming
            else -> null
        }
        if (s == "idle") {
            pendingOutgoing = null
            lastIncoming = null
        }
        publishCall(s, n)
    }

    private fun publishCall(state: String, number: String?) {
        if (state == callState && number == callNumber) return
        callState = state
        callNumber = number
        events.tryEmit(callEvent())
    }

    fun callEvent(): JSONObject =
        JSONObject().put("t", "call_state").put("state", callState).put("number", callNumber ?: JSONObject.NULL)
}
