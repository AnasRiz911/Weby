package dev.anasrizwan.weby.phone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.TelephonyManager
import dev.anasrizwan.weby.core.LinkBus
import dev.anasrizwan.weby.core.Otp
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.core.Role
import dev.anasrizwan.weby.service.LinkService
import org.json.JSONObject
import java.util.UUID

/** SIM host: forwards every incoming SMS (and any one-time code in it) to the paired devices. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (Prefs.role != Role.HOST || !Prefs.sharingEnabled) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val first = parts.firstOrNull() ?: return
        val from = first.originatingAddress ?: return
        val body = parts.joinToString("") { it.messageBody ?: "" }
        val event = JSONObject()
            .put("t", "sms_in")
            .put("id", UUID.randomUUID().toString())
            .put("from", from)
            .put("body", body)
            .put("ts", first.timestampMillis)
        Otp.extract(body)?.let { event.put("otp", it) }
        LinkBus.events.tryEmit(event)
    }
}

/** SIM host: mirrors ringing / on-call / idle to the paired devices. */
class PhoneStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        if (Prefs.role != Role.HOST || !Prefs.sharingEnabled) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        LinkBus.onPhoneState(state, number)
    }
}

/** Restarts the link after a reboot so OTPs keep flowing without opening the app. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val role = Prefs.role
        if (role == Role.NONE) return
        if (role == Role.HOST && !Prefs.sharingEnabled) return
        LinkService.start(context)
    }
}
