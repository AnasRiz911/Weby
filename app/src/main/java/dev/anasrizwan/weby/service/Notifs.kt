package dev.anasrizwan.weby.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.anasrizwan.weby.MainActivity
import dev.anasrizwan.weby.R
import dev.anasrizwan.weby.core.Msg
import dev.anasrizwan.weby.update.UpdateInfo

object Notifs {
    const val CH_LINK = "link"
    const val CH_MSG = "messages"
    const val CH_OTP = "otp"
    const val CH_CALL = "calls"
    const val CH_UPDATE = "updates"
    const val CH_CRASH = "crash"

    const val ID_SERVICE = 1
    const val ID_CALL = 2
    const val ID_UPDATE = 3
    const val ID_CRASH = 4

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_LINK, "Connection status", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "Shown while Weby links your devices" },
                NotificationChannel(CH_MSG, "Messages", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CH_OTP, "One-time codes", NotificationManager.IMPORTANCE_HIGH)
                    .apply { lockscreenVisibility = Notification.VISIBILITY_PRIVATE },
                NotificationChannel(CH_CALL, "Incoming calls", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CH_UPDATE, "App updates", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CH_CRASH, "Crash reports", NotificationManager.IMPORTANCE_LOW),
            )
        )
    }

    private fun canNotify(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(ctx: Context, flag: String? = null): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (flag != null) putExtra(flag, true)
        }
        return PendingIntent.getActivity(ctx, flag.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun serviceAction(ctx: Context, action: String, code: Int, extra: Pair<String, String>? = null): PendingIntent {
        val i = Intent(ctx, LinkService::class.java).setAction(action)
        if (extra != null) i.putExtra(extra.first, extra.second)
        return PendingIntent.getService(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun service(ctx: Context, text: String): Notification =
        NotificationCompat.Builder(ctx, CH_LINK)
            .setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle("Weby")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openApp(ctx))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    @SuppressLint("MissingPermission")
    fun updateService(ctx: Context, text: String) {
        if (canNotify(ctx)) NotificationManagerCompat.from(ctx).notify(ID_SERVICE, service(ctx, text))
    }

    @SuppressLint("MissingPermission")
    fun incomingCall(ctx: Context, number: String?, hostName: String?) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_CALL)
            .setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle("Incoming call")
            .setContentText((number ?: "Unknown number") + (hostName?.let { " · on $it" } ?: ""))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setContentIntent(openApp(ctx))
            .addAction(0, "Answer", serviceAction(ctx, LinkService.ACTION_ANSWER, 10))
            .addAction(0, "Decline", serviceAction(ctx, LinkService.ACTION_REJECT, 11))
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_CALL, n)
    }

    fun cancelCall(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(ID_CALL)
    }

    @SuppressLint("MissingPermission")
    fun incomingSms(ctx: Context, m: Msg) {
        if (!canNotify(ctx)) return
        val otp = m.otp
        val b = NotificationCompat.Builder(ctx, if (otp != null) CH_OTP else CH_MSG)
            .setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle(if (otp != null) "Code from ${m.address}" else m.address)
            .setContentText(if (otp != null) otp else m.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(m.body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(if (otp != null) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
        if (otp != null) {
            b.setPublicVersion(
                NotificationCompat.Builder(ctx, CH_OTP).setSmallIcon(R.drawable.ic_stat_weby)
                    .setContentTitle("One-time code").setContentText("Unlock to view").build()
            )
            b.addAction(0, "Copy code", serviceAction(ctx, LinkService.ACTION_COPY, m.id.hashCode(), "code" to otp))
        }
        NotificationManagerCompat.from(ctx).notify(m.id.hashCode(), b.build())
    }

    @SuppressLint("MissingPermission")
    fun crashReport(ctx: Context) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_CRASH)
            .setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle("Weby stopped unexpectedly")
            .setContentText("Tap to review and send a crash report to the developer.")
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_CRASH, n)
    }

    @SuppressLint("MissingPermission")
    fun updateAvailable(ctx: Context, info: UpdateInfo) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_UPDATE)
            .setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle("Weby ${info.versionName} is available")
            .setContentText("Tap to see what's new and update.")
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, "open_update"))
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_UPDATE, n)
    }
}
