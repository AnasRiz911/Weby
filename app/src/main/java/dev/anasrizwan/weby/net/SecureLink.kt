package dev.anasrizwan.weby.net

import android.bluetooth.BluetoothSocket
import dev.anasrizwan.weby.core.Crypto
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket

/**
 * Length-prefixed frames over TCP.
 *
 * Handshake frames are either plain JSON (challenges, errors) or sealed with a handshake key.
 * After authentication every frame is AES-256-GCM sealed with the session key and carries a strictly
 * increasing sequence number ("q"), so captured frames cannot be replayed into a live session.
 */
class SecureLink private constructor(
    inStream: InputStream,
    outStream: OutputStream,
    private val closer: Closeable,
    /** IP address of the other side on Wi-Fi links; null on Bluetooth links. */
    val remoteAddress: String?,
) : Closeable {
    constructor(socket: Socket) : this(socket.getInputStream(), socket.getOutputStream(), socket, socket.inetAddress?.hostAddress)
    constructor(bt: BluetoothSocket) : this(bt.inputStream, bt.outputStream, bt, null)

    private val input = DataInputStream(BufferedInputStream(inStream))
    private val output = DataOutputStream(BufferedOutputStream(outStream))

    /** True once the peer has proven it holds the pairing key. */
    @Volatile var authenticated = false

    @Volatile var key: ByteArray? = null
    private var sendSeq = 0L
    private var recvSeq = 0L

    fun resetSeq() {
        sendSeq = 0
        recvSeq = 0
    }

    @Synchronized
    private fun write(bytes: ByteArray) {
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    private fun read(): ByteArray {
        val n = input.readInt()
        if (n < 1 || n > MAX_FRAME) throw IOException("bad frame size")
        val buf = ByteArray(n)
        input.readFully(buf)
        return buf
    }

    // ---- handshake ----
    fun sendJson(o: JSONObject) = write(o.toString().toByteArray(Charsets.UTF_8))
    fun receiveRaw(): ByteArray = read()
    fun receiveJson(): JSONObject = JSONObject(String(read(), Charsets.UTF_8))
    fun sendSealed(k: ByteArray, o: JSONObject) = write(Crypto.seal(k, o.toString().toByteArray(Charsets.UTF_8)))
    fun receiveSealed(k: ByteArray): JSONObject = JSONObject(String(Crypto.open(k, read()), Charsets.UTF_8))

    // ---- authenticated session ----
    @Synchronized
    fun sendSecure(o: JSONObject) {
        o.put("q", ++sendSeq)
        write(Crypto.seal(requireNotNull(key), o.toString().toByteArray(Charsets.UTF_8)))
    }

    fun receiveSecure(): JSONObject {
        val o = receiveSealed(requireNotNull(key))
        val q = o.getLong("q")
        if (q <= recvSeq) throw IOException("replayed frame")
        recvSeq = q
        return o
    }

    override fun close() {
        try { closer.close() } catch (_: Exception) {}
    }

    companion object {
        private const val MAX_FRAME = 1 shl 20
    }
}
