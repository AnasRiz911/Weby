package dev.anasrizwan.weby.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

object SmsSender {
    fun send(ctx: Context, to: String, body: String): Result<Unit> {
        val number = to.filter { it.isDigit() || it == '+' }
        if (number.length !in 3..20) return Result.failure(IllegalStateException("That number doesn't look valid."))
        if (body.isBlank() || body.length > 1000) return Result.failure(IllegalStateException("Message must be 1–1000 characters."))
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return Result.failure(IllegalStateException("SMS permission is missing on the SIM phone."))
        }
        return try {
            @Suppress("DEPRECATION")
            val sm: SmsManager? = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
            if (sm == null) return Result.failure(IllegalStateException("This device can't send SMS."))
            val parts = sm.divideMessage(body)
            if (parts.size > 1) sm.sendMultipartTextMessage(number, null, parts, null, null)
            else sm.sendTextMessage(number, null, body, null, null)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("The SIM phone couldn't send the message."))
        }
    }
}
