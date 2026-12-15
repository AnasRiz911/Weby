package dev.anasrizwan.weby.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

/**
 * SIM phone: reads contacts, call history and SMS history so paired devices can show them.
 * Data is returned one page at a time (each page stays well under the link's frame limit).
 */
object PhoneData {
    private const val CONTACT_PAGE = 300
    private const val CALL_PAGE = 100
    private const val SMS_PAGE = 100
    private const val CALL_CAP = 300
    private const val SMS_CAP = 1000

    private class Pg(val read: Int, val more: Boolean)

    fun page(ctx: Context, what: String, offset: Int): JSONObject {
        val items = JSONArray()
        val out = JSONObject().put("items", items).put("more", false).put("next", offset)
        val permission = when (what) {
            "contacts" -> Manifest.permission.READ_CONTACTS
            "calls" -> Manifest.permission.READ_CALL_LOG
            "sms" -> Manifest.permission.READ_SMS
            else -> return out.put("err", "unknown")
        }
        if (offset < 0 || ContextCompat.checkSelfPermission(ctx, permission) != PackageManager.PERMISSION_GRANTED) {
            return out.put("err", "permission_$what")
        }
        return try {
            val p = when (what) {
                "contacts" -> contacts(ctx, offset, items)
                "calls" -> calls(ctx, offset, items)
                else -> sms(ctx, offset, items)
            }
            out.put("more", p.more).put("next", offset + p.read)
        } catch (_: SecurityException) {
            out.put("err", "permission_$what")
        } catch (_: Exception) {
            out.put("err", "failed")
        }
    }

    private fun readPage(c: Cursor, offset: Int, limit: Int, cap: Int, items: JSONArray, row: (Cursor) -> JSONObject): Pg {
        if (offset >= cap || !c.moveToPosition(offset)) return Pg(0, false)
        val take = minOf(limit, cap - offset)
        var n = 0
        do {
            items.put(row(c))
            n++
        } while (n < take && c.moveToNext())
        val more = n >= take && offset + n < cap && c.moveToNext()
        return Pg(n, more)
    }

    private fun contacts(ctx: Context, offset: Int, items: JSONArray): Pg {
        val phone = ContactsContract.CommonDataKinds.Phone
        val c = ctx.contentResolver.query(
            phone.CONTENT_URI,
            arrayOf(phone.DISPLAY_NAME, phone.NUMBER),
            null, null, "${phone.DISPLAY_NAME} COLLATE NOCASE ASC",
        ) ?: return Pg(0, false)
        c.use {
            return readPage(it, offset, CONTACT_PAGE, Int.MAX_VALUE, items) { cur ->
                JSONObject().put("n", cur.getString(0) ?: "").put("p", cur.getString(1) ?: "")
            }
        }
    }

    private fun calls(ctx: Context, offset: Int, items: JSONArray): Pg {
        val c = ctx.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(
                CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
                CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION,
            ),
            null, null, "${CallLog.Calls.DATE} DESC",
        ) ?: return Pg(0, false)
        c.use {
            return readPage(it, offset, CALL_PAGE, CALL_CAP, items) { cur ->
                JSONObject().put("id", cur.getLong(0).toString()).put("p", cur.getString(1) ?: "")
                    .put("n", cur.getString(2) ?: "").put("ty", cur.getInt(3))
                    .put("ts", cur.getLong(4)).put("d", cur.getLong(5))
            }
        }
    }

    private fun sms(ctx: Context, offset: Int, items: JSONArray): Pg {
        val c = ctx.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(
                Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY,
                Telephony.Sms.DATE, Telephony.Sms.TYPE,
            ),
            "${Telephony.Sms.TYPE} IN (1,2)", null, "${Telephony.Sms.DATE} DESC",
        ) ?: return Pg(0, false)
        c.use {
            return readPage(it, offset, SMS_PAGE, SMS_CAP, items) { cur ->
                JSONObject().put("id", "h" + cur.getLong(0)).put("a", cur.getString(1) ?: "")
                    .put("b", cur.getString(2) ?: "").put("ts", cur.getLong(3))
                    .put("in", cur.getInt(4) == 1)
            }
        }
    }
}
