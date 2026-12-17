// Call-audio approach adapted from Tether (https://github.com/amirwmr/tether), MIT License,
// Copyright (c) 2026 The Tether authors. See NOTICE.md.
package dev.anasrizwan.weby.helper

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Shell-side call-audio helper. It runs under `app_process` as the shell user (started by Weby over the phone's own
 * Wireless debugging), where Android lets it read the call's voice and inject another voice into it:
 *  - Android 14+/13: the call-audio interception API (`getCallDownlinkExtractionAudioRecord`, `getCallUplinkInjectionAudioTrack`);
 *  - Android 11-12: capture of the voice call, injection through the Telephony Tx route.
 * It listens on 127.0.0.1 only and every connection must prove it knows the one-time token (HelperAuth).
 * Audio is 16 kHz mono 16-bit little-endian PCM in 20 ms frames.
 */
@SuppressLint("MissingPermission", "PrivateApi", "DiscouragedPrivateApi", "WrongConstant")
object AudioHelper {
    const val RATE = 16_000
    const val FRAME_SAMPLES = 320
    const val VERSION = 1

    object F {
        const val HELLO = 1; const val START = 2; const val STOP = 3; const val DOWN = 4; const val UP = 5
        const val INFO = 6; const val MUTE = 7; const val QUIT = 8
        const val AUTH = 10; const val CHALLENGE = 12; const val PROOF = 14
        const val PING = 20
    }

    private lateinit var token: String
    private var port = 0

