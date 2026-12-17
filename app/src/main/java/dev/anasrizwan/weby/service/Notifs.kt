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
import androidx.core.app.RemoteInput
import dev.anasrizwan.weby.core.DataStore
import dev.anasrizwan.weby.MainActivity
import dev.anasrizwan.weby.R
import dev.anasrizwan.weby.ui.CallActivity
import dev.anasrizwan.weby.core.Msg
import dev.anasrizwan.weby.update.UpdateInfo

object Notifs {
    const val CH_LINK = "link"
    const val CH_MSG = "messages"
    const val CH_OTP = "otp"
    const val CH_CALL = "calls"
    const val CH_UPDATE = "updates"
    const val CH_CRASH = "crash"
    const val CH_SETUP = "setup"

    const val ID_SERVICE = 1
    const val ID_CALL = 2
    const val ID_UPDATE = 3
    const val ID_CRASH = 4
    const val ID_ONGOING = 5
    const val KEY_REPLY = "reply_text"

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
                NotificationChannel(CH_SETUP, "Call audio setup", NotificationManager.IMPORTANCE_HIGH),
            )
        )
    }

    private fun canNotify(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(ctx: Context, flag: String? = null, thread: String? = null): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (flag != null) putExtra(flag, true)
            if (thread != null) putExtra(MainActivity.EXTRA_THREAD, thread)
        }
        return PendingIntent.getActivity(
            ctx, (flag ?: "") .hashCode() + (thread ?: "").hashCode(), i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun callScreen(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 77, Intent(ctx, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun serviceExtras(ctx: Context, action: String, code: Int, mutable: Boolean, vararg extras: Pair<String, String>): PendingIntent {
        val i = Intent(ctx, LinkService::class.java).setAction(action)
        extras.forEach { i.putExtra(it.first, it.second) }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
        return PendingIntent.getForegroundService(ctx, code, i, flags)
    }

    private fun who(number: String?): String =
        number?.let { DataStore.nameFor(it) ?: it } ?: "Unknown number"

    private fun serviceAction(ctx: Context, action: String, code: Int, extra: Pair<String, String>? = null): PendingIntent {
        val i = Intent(ctx, LinkService::class.java).setAction(action)
        if (extra != null) i.putExtra(extra.first, extra.second)
        return PendingIntent.getForegroundService(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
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
        val b = NotificationCompat.Builder(ctx, CH_CALL)
            .setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle("Incoming call")
            .setContentText(who(number) + (hostName?.let { " · on $it" } ?: ""))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(callScreen(ctx))
            .setFullScreenIntent(callScreen(ctx), true)
            .addAction(0, "Answer", serviceAction(ctx, LinkService.ACTION_ANSWER, 10))
            .addAction(0, "Decline", serviceAction(ctx, LinkService.ACTION_REJECT, 11))
        if (number != null) {
            // Decline and answer with a text instead.
            val reply = androidx.core.app.NotificationCompat.Action.Builder(
                0, "Reply by text",
                serviceExtras(ctx, LinkService.ACTION_REPLY_DECLINE, 12, true, "address" to number),
            ).addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Message").build()).build()
            b.addAction(reply)
        }
        NotificationManagerCompat.from(ctx).notify(ID_CALL, b.build())
    }

    @SuppressLint("MissingPermission")
    fun ongoingCall(ctx: Context, number: String?, dialing: Boolean) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_LINK)
            .setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle(if (dialing) "Calling…" else "On a call")
            .setContentText(who(number) + " · audio is on the SIM phone")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setSilent(true)
            .setUsesChronometer(!dialing)
            .setContentIntent(callScreen(ctx))
            .addAction(0, "Hang up", serviceAction(ctx, LinkService.ACTION_REJECT, 11))
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_ONGOING, n)
    }

    fun cancelOngoing(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(ID_ONGOING)
    }

    fun cancelId(ctx: Context, id: Int) {
        NotificationManagerCompat.from(ctx).cancel(id)
    }

    fun cancelCall(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(ID_CALL)
    }

    /**
     * A conversation notification in the style of Google Messages: one heads-up bubble per conversation with the
     * recent messages stacked in it, Reply / Mark as read / Call, and "Copy code" for one-time codes.
     */
    @SuppressLint("MissingPermission")
    fun incomingSms(ctx: Context, m: Msg, peer: String? = null, via: String? = null) {
        if (!canNotify(ctx)) return
        val otp = m.otp
        val convoId = m.address.hashCode()
        val me = androidx.core.app.Person.Builder().setName("You").build()
        val them = androidx.core.app.Person.Builder().setName(who(m.address)).setKey(m.address).build()
        val style = NotificationCompat.MessagingStyle(me)
        val recent = dev.anasrizwan.weby.core.MessageStore.messages.value
            .filter { DataStore.key(it.address) == DataStore.key(m.address) }
            .sortedBy { it.ts }.takeLast(6)
        for (r in recent.ifEmpty { listOf(m) }) {
            style.addMessage(NotificationCompat.MessagingStyle.Message(r.body, r.ts, if (r.incoming) them else me))
        }
        val b = NotificationCompat.Builder(ctx, if (otp != null) CH_OTP else CH_MSG)
            .setSmallIcon(R.drawable.ic_stat_weby)
            .setContentTitle(if (otp != null) "Code from ${who(m.address)}" else who(m.address))
            .setContentText(if (otp != null) otp else m.body)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(if (otp != null) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setShortcutId(m.address)
            .setSubText(via)
            .setContentIntent(openApp(ctx, thread = m.address))
        val reply = NotificationCompat.Action.Builder(
            0, "Reply",
            serviceExtras(ctx, LinkService.ACTION_REPLY, convoId, true, "address" to m.address, "nid" to convoId.toString(), "peer" to (peer ?: "")),
        ).addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY).setShowsUserInterface(false).build()
        if (otp != null) {
            b.addAction(0, "Copy code", serviceAction(ctx, LinkService.ACTION_COPY, convoId + 3, "code" to otp))
            b.setPublicVersion(
                NotificationCompat.Builder(ctx, CH_OTP).setSmallIcon(R.drawable.ic_stat_weby)
                    .setContentTitle("One-time code").setContentText("Unlock to view").build()
            )
        }
        b.addAction(reply)
        b.addAction(
            NotificationCompat.Action.Builder(
                0, "Mark as read",
                serviceExtras(ctx, LinkService.ACTION_MARK_READ, convoId + 2, false, "nid" to convoId.toString()),
            ).setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).setShowsUserInterface(false).build()
        )
        b.addAction(0, "Call", serviceExtras(ctx, LinkService.ACTION_CALLBACK, convoId + 1, false, "address" to m.address, "peer" to (peer ?: "")))
        NotificationManagerCompat.from(ctx).notify(convoId, b.build())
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
