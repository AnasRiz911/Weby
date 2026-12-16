package dev.anasrizwan.weby.audio

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.net.RemoteClient
import dev.anasrizwan.weby.service.LinkService
import org.json.JSONObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Remote side of call audio: plays the caller's voice from this device's speaker and sends this device's microphone
 * to the SIM phone, which injects it into the call.
 */
@SuppressLint("MissingPermission")
object RemoteAudio {
    private const val RATE = 16_000
    private const val FRAME = 320

    private val incoming = LinkedBlockingQueue<ByteArray>()
    @Volatile private var running = false
    private var track: AudioTrack? = null
    private var rec: AudioRecord? = null
    private var playThread: Thread? = null
    private var micThread: Thread? = null
    private var prevMode = AudioManager.MODE_NORMAL
    private var prevSpeaker = false
    private var lastLevelAt = 0L

    private fun level(pcm: ShortArray, n: Int): Float {
        if (n <= 0) return 0f
        var sum = 0.0
        for (i in 0 until n) { val v = pcm[i].toDouble(); sum += v * v }
        val rms = Math.sqrt(sum / n) / 32768.0
        return (Math.sqrt(rms) * 1.6).toFloat().coerceIn(0f, 1f)   // a gentle curve so speech moves the bar
    }

    fun start(ctx: Context, listen: Boolean, speak: Boolean) {
        if (running) return
        running = true
        LinkService.micOn(ctx)
        val am = ctx.getSystemService(AudioManager::class.java)
        prevMode = am.mode
        prevSpeaker = am.isSpeakerphoneOn
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        am.isSpeakerphoneOn = LinkState.audioSpeaker.value
        incoming.clear()
        LinkState.audioLive.value = true
        LinkState.audioNote.value = ""

        if (listen) {
            val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(min, FRAME * 2 * 6)).setTransferMode(AudioTrack.MODE_STREAM).build()
            track = t
            t.play()
            playThread = Thread({
                val silence = ByteArray(FRAME * 2)
                try {
                    // Small cushion against network jitter before playing.
                    while (running && incoming.size < 3) Thread.sleep(10)
                    while (running) {
                        val f = incoming.poll(40, TimeUnit.MILLISECONDS) ?: silence
                        t.write(f, 0, f.size)
                        val now = System.currentTimeMillis()
                        if (now - lastLevelAt > 80) {
                            lastLevelAt = now
                            val sh = ShortArray(f.size / 2) { i -> ((f[i * 2 + 1].toInt() shl 8) or (f[i * 2].toInt() and 0xff)).toShort() }
                            LinkState.audioInLevel.value = level(sh, sh.size)
                        }
                    }
                } catch (_: Exception) {
                }
            }, "weby-play").apply { isDaemon = true; start() }
        }

        val granted = ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (speak) {
            if (!granted) {
                LinkState.audioNote.value = "Allow the microphone for Weby so the caller can hear you."
            } else {
                val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val r = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(min, FRAME * 2 * 4))
                if (r.state != AudioRecord.STATE_INITIALIZED) {
                    r.release(); LinkState.audioNote.value = "The microphone is busy."
                } else {
                    rec = r
                    r.startRecording()
                    micThread = Thread({
                        val buf = ShortArray(FRAME)
                        val bytes = ByteArray(FRAME * 2)
                        try {
                            while (running) {
                                val n = r.read(buf, 0, FRAME, AudioRecord.READ_BLOCKING)
                                if (n <= 0) continue
                                if (LinkState.audioMuted.value) java.util.Arrays.fill(buf, 0, n, 0)
                                LinkState.audioOutLevel.value = level(buf, n)
                                for (i in 0 until n) { bytes[i * 2] = buf[i].toByte(); bytes[i * 2 + 1] = (buf[i].toInt() shr 8).toByte() }
                                RemoteClient.current?.send(
                                    JSONObject().put("t", "au").put("d", Base64.encodeToString(bytes, 0, n * 2, Base64.NO_WRAP)),
                                )
                            }
                        } catch (_: Exception) {
                        }
                    }, "weby-mic").apply { isDaemon = true; start() }
                }
            }
        }
    }

    fun play(b64: String) {
        if (!running) return
        while (incoming.size > 10) incoming.poll()   // keep latency bounded
        incoming.offer(Base64.decode(b64, Base64.NO_WRAP))
    }

    fun setSpeaker(ctx: Context, on: Boolean) {
        LinkState.audioSpeaker.value = on
        if (running) ctx.getSystemService(AudioManager::class.java).isSpeakerphoneOn = on
    }

    fun stop(ctx: Context, note: String = "") {
        if (!running) { if (note.isNotEmpty()) LinkState.audioNote.value = note; return }
        running = false
        playThread?.let { runCatching { it.join(200) } }
        micThread?.let { runCatching { it.join(200) } }
        runCatching { track?.stop() }; runCatching { track?.release() }; track = null
        runCatching { rec?.stop() }; runCatching { rec?.release() }; rec = null
        val am = ctx.getSystemService(AudioManager::class.java)
        am.isSpeakerphoneOn = prevSpeaker
        am.mode = prevMode
        LinkState.audioLive.value = false
        LinkState.audioInLevel.value = 0f
        LinkState.audioOutLevel.value = 0f
        LinkState.audioNote.value = note
    }
}