    private val am get() = ShellEnv.audioManager

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            ShellEnv.init()
            when (args.firstOrNull() ?: "serve") {
                "probe" -> println(probe().toString(2))
                else -> {
                    port = args[1].toInt()
                    token = args[2]
                    serve()
                }
            }
        } catch (t: Throwable) {
            ShellEnv.log("fatal: $t")
            exitProcess(1)
        }
    }

    // ------------------------------------------------------------------ server

    private val lock = Any()
    @Volatile private var current: Socket? = null
    @Volatile private var out: DataOutputStream? = null

    private fun serve() {
        val ss = ServerSocket().apply {
            reuseAddress = true
            bind(java.net.InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 4)
        }
        ShellEnv.log("listening on 127.0.0.1:$port")
        while (true) {
            val s = ss.accept()
            Thread({
                var quit = false
                try {
                    s.tcpNoDelay = true
                    quit = session(s)
                } catch (e: Exception) {
                    ShellEnv.log("session ended: $e")
                } finally {
                    synchronized(lock) { if (current === s) { stopAudio(); current = null; out = null } }
                    runCatching { s.close() }
                }
                if (quit) exitProcess(0)
            }, "session").start()
        }
    }

    private fun session(s: Socket): Boolean {
        val input = DataInputStream(s.getInputStream().buffered())
        val o = DataOutputStream(s.getOutputStream().buffered())
        s.soTimeout = 3000
        val ours = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val proof = HelperAuth.helperVerify(input, o, token, ours) ?: run { ShellEnv.log("bad proof"); return false }
        HelperAuth.writeProof(o, proof)
        s.soTimeout = 0
        synchronized(lock) {
            current?.let { old -> if (old !== s) runCatching { old.close() } }
            current = s
            stopAudio()
            out = o
        }
        send(F.HELLO, probe())
        while (true) {
            val type = input.readUnsignedByte()
            val len = input.readInt()
            if (len < 0 || len > 1 shl 16) return false
            val body = ByteArray(len).also { input.readFully(it) }
            when (type) {
                F.START -> synchronized(lock) { startAudio() }
                F.STOP -> synchronized(lock) { stopAudio() }
                F.UP -> uplink(body)
                F.MUTE -> setMicMute(body.firstOrNull()?.toInt() == 1)
                F.PING -> send(F.PING, JSONObject())
                F.QUIT -> return true
            }
        }
    }

    private fun send(type: Int, json: JSONObject) = sendRaw(type, json.toString().toByteArray())

    private fun sendRaw(type: Int, payload: ByteArray) {
        val o = out ?: return
        synchronized(o) {
            o.writeByte(type); o.writeInt(payload.size); o.write(payload); o.flush()
        }
    }

    // ------------------------------------------------------------------ audio state

    @Volatile private var running = false
    private var capture: Capture? = null
    private var inject: Inject? = null
    private var captureThread: Thread? = null
    private var injectThread: Thread? = null
    private val upQueue = LinkedBlockingQueue<ShortArray>()
    private var savedVoiceVolume = -1
    private var micMutedByUs = false

    private interface Capture { fun read(buf: ShortArray): Int; fun stop(); val name: String }
    private interface Inject { fun write(buf: ShortArray, n: Int); fun stop(); val name: String }

    private fun captureMethods(): List<String> = when {
        Build.VERSION.SDK_INT >= 33 -> listOf("intercept", "voice_downlink", "telephony_rx", "voice_call")
        Build.VERSION.SDK_INT >= 30 -> listOf("voice_downlink", "voice_call", "telephony_rx")
        else -> emptyList()
    }

    private fun injectMethods(): List<String> = when {
        Build.VERSION.SDK_INT >= 33 -> listOf("intercept", "telephony_tx")
        Build.VERSION.SDK_INT >= 30 -> listOf("telephony_tx")
        else -> emptyList()
    }

    fun probe(): JSONObject {
        val o = JSONObject().put("sdk", Build.VERSION.SDK_INT).put("version", VERSION)
            .put("uid", android.os.Process.myUid())
            .put("capture", captureMethods().joinToString(",")).put("inject", injectMethods().joinToString(","))
        o.put("interceptable", try {
            AudioManager::class.java.getMethod("isPstnCallAudioInterceptable").invoke(am) as Boolean
        } catch (t: Throwable) { JSONObject.NULL })
        return o
    }

    private fun startAudio() {
        stopAudio()
        // The call's audio devices appear a moment after the call connects, so try for a few seconds.
        var errors = ArrayList<String>()
        var cap: Capture? = null
        var inj: Inject? = null
        for (attempt in 0 until 8) {
            errors = ArrayList()
            if (cap == null) for (m in captureMethods()) {
                try { cap = openCapture(m); break } catch (t: Throwable) { errors += "capture $m: ${describe(t)}" }
            }
            if (inj == null) for (m in injectMethods()) {
                try { inj = openInject(m); break } catch (t: Throwable) { errors += "inject $m: ${describe(t)}" }
            }
            if (cap != null && inj != null) break
            try { Thread.sleep(400) } catch (_: InterruptedException) { break }
        }
        if (cap == null && inj == null) {
            send(F.INFO, JSONObject().put("audio", false).put("errors", errors.joinToString("; ")))
            return
        }
        capture = cap; inject = inj; running = true
        // The SIM phone's own earpiece is turned down for the bridged call and restored afterwards.
        runCatching {
            savedVoiceVolume = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
            am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, am.getStreamMinVolume(AudioManager.STREAM_VOICE_CALL), 0)
        }
        if (cap != null) {
            captureThread = Thread({
                val buf = ShortArray(FRAME_SAMPLES)
                try {
                    while (running) {
                        val n = cap.read(buf)
                        if (n <= 0) { if (n < 0) break else continue }
                        val b = ByteArray(n * 2)
                        for (i in 0 until n) { b[i * 2] = buf[i].toByte(); b[i * 2 + 1] = (buf[i].toInt() shr 8).toByte() }
                        sendRaw(F.DOWN, b)
                    }
                } catch (t: Throwable) {
                    ShellEnv.log("capture ended: $t")
                }
            }, "capture").apply { isDaemon = true; start() }
        }
        if (inj != null) {
            upQueue.clear()
            injectThread = Thread({
                try {
                    while (running) {
                        val f = upQueue.poll(100, TimeUnit.MILLISECONDS) ?: continue
                        inj.write(f, f.size)
                    }
                } catch (t: Throwable) {
                    ShellEnv.log("inject ended: $t")
                }
            }, "inject").apply { isDaemon = true; start() }
        }
        send(
            F.INFO, JSONObject().put("audio", true).put("capture", cap?.name ?: JSONObject.NULL)
                .put("inject", inj?.name ?: JSONObject.NULL).put("errors", errors.joinToString("; "))
        )
    }

    private fun stopAudio() {
        running = false
        captureThread?.let { runCatching { it.join(300) } }
        injectThread?.let { runCatching { it.join(300) } }
        captureThread = null; injectThread = null
        capture?.stop(); capture = null
        inject?.stop(); inject = null
        upQueue.clear()
        if (savedVoiceVolume >= 0) {
            runCatching { am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, savedVoiceVolume, 0) }
            savedVoiceVolume = -1
        }
        if (micMutedByUs) { setMicMute(false) }
    }

    private fun uplink(b: ByteArray) {
        if (!running || inject == null) return
        val n = b.size / 2
        val s = ShortArray(n) { i -> ((b[i * 2 + 1].toInt() shl 8) or (b[i * 2].toInt() and 0xff)).toShort() }
        while (upQueue.size > 8) upQueue.poll()   // keep latency bounded: drop the oldest
        upQueue.offer(s)
    }

    private fun setMicMute(mute: Boolean) {
        runCatching { am.isMicrophoneMute = mute; micMutedByUs = mute }
    }

    private fun describe(t: Throwable): String {
        val c = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
        return (c.message ?: c.javaClass.simpleName).take(120)
    }

    // ------------------------------------------------------------------ capture / inject

    private fun inFormat() = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()

    private fun outFormat() = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()

    private fun buildRecord(source: Int): AudioRecord {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val b = AudioRecord.Builder().setAudioSource(source).setAudioFormat(inFormat())
            .setBufferSizeInBytes(maxOf(min, FRAME_SAMPLES * 2 * 4))
        // Without the shell context Android 12+ cannot attribute the recording and refuses it ("Cannot create AudioRecord").
        if (Build.VERSION.SDK_INT >= 31) b.setContext(ShellEnv.context)
        return b.build()
    }

    private fun openCapture(method: String): Capture {
        val rec: AudioRecord = when (method) {
            "intercept" -> AudioManager::class.java.getMethod("getCallDownlinkExtractionAudioRecord", AudioFormat::class.java)
                .invoke(am, inFormat()) as AudioRecord
            "voice_downlink" -> buildRecord(MediaRecorder.AudioSource.VOICE_DOWNLINK)
            "voice_call" -> buildRecord(MediaRecorder.AudioSource.VOICE_CALL)
            "telephony_rx" -> buildRecord(MediaRecorder.AudioSource.DEFAULT).also { r ->
                val dev = am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_TELEPHONY }
                    ?: run { r.release(); error("no telephony input device") }
                r.preferredDevice = dev
            }
            else -> error("unknown capture method $method")
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); error("AudioRecord not initialized") }
        rec.startRecording()
        if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) { rec.release(); error("startRecording failed") }
        return object : Capture {
            override val name = method
            override fun read(buf: ShortArray) = rec.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
            override fun stop() { runCatching { rec.stop() }; runCatching { rec.release() } }
        }
    }

    private fun telephonyDevice(): AudioDeviceInfo? =
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_TELEPHONY }

    private fun openInject(method: String): Inject {
        val track: AudioTrack = when (method) {
            "intercept" -> AudioManager::class.java.getMethod("getCallUplinkInjectionAudioTrack", AudioFormat::class.java)
                .invoke(am, outFormat()) as AudioTrack
            "telephony_tx" -> {
                val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(outFormat()).setBufferSizeInBytes(min).setTransferMode(AudioTrack.MODE_STREAM)
                    .build().also { t ->
                        val dev = telephonyDevice() ?: run { t.release(); error("no telephony output device") }
                        if (!t.setPreferredDevice(dev)) { t.release(); error("setPreferredDevice refused") }
                    }
            }
            else -> error("unknown inject method $method")
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) { track.release(); error("AudioTrack not initialized") }
        runCatching { track.bufferSizeInFrames = RATE * 80 / 1000 }
        track.play()
        if (method == "telephony_tx") {
            val type = track.routedDevice?.type ?: -1
            if (type >= 0 && type != AudioDeviceInfo.TYPE_TELEPHONY) {
                runCatching { track.stop() }; track.release()
                error("routed to device type $type, not to the call")
            }
        }
        return object : Inject {
            override val name = method
            override fun write(buf: ShortArray, n: Int) { track.write(buf, 0, n, AudioTrack.WRITE_BLOCKING) }
            override fun stop() { runCatching { track.stop() }; runCatching { track.release() } }
        }
    }
}
