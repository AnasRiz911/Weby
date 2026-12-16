// Adapted from Tether (https://github.com/amirwmr/tether), MIT License, Copyright (c) 2026 The Tether authors.
package dev.anasrizwan.weby.audio

import android.content.Context
import dev.anasrizwan.weby.adb.Adb
import dev.anasrizwan.weby.helper.AudioHelper
import dev.anasrizwan.weby.helper.HelperAuth
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom

/**
 * App side of the shell-helper link. The helper (uid 2000, started over this phone's own Wireless debugging)
 * listens on 127.0.0.1:<port>; both sides prove they know a random per-launch token before any audio flows.
 */
class HelperBridge(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("helper", Context.MODE_PRIVATE)

    @Volatile private var port = prefs.getInt("port", 0)
    @Volatile private var token = prefs.getString("token", "") ?: ""
    @Volatile private var sock: Socket? = null
    @Volatile private var out: DataOutputStream? = null

    @Volatile var hello: JSONObject? = null; private set
    @Volatile var lastInfo: JSONObject? = null; private set

    /** Receives each 20 ms frame of the call's far-end voice (16 kHz mono PCM, little endian). */
    @Volatile var onDown: ((ByteArray) -> Unit)? = null
    @Volatile var onClosed: (() -> Unit)? = null

    val connected: Boolean get() = sock?.isClosed == false && out != null

    private fun newCredentials() {
        port = 47000 + SecureRandom().nextInt(2000)
        token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        prefs.edit().putInt("port", port).putString("token", token).apply()
    }

    /** Connects to a running helper, launching it through adb first when needed. */
    @Synchronized
    fun ensureRunning(): Boolean {
        if (connected) return true
        if (port > 0 && token.isNotEmpty() && tryConnect()) return true
        newCredentials()
        val adb = Adb.get(ctx)
        adb.shell(launchCommand())
        repeat(8) {
            if (tryConnect()) return true
            Thread.sleep(400)
        }
        return false
    }

    private fun launchCommand(): String {
        val apk = ctx.applicationInfo.sourceDir
        // The class name is spelled through a variable so pkill never matches this launching shell itself.
        return "pkill -f 'dev[.]anasrizwan[.]weby[.]helper[.]AudioHelper serve' 2>/dev/null; sleep 0.3; " +
            "(M=AudioHelper; setsid sh -c \"CLASSPATH=$apk exec app_process / dev.anasrizwan.weby.helper.\$M serve $port $token\" " +
            "</dev/null >/data/local/tmp/weby-helper.log 2>&1 &); sleep 1; echo launched"
    }

    private fun tryConnect(): Boolean {
        val s = Socket()
        try {
            s.connect(InetSocketAddress("127.0.0.1", port), 800)
            s.tcpNoDelay = true
            s.soTimeout = 3000
            val input = DataInputStream(s.getInputStream().buffered())
            val o = DataOutputStream(s.getOutputStream().buffered())
            val ours = ByteArray(16).also { SecureRandom().nextBytes(it) }
            if (!HelperAuth.appAuthenticate(input, o, token, ours)) { s.close(); return false }
            val type = input.readUnsignedByte()
            val len = input.readInt()
            if (type != AudioHelper.F.HELLO || len !in 0..65536) { s.close(); return false }
            hello = JSONObject(String(ByteArray(len).also { input.readFully(it) }))
            s.soTimeout = 0
            sock = s
            out = o
            Thread({ readLoop(s, input) }, "helper-read").apply { isDaemon = true; start() }
            return true
        } catch (_: Exception) {
            runCatching { s.close() }
            return false
        }
    }

    private fun readLoop(s: Socket, input: DataInputStream) {
        try {
            while (true) {
                val type = input.readUnsignedByte()
                val len = input.readInt()
                if (len < 0 || len > 1 shl 20) break
                val body = ByteArray(len).also { input.readFully(it) }
                when (type) {
                    AudioHelper.F.DOWN -> onDown?.invoke(body)
                    AudioHelper.F.INFO -> lastInfo = JSONObject(String(body))
                }
            }
        } catch (_: Exception) {
        } finally {
            if (sock === s) { sock = null; out = null; onClosed?.invoke() }
            runCatching { s.close() }
        }
    }

    private fun send(type: Int, payload: ByteArray = ByteArray(0)): Boolean {
        val o = out ?: return false
        return try {
            synchronized(o) { o.writeByte(type); o.writeInt(payload.size); o.write(payload); o.flush() }
            true
        } catch (_: Exception) {
            runCatching { sock?.close() }
            false
        }
    }

    fun startAudio(muteMic: Boolean) {
        lastInfo = null
        send(AudioHelper.F.MUTE, byteArrayOf(if (muteMic) 1 else 0))
        send(AudioHelper.F.START)
    }

    fun stopAudio() { send(AudioHelper.F.STOP) }
    fun quit() { send(AudioHelper.F.QUIT) }
    fun sendUp(pcm: ByteArray) { send(AudioHelper.F.UP, pcm) }

    /** Waits for the helper to say what it opened (capture/inject method, or why it could not). */
    fun awaitInfo(timeoutMs: Long): JSONObject? {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            lastInfo?.let { return it }
            Thread.sleep(50)
        }
        return lastInfo
    }
}
