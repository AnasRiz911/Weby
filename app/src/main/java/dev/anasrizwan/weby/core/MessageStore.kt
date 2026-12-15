package dev.anasrizwan.weby.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/**
 * Local message history on a remote device: live messages from the SIM phone plus the synced history
 * (latest 2000 kept in app-private storage). The same SMS can arrive live and again in a history sync,
 * so entries with the same direction, contact and text within two minutes are treated as one.
 */
object MessageStore {
    private const val CAP = 2000
    private lateinit var file: File
    val messages = MutableStateFlow<List<Msg>>(emptyList())

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "messages.json")
        messages.value = load()
    }

    fun add(m: Msg) = addAll(listOf(m))

    @Synchronized
    fun addAll(list: List<Msg>) {
        if (list.isEmpty()) return
        val cur = messages.value
        val ids = HashSet<String>()
        val seen = HashMap<String, MutableList<Long>>()
        fun sig(m: Msg) = "${m.incoming}|${DataStore.key(m.address)}|${m.body.hashCode()}"
        cur.forEach {
            ids += it.id
            seen.getOrPut(sig(it)) { mutableListOf() } += it.ts
        }
        val added = ArrayList<Msg>()
        for (m in list) {
            if (m.id in ids) continue
            val times = seen.getOrPut(sig(m)) { mutableListOf() }
            if (times.any { abs(it - m.ts) < 120_000 }) continue
            times += m.ts
            ids += m.id
            added += m
        }
        if (added.isEmpty()) return
        val next = (cur + added).sortedBy { it.ts }.takeLast(CAP)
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
