package dev.anasrizwan.weby.core

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import org.json.JSONObject

/** A snapshot of one device's battery and connections, shared between the SIM phone and your other devices. */
data class DeviceStatus(
    val name: String = "",
    val battery: Int = -1,
    val charging: Boolean = false,
    val plug: String = "",
    val wifiOn: Boolean = false,
    val wifiConnected: Boolean = false,
    val wifiLevel: Int = -1,
    val cellType: String = "",
    val cellLevel: Int = -1,
    val operator: String = "",
    val noSim: Boolean = false,
    val roaming: Boolean = false,
    val dataOn: Boolean = true,
    val btOn: Boolean = false,
    val btAudio: Boolean = false,
    val airplane: Boolean = false,
    val powerSave: Boolean = false,
    val at: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("bat", battery).put("chg", charging).put("plug", plug)
        .put("wifi", wifiOn).put("wifiC", wifiConnected).put("wifiL", wifiLevel)
        .put("cell", cellType).put("cellL", cellLevel).put("op", operator).put("nosim", noSim)
        .put("roam", roaming).put("data", dataOn).put("bt", btOn).put("btA", btAudio)
        .put("air", airplane).put("ps", powerSave).put("at", at)

    companion object {
        fun fromJson(o: JSONObject) = DeviceStatus(
            name = o.optString("name"), battery = o.optInt("bat", -1), charging = o.optBoolean("chg"), plug = o.optString("plug"),
            wifiOn = o.optBoolean("wifi"), wifiConnected = o.optBoolean("wifiC"), wifiLevel = o.optInt("wifiL", -1),
            cellType = o.optString("cell"), cellLevel = o.optInt("cellL", -1), operator = o.optString("op"),
            noSim = o.optBoolean("nosim"), roaming = o.optBoolean("roam"), dataOn = o.optBoolean("data", true),
            btOn = o.optBoolean("bt"), btAudio = o.optBoolean("btA"), airplane = o.optBoolean("air"),
            powerSave = o.optBoolean("ps"), at = o.optLong("at", System.currentTimeMillis()),
        )

        /** Reads this device's state now. Every part is best effort: a missing permission just leaves that part blank. */
        @Suppress("DEPRECATION")
        fun read(ctx: Context): DeviceStatus {
            var battery = -1; var charging = false; var plug = ""
            runCatching {
                val i: Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                if (i != null) {
                    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    if (level >= 0 && scale > 0) battery = level * 100 / scale
                    val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
                    plug = when (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
                        BatteryManager.BATTERY_PLUGGED_AC -> "AC"
                        BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
                        else -> ""
                    }
                }
            }
            var wifiOn = false; var wifiC = false; var wifiL = -1
            runCatching {
                val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                wifiOn = wm.isWifiEnabled
                val cm = ctx.getSystemService(ConnectivityManager::class.java)
                wifiC = cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
                if (wifiC) {
                    val rssi = wm.connectionInfo?.rssi ?: -127
                    wifiL = if (Build.VERSION.SDK_INT >= 30) wm.calculateSignalLevel(rssi) else WifiManager.calculateSignalLevel(rssi, 5)
                    wifiL = wifiL.coerceIn(0, 4)
                }
            }
            var cellType = ""; var cellL = -1; var op = ""; var noSim = false; var roam = false; var data = true
            runCatching {
                val tm = ctx.getSystemService(TelephonyManager::class.java)
                noSim = tm.simState == TelephonyManager.SIM_STATE_ABSENT
                op = tm.networkOperatorName.orEmpty()
                roam = tm.isNetworkRoaming
                val phone = ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                if (phone) {
                    data = tm.isDataEnabled
                    cellType = when (tm.dataNetworkType) {
                        TelephonyManager.NETWORK_TYPE_NR -> "5G"
                        TelephonyManager.NETWORK_TYPE_LTE -> "4G"
                        TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA,
                        TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_EVDO_0,
                        TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_EVDO_B -> "3G"
                        TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_CDMA,
                        TelephonyManager.NETWORK_TYPE_1xRTT -> "2G"
                        else -> ""
                    }
                    if (Build.VERSION.SDK_INT >= 28) cellL = tm.signalStrength?.level ?: -1
                }
            }
            var btOn = false; var btA = false
            runCatching {
                val granted = Build.VERSION.SDK_INT < 31 ||
                    ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                val ad: BluetoothAdapter? = ctx.getSystemService(BluetoothManager::class.java)?.adapter
                if (ad != null && granted) {
                    btOn = ad.isEnabled
                    if (btOn) btA = ad.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED ||
                        ad.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED
                }
            }
            val air = runCatching { Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 }.getOrDefault(false)
            val ps = runCatching { ctx.getSystemService(PowerManager::class.java).isPowerSaveMode }.getOrDefault(false)
            return DeviceStatus(
                Prefs.deviceName, battery, charging, plug, wifiOn, wifiC, wifiL, cellType, cellL, op, noSim, roam, data, btOn, btA, air, ps,
            )
        }
    }
}
