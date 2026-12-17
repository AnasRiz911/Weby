package dev.anasrizwan.weby.core

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** App settings and paired devices. Pairing keys are sealed with the Android Keystore before being written. */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("weby", Context.MODE_PRIVATE)
        LinkState.role.value = role
        LinkState.deviceName.value = deviceName
        LinkState.peers.value = readPeers()
    }

    val deviceId: String
        get() = synchronized(this) {
            sp.getString("device_id", null) ?: UUID.randomUUID().toString().also {
                sp.edit().putString("device_id", it).apply()
            }
        }

    var deviceName: String
        get() = sp.getString("device_name", null)?.takeIf { it.isNotBlank() } ?: (Build.MODEL ?: "Android")
        set(v) {
            sp.edit().putString("device_name", v.trim().take(40)).apply()
            LinkState.deviceName.value = deviceName
        }

    var role: Role
        get() = runCatching { Role.valueOf(sp.getString("role", Role.NONE.name) ?: "NONE") }.getOrDefault(Role.NONE)
        set(v) {
            sp.edit().putString("role", v.name).apply()
            LinkState.role.value = v
        }

    /** Host only: lets the user pause sharing without uninstalling. */
    var sharingEnabled: Boolean
        get() = sp.getBoolean("sharing", true)
        set(v) = sp.edit().putBoolean("sharing", v).apply()

    /** Host only: Wireless debugging was paired, so call audio can be set up. */
    var adbPaired: Boolean
        get() = sp.getBoolean("adb_paired", false)
        set(v) = sp.edit().putBoolean("adb_paired", v).apply()

    /** Host only: Weby switches Wireless debugging on just for calls and off afterwards (banking apps). Needs WRITE_SECURE_SETTINGS. */
    var autoDebug: Boolean
        get() = sp.getBoolean("auto_debug", false)
        set(v) = sp.edit().putBoolean("auto_debug", v).apply()

    /** Host only: also mute the SIM phone's own microphone during a bridged call (some phones then lose the injected voice). */
    var audioMuteMic: Boolean
        get() = sp.getBoolean("audio_mute_mic", false)
        set(v) = sp.edit().putBoolean("audio_mute_mic", v).apply()

    var lastNotifiedUpdate: Int
        get() = sp.getInt("last_notified_update", 0)
        set(v) = sp.edit().putInt("last_notified_update", v).apply()

    // ---- peers ---------------------------------------------------------------------------------
    private fun readPeers(): List<Peer> {
        val arr = JSONArray(sp.getString("peers", "[]") ?: "[]")
        val out = mutableListOf<Peer>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            try {
                out += Peer(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    key = KeystoreBox.open(o.getString("key")),
                    ip = o.optString("ip").takeIf { it.isNotEmpty() },
                    bt = o.optString("bt").takeIf { it.isNotEmpty() },
                )
            } catch (_: Exception) {
                // Unreadable entry (e.g. keystore reset): skip it, the user can simply pair again.
            }
        }
        return out
    }

    private fun writePeers(list: List<Peer>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("name", it.name)
                    .put("key", KeystoreBox.seal(it.key)).put("ip", it.ip ?: "").put("bt", it.bt ?: "")
            )
        }
        sp.edit().putString("peers", arr.toString()).apply()
        LinkState.peers.value = list
    }

    var activePeer: String?
        get() = sp.getString("active_peer", null)
        set(v) = sp.edit().putString("active_peer", v).apply()

    @Synchronized fun peers(): List<Peer> = readPeers()
    @Synchronized fun savePeer(p: Peer) = writePeers(readPeers().filter { it.id != p.id } + p)
    @Synchronized fun removePeer(id: String) = writePeers(readPeers().filter { it.id != id })
    @Synchronized fun clearPeers() = writePeers(emptyList())
    @Synchronized fun updatePeerIp(id: String, ip: String) =
        writePeers(readPeers().map { if (it.id == id) Peer(it.id, it.name, it.key, ip, it.bt) else it })
    @Synchronized fun setPeerBt(id: String, bt: String?) =
        writePeers(readPeers().map { if (it.id == id) Peer(it.id, it.name, it.key, it.ip, bt) else it })

    fun newId(): String = UUID.randomUUID().toString()
}
