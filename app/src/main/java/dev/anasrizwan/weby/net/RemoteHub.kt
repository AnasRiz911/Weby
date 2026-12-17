package dev.anasrizwan.weby.net

import android.content.Context
import dev.anasrizwan.weby.core.CallInfo
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.core.RemoteStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps one connection per paired SIM phone, so calls and messages from any of them arrive. One phone is "active":
 * it is the one the keypad, contacts, history and replies go through; a call on another phone brings that phone forward.
 */
object RemoteHub {
    private val clients = ConcurrentHashMap<String, RemoteClient>()
    private var job: Job? = null

    fun start(ctx: Context, scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                reconcile(ctx, scope)
                delay(2000)
            }
        }
    }

    private fun reconcile(ctx: Context, scope: CoroutineScope) {
        val peers = Prefs.peers()
        val ids = peers.map { it.id }.toSet()
        clients.keys.filter { it !in ids }.forEach { clients.remove(it)?.stop() }
        peers.forEach { p -> if (!clients.containsKey(p.id)) clients[p.id] = RemoteClient(ctx, scope, p.id).also { it.start() } }
        if (ids.isEmpty()) {
            LinkState.activePeerId.value = null
            LinkState.remoteStatus.value = RemoteStatus.UNPAIRED
            LinkState.call.value = CallInfo()
            LinkState.peerLive.value = emptyMap()
            return
        }
        val act = LinkState.activePeerId.value
        if (act == null || act !in ids) select(Prefs.activePeer?.takeIf { it in ids } ?: peers.first().id)
    }

    fun active(): RemoteClient? = LinkState.activePeerId.value?.let { clients[it] }
    fun client(id: String): RemoteClient? = clients[id]

    /** Makes [id] the phone calls, contacts, history and messages go through. */
    fun select(id: String) {
        if (LinkState.activePeerId.value == id && clients[id] != null) return
        LinkState.activePeerId.value = id
        Prefs.activePeer = id
        clients[id]?.let {
            it.publish()
            if (it.connected) it.requestSync()
        }
    }

    fun stop() {
        job?.cancel()
        clients.values.forEach { it.stop() }
        clients.clear()
        LinkState.activePeerId.value = null
        LinkState.peerLive.value = emptyMap()
        LinkState.remoteStatus.value = RemoteStatus.OFF
        LinkState.call.value = CallInfo()
    }
}
