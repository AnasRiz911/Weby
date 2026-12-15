package dev.anasrizwan.weby.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import androidx.core.content.ContextCompat
import dev.anasrizwan.weby.core.LinkBus
import dev.anasrizwan.weby.core.SimInfo

/**
 * Places, answers and ends calls on the SIM phone through the system Telecom service.
 * The call (and its audio) always lives on this phone; remotes control it.
 */
class CallController(private val ctx: Context) {
    private val telecom: TelecomManager? = ctx.getSystemService(TelecomManager::class.java)

    private fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    private fun fail(msg: String): Result<Unit> = Result.failure(IllegalStateException(msg))

    @SuppressLint("MissingPermission")
    fun sims(): List<SimInfo> {
        if (!has(Manifest.permission.READ_PHONE_STATE)) return emptyList()
        return try {
            telecom?.callCapablePhoneAccounts.orEmpty().mapIndexed { i, h ->
                SimInfo(i, telecom?.getPhoneAccount(h)?.label?.toString() ?: "SIM ${i + 1}")
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun dial(number: String, simIndex: Int?): Result<Unit> {
        val tm = telecom ?: return fail("This device can't place calls.")
        val clean = number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (clean.length !in 3..20) return fail("That number doesn't look valid.")
        if (PhoneNumberUtils.isEmergencyNumber(clean)) {
            return fail("For safety, emergency numbers must be dialled on the SIM phone itself.")
        }
        if (!has(Manifest.permission.CALL_PHONE)) return fail("Phone permission is missing on the SIM phone.")
        return try {
            val extras = Bundle()
            if (simIndex != null) {
                tm.callCapablePhoneAccounts.getOrNull(simIndex)?.let {
                    extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it)
                }
            }
            LinkBus.beginOutgoing(clean)
            tm.placeCall(Uri.fromParts("tel", clean, null), extras)
            Result.success(Unit)
        } catch (e: SecurityException) {
            fail("Android blocked the call. Open Weby on the SIM phone and check its permissions.")
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun answer(): Result<Unit> {
        val tm = telecom ?: return fail("This device can't answer calls.")
        if (!has(Manifest.permission.ANSWER_PHONE_CALLS)) return fail("Answer-calls permission is missing on the SIM phone.")
        return try {
            tm.acceptRingingCall()
            Result.success(Unit)
        } catch (e: SecurityException) {
            fail("Android blocked answering the call.")
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun hangup(): Result<Unit> {
        val tm = telecom ?: return fail("This device can't end calls.")
        if (!has(Manifest.permission.ANSWER_PHONE_CALLS)) return fail("Answer-calls permission is missing on the SIM phone.")
        return try {
            if (tm.endCall()) Result.success(Unit) else fail("There was no call to end.")
        } catch (e: SecurityException) {
            fail("Android blocked ending the call.")
        }
    }
}
