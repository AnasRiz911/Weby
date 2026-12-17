package dev.anasrizwan.weby.audio

import android.content.Context
import android.util.Base64
import dev.anasrizwan.weby.adb.Adb
import dev.anasrizwan.weby.adb.AdbSetup
import android.provider.Settings
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * SIM-phone side of call audio. The device that placed or answered the call (the "owner") gets the far end's voice
 * and its own microphone is injected into the call, through the shell helper. Everything else about the call is
 * unchanged, so the SIM phone itself can still be used.
 */
class HostAudio(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val sendTo: (peerId: String, JSONObject) -> Unit,
) {
    private val bridge = HelperBridge(ctx)
    @Volatile private var owner: String? = null
    @Volatile private var active = false
    @Volatile private var callState = "idle"

    companion object { @Volatile var current: HostAudio? = null }

    init {
        current = this
        bridge.onDown = { pcm ->
            owner?.let { sendTo(it, JSONObject().put("t", "au").put("d", Base64.encodeToString(pcm, Base64.NO_WRAP))) }
        }
        bridge.onClosed = { if (active) { active = false; LinkState.audioReady.value = false } }
    }

    private fun supported() = Adb.supported && Prefs.adbPaired

    // ---- debugging only while a call needs it (so banking apps never see it) -------------------------------------
    @Volatile private var enabledByUs = false
    @Volatile private var devWasOn = true

    private fun auto() = Prefs.autoDebug && AdbSetup.hasSecureSettings(ctx)

    private fun debugOn() {
        if (!auto()) return
        val g = ctx.contentResolver
        val dev = Settings.Global.getInt(g, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val wifi = Settings.Global.getInt(g, "adb_wifi_enabled", 0) == 1
        if (dev && wifi) return
        devWasOn = dev
        if (!dev) Settings.Global.putInt(g, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
        Settings.Global.putInt(g, "adb_wifi_enabled", 1)
        enabledByUs = true
    }

    private fun debugOff() {
        if (!enabledByUs) return
        enabledByUs = false
        runCatching { bridge.quit() }
        Thread.sleep(300)
        Adb.reset()
        val g = ctx.contentResolver
        runCatching { Settings.Global.putInt(g, "adb_wifi_enabled", 0) }
        if (!devWasOn) runCatching { Settings.Global.putInt(g, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) }
        LinkState.audioReady.value = false
    }

    /** Debugging on (if Weby manages it), then the helper; the debugging service needs a few seconds to come up. */
    private fun ensureHelper(): Boolean {
        debugOn()
        repeat(if (enabledByUs) 10 else 2) {
            try { if (bridge.ensureRunning()) return true } catch (_: Throwable) {}
            Thread.sleep(1000)
        }
        return false
    }

    /** Warms the helper up in the background so the first call has audio straight away. */
    fun prepare() {
        if (!supported()) { setStatus(if (!Adb.supported) "Needs Android 11 or newer" else ""); return }
        if (auto() && callState == "idle") {
            setStatus("Ready. Wireless debugging is switched on only while a call needs it.")
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                val ok = ensureHelper()
                LinkState.audioReady.value = ok
                setStatus(if (ok) describeHello() else "The audio helper did not start. Turn Wi-Fi and Wireless debugging on.")
            } catch (t: Throwable) {
                LinkState.audioReady.value = false
                setStatus("Audio helper unavailable: ${(t.message ?: t.javaClass.simpleName).take(80)}")
            }
        }
    }

    private fun describeHello(): String {
        val h = bridge.hello ?: return "Ready"
        val icp = if (h.isNull("interceptable")) "unknown" else if (h.optBoolean("interceptable")) "yes" else "no"
        return "Helper running (Android ${h.optInt("sdk")}, call interception: $icp)"
    }

    /** What a remote should be told about call audio on this phone (shown on its call screen). */
    fun capsEvent(): JSONObject = JSONObject().put("t", "audio_caps").put("state", when {
        !Adb.supported -> "unsupported_os"
        !Prefs.adbPaired -> "not_paired"
        LinkState.audioReady.value -> "ready"
        else -> "helper_down"
    })

    private fun setStatus(s: String) { LinkState.audioSetup.value = s }

    /** A remote asked to carry this call's voice (it placed or answered the call, or tapped "Use this device"). */
    fun take(peerId: String) {
        owner = peerId
        sendTo(peerId, capsEvent())
        maybeStart()
    }

    fun onCallState(state: String) {
        callState = state
        when (state) {
            "idle" -> { stop(""); scope.launch(Dispatchers.IO) { Thread.sleep(500); debugOff() } }
            "ringing", "dialing" -> prepare()
            else -> maybeStart()
        }
    }

    private fun maybeStart() {
        val o = owner ?: return
        if (callState != "active" || active) return
        if (!supported()) {
            sendTo(o, JSONObject().put("t", "audio_off").put("why", "Call audio is not set up on the SIM phone. Voice stays on that phone."))
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                if (!ensureHelper()) throw IllegalStateException("helper not running")
                active = true
                bridge.startAudio(Prefs.audioMuteMic)
                val info = bridge.awaitInfo(3000)
                if (info == null || !info.optBoolean("audio")) {
                    active = false
                    sendTo(o, JSONObject().put("t", "audio_off").put("why", friendly(info?.optString("errors").orEmpty())))
                    return@launch
                }
                val canInject = !info.isNull("inject")
                val canCapture = !info.isNull("capture")
                sendTo(
                    o, JSONObject().put("t", "audio_on")
                        .put("listen", canCapture).put("speak", canInject)
                        .put("method", "${info.optString("capture")}/${info.optString("inject")}"),
                )
            } catch (t: Throwable) {
                active = false
                sendTo(o, JSONObject().put("t", "audio_off").put("why", "No call audio: ${(t.message ?: "helper error").take(100)}"))
            }
        }
    }

    private fun friendly(errors: String): String {
        lastReport = "Weby ${dev.anasrizwan.weby.BuildConfig.VERSION_NAME} audio report\n" +
            "Phone: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})\n" +
            "Helper: ${bridge.hello}\nErrors: ${errors.ifEmpty { "(none reported)" }}"
        val sdk = android.os.Build.VERSION.SDK_INT
        val head = when {
            "Cannot create AudioRecord" in errors || "not initialized" in errors ->
                "The SIM phone's system refused to share the call's voice (Android $sdk). Some phones, often Xiaomi/Redmi on Android 11-12, block this."
            "no telephony" in errors -> "The SIM phone has no route for your voice into the call (Android $sdk)."
            errors.isEmpty() -> "This phone does not allow call-audio access."
            else -> "The SIM phone could not open call audio (Android $sdk)."
        }
        return if (errors.isEmpty()) head else "$head\n\nDetails: $errors"
    }

    private fun stop(why: String) {
        val o = owner
        if (active) { active = false; scope.launch(Dispatchers.IO) { bridge.stopAudio() } }
        if (o != null) sendTo(o, JSONObject().put("t", "audio_off").put("why", why))
        owner = null
    }

    fun onUplink(peerId: String, b64: String) {
        if (!active || peerId != owner) return
        bridge.sendUp(Base64.decode(b64, Base64.NO_WRAP))
    }

    fun peerLeft(peerId: String) {
        if (peerId == owner) { if (active) { active = false; scope.launch(Dispatchers.IO) { bridge.stopAudio() } }; owner = null }
    }

    /** Details of the last failed call-audio attempt, for the Copy report button. */
    @Volatile var lastReport: String = ""

    /** Settings test: starts the helper and reports what this phone allows, without a call. */
    fun selfTest(): String = try {
        if (!Adb.supported) "Needs Android 11 or newer."
        else if (!Prefs.adbPaired) "Pair Wireless debugging first."
        else if (!ensureHelper()) "The helper did not start. Check that Wi-Fi is on" + (if (auto()) "." else " and Wireless debugging is on.")
        else {
            val h = bridge.hello
            val sdk = h?.optInt("sdk") ?: 0
            when {
                sdk < 30 -> "Call audio needs Android 11 or newer."
                h?.has("interceptable") == true && !h.isNull("interceptable") && !h.optBoolean("interceptable") && sdk >= 33 ->
                    "Helper runs, but this phone's firmware does not allow call interception. Calls will keep their voice on this phone."
                else -> "Helper runs. Call audio will be tried on the next call (${h?.optString("capture")} / ${h?.optString("inject")})."
            }
        }
    } catch (t: Throwable) {
        "Test failed: ${(t.message ?: t.javaClass.simpleName).take(100)}"
    }.also { lastReport = "Weby audio self-test\nPhone: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}\nResult: $it\nHelper: ${bridge.hello}"; setStatus(it); if (callState == "idle") debugOff() }
}
