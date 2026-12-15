package dev.anasrizwan.weby.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dev.anasrizwan.weby.core.DiscoveredHost
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Finds SIM hosts on the local network with mDNS/DNS-SD. Reference-counted so several screens can share it. */
object Discovery {
    private const val TYPE = "_weby._tcp."
    private var refs = 0
    private var manager: NsdManager? = null
    private var listener: NsdManager.DiscoveryListener? = null
    private var worker: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<NsdServiceInfo>(Channel.UNLIMITED)
    private val retried = mutableSetOf<String>()

    @Synchronized
    fun start(ctx: Context) {
        refs++
        if (listener != null) return
        begin(ctx)
    }

    /** Forget what was found and search the network again. */
    @Synchronized
    fun rescan(ctx: Context) {
        try { listener?.let { manager?.stopServiceDiscovery(it) } } catch (_: Exception) {}
        listener = null
        worker?.cancel()
        worker = null
        LinkState.discovered.value = emptyMap()
        retried.clear()
        begin(ctx)
    }

    private fun begin(ctx: Context) {
        val m = ctx.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
        manager = m
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                if (info.serviceType.contains("_weby._tcp")) queue.trySend(info)
            }
            override fun onServiceLost(info: NsdServiceInfo) {
                LinkState.discovered.update { map -> map.filterValues { it.serviceName != info.serviceName } }
            }
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                synchronized(this@Discovery) { listener = null }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        listener = l
        try {
            m.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, l)
        } catch (_: Exception) {
            listener = null
            return
        }
        worker = scope.launch { for (info in queue) resolve(m, info) }
    }

    @Synchronized
    fun stop() {
        refs = (refs - 1).coerceAtLeast(0)
        if (refs > 0) return
        try { listener?.let { manager?.stopServiceDiscovery(it) } } catch (_: Exception) {}
        listener = null
        worker?.cancel()
        worker = null
        LinkState.discovered.value = emptyMap()
    }

    @Suppress("DEPRECATION") // resolveService still works on every supported version
    private suspend fun resolve(m: NsdManager, info: NsdServiceInfo) {
        val resolved = withTimeoutOrNull(5000) {
            suspendCancellableCoroutine<NsdServiceInfo?> { cont ->
                try {
                    m.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(i: NsdServiceInfo, errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                        override fun onServiceResolved(i: NsdServiceInfo) {
                            if (cont.isActive) cont.resume(i)
                        }
                    })
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        if (resolved == null) {
            // Android only resolves one service at a time; try once more shortly.
            if (retried.add(info.serviceName)) {
                delay(800)
                queue.trySend(info)
            }
            return
        }
        val id = resolved.attributes["id"]?.let { String(it) } ?: return
        val name = resolved.attributes["name"]?.let { String(it) } ?: resolved.serviceName
        val ip = resolved.host?.hostAddress ?: return
        if (id == Prefs.deviceId) return
        LinkState.discovered.update { it + (id to DiscoveredHost(id, name, ip, resolved.port, resolved.serviceName)) }
    }
}
