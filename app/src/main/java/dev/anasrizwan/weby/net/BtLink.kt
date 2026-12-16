package dev.anasrizwan.weby.net

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.IOException
import java.util.UUID

/**
 * Bluetooth (RFCOMM) transport between your own devices. It carries exactly the same encrypted protocol as the
 * Wi-Fi link, so a pairing made over either transport works over both. The two phones must first be paired in
 * Android's Bluetooth settings so the remote knows the SIM phone's Bluetooth address.
 */
object BtLink {
    val SERVICE_UUID: UUID = UUID.fromString("7c2b3f10-5a41-4d6e-9b0a-3e1f2d8c9a77")

    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun adapter(ctx: Context): BluetoothAdapter? =
        ctx.getSystemService(BluetoothManager::class.java)?.adapter

    /** Name and address of every Bluetooth device already paired with this phone. */
    @SuppressLint("MissingPermission")
    fun bonded(ctx: Context): List<Pair<String, String>> {
        if (!hasPermission(ctx)) return emptyList()
        return try {
            adapter(ctx)?.bondedDevices.orEmpty()
                .map { (it.name ?: it.address) to it.address }
                .sortedBy { it.first.lowercase() }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(ctx: Context, address: String): SecureLink {
        val a = adapter(ctx) ?: throw IOException("Bluetooth is not available")
        if (!a.isEnabled) throw IOException("Bluetooth is off")
        val socket = a.getRemoteDevice(address).createInsecureRfcommSocketToServiceRecord(SERVICE_UUID)
        try {
            socket.connect()
        } catch (e: IOException) {
            try { socket.close() } catch (_: Exception) {}
            throw e
        }
        return SecureLink(socket)
    }
}
