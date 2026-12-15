package dev.anasrizwan.weby.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Local history of messages synced from the SIM host (kept in app-private storage, last 400 messages). */
object MessageStore {
    private lateinit var file: File
    val messages = MutableStateFlow<List<Msg>>(emptyList())

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "messages.json")
        messages.value = load()
    }

    @Synchronized
    fun add(m: Msg) {
        val cur = messages.value
        if (cur.any { it.id == m.id }) return
        val next = (cur + m).sortedBy { it.ts }.takeLast(400)
        messages.value = next
        save(next)
    }

    @Synchronized
    fun clear() {
        messages.value = emptyList()
        save(emptyList())
    }

    private fun load(): List<Msg> = try {
        val arr = JSONArray(if (file.exists()) file.readText() else "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Msg(
                id = o.getString("id"),
                address = o.getString("a"),
                body = o.getString("b"),
                ts = o.getLong("ts"),
                incoming = o.getBoolean("in"),
                otp = o.optString("otp").takeIf { s -> s.isNotEmpty() },
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun save(list: List<Msg>) {
        try {
            val arr = JSONArray()
            list.forEach {
                arr.put(
                    JSONObject().put("id", it.id).put("a", it.address).put("b", it.body)
                        .put("ts", it.ts).put("in", it.incoming).put("otp", it.otp ?: "")
                )
            }
            file.writeText(arr.toString())
        } catch (_: Exception) {
        }
    }
}
