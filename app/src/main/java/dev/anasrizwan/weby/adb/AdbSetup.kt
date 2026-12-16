// Adapted from Tether (https://github.com/amirwmr/tether), MIT License, Copyright (c) 2026 The Tether authors.
package dev.anasrizwan.weby.adb

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import dev.anasrizwan.weby.R
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.service.Notifs

/**
 * One-time pairing with this phone's Wireless debugging, from a code typed in a notification (Settings closes when
 * you leave it, so the code field has to live outside the app). The work runs in a short foreground service.
 */
object AdbSetup {
    const val KEY_CODE = "pair_code"
    const val NOTIF_ID = 30

    fun normalizeCode(raw: String?): String? =
        raw?.filter { it in '0'..'9' }?.takeIf { it.length == 6 }

    /** Posts the notification with a code field; the user opens Developer options and taps "Pair with code". */
    fun showPairingNotification(ctx: Context, text: String = "Open Settings › Developer options › Wireless debugging › Pair device with pairing code, then type the 6-digit code here.") {
        val input = RemoteInput.Builder(KEY_CODE).setLabel("6-digit pairing code").build()
        val pi = PendingIntent.getBroadcast(
            ctx, 7, Intent(ctx, AdbPairingReceiver::class.java).setPackage(ctx.packageName),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val action = Notification.Action.Builder(null, "Enter code", pi).addRemoteInput(input).build()
        val n = Notification.Builder(ctx, Notifs.CH_SETUP)
            .setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle("Set up call audio")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .addAction(action)
            .setOngoing(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
    }

    fun finishNotification(ctx: Context, text: String, again: Boolean) {
        if (again) { showPairingNotification(ctx, text); return }
        val n = Notification.Builder(ctx, Notifs.CH_SETUP).setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle("Call audio").setContentText(text).setAutoCancel(true).build()
        ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
    }

    fun cancelNotification(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
    }

    /** Runs the pairing; returns a message and whether the code field should stay for another try. */
    fun run(ctx: Context, code: String): Pair<String, Boolean> {
        val adb = try { Adb.get(ctx) } catch (t: Throwable) { return "Could not start: ${short(t)}" to true }
        val found = try { adb.findPairingService() } catch (_: Throwable) { null }
            ?: return (if (Adb.onWifi(ctx)) "Keep the \"Pair device with pairing code\" window open, then type the code again."
            else "Connect to Wi-Fi first (Wireless debugging only works on Wi-Fi).") to true
        val paired = try { adb.pairAt(found.first, found.second, code) } catch (t: Throwable) {
            return "Pairing failed: ${short(t)}" to true
        }
        if (!paired) return "Wrong or expired code. Open the pairing window again and type the new code." to true
        Prefs.adbPaired = true
        // One-time: let Weby switch debugging on and off itself, so it can stay off outside calls.
        try { grantSecureSettings(ctx) } catch (_: Throwable) {}
        return "Paired. Weby will start the audio helper on your next call." to false
    }

    private fun short(t: Throwable) = (t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName)
        .replace(Regex("\\s+"), " ").trim().take(120)

    fun start(ctx: Context, code: String) {
        val i = Intent(ctx, AdbPairingService::class.java).putExtra(AdbPairingService.EXTRA_CODE, code)
        try {
            ctx.startForegroundService(i)
        } catch (_: Throwable) {
            Thread({ val (m, a) = run(ctx, code); finishNotification(ctx, m, a) }, "adb-pair").start()
        }
    }

    fun hasSecureSettings(ctx: Context) =
        ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Needs debugging on right now (once). Afterwards Weby can toggle it by itself. */
    fun grantSecureSettings(ctx: Context): Boolean {
        if (hasSecureSettings(ctx)) { Prefs.autoDebug = true; return true }
        Adb.get(ctx).shell("pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS 2>&1")
        val ok = hasSecureSettings(ctx)
        if (ok) Prefs.autoDebug = true
        return ok
    }

    /** Forgets the pairing on our side (the user can also remove it in Developer options). */
    fun forget(ctx: Context) {
        Prefs.adbPaired = false
        Adb.reset()
        java.io.File(ctx.filesDir, "adb_key.pk8").delete()
        java.io.File(ctx.filesDir, "adb_cert.der").delete()
        LinkState.audioSetup.value = ""
        LinkState.audioReady.value = false
    }
}

class AdbPairingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val typed = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(AdbSetup.KEY_CODE)?.toString()
        val code = AdbSetup.normalizeCode(typed)
        // Always answer the reply: a notification that is not posted again keeps its spinner forever.
        if (code == null) {
            AdbSetup.finishNotification(context, "The code is 6 digits. Try again.", again = true)
            return
        }
        AdbSetup.finishNotification(context, "Pairing…", again = false)
        AdbSetup.start(context, code)
    }
}

class AdbPairingService : Service() {
    @Volatile private var working = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = Notification.Builder(this, Notifs.CH_SETUP).setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle("Set up call audio").setContentText("Pairing…").setOngoing(true).build()
        try {
            if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(31, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
            else startForeground(31, n)
        } catch (_: Throwable) {
        }
        val code = intent?.getStringExtra(EXTRA_CODE)
        if (code == null || working) { if (!working) finish(); return START_NOT_STICKY }
        working = true
        Thread({
            val (m, again) = try { AdbSetup.run(this, code) } catch (t: Throwable) { "Pairing failed." to true }
            AdbSetup.finishNotification(this, m, again)
            finish()
        }, "adb-pair").start()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        AdbSetup.finishNotification(this, "Pairing timed out. Try again.", again = true)
        finish()
    }

    private fun finish() {
        working = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object { const val EXTRA_CODE = "code" }
}
