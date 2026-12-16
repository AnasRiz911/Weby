package dev.anasrizwan.weby.core

import java.util.concurrent.atomic.AtomicInteger

/** What this device does. HOST holds the SIM; REMOTE borrows it. */
enum class Role { NONE, HOST, REMOTE }

enum class RemoteStatus { OFF, UNPAIRED, SEARCHING, CONNECTING, CONNECTED }

/** A paired device. [key] is the long-term session key shared with that device (stored sealed by the Android Keystore). */
class Peer(val id: String, val name: String, val key: ByteArray, val ip: String? = null, val bt: String? = null)

data class SimInfo(val index: Int, val label: String)

/** state is one of: idle, ringing, dialing, active */
data class CallInfo(val state: String = "idle", val number: String? = null)

data class Msg(
    val id: String,
    val address: String,
    val body: String,
    val ts: Long,
    val incoming: Boolean,
    val otp: String? = null,
)

data class DiscoveredHost(
    val id: String,
    val name: String,
    val ip: String,
    val port: Int,
    val serviceName: String,
)

/** Active pairing window on a host. */
class PairingInfo(val code: String, val expiresAt: Long) {
    val failures = AtomicInteger(0)
}
