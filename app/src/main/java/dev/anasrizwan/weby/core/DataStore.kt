package dev.anasrizwan.weby.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Contact(val name: String, val number: String)

/** type follows android.provider.CallLog: 1 incoming, 2 outgoing, 3 missed, 5 rejected, 6 blocked. */
data class CallEntry(
    val id: String,
    val number: String,
    val name: String?,
    val type: Int,
    val ts: Long,
    val duration: Long,
)

/** Contacts and call history synced from the SIM phone. Kept in app-private storage on the remote device. */
object DataStore {
    private lateinit var dir: File
    val contacts = MutableStateFlow<List<Contact>>(emptyList())
    val calls = MutableStateFlow<List<CallEntry>>(emptyList())

    private var names: Map<String, String> = emptyMap()
    private val stageContacts = mutableListOf<Contact>()
    private val stageCalls = mutableListOf<CallEntry>()

    fun init(ctx: Context) {
        dir = ctx.filesDir
        contacts.value = loadContacts()
        calls.value = loadCalls()
        rebuildNames()
    }

    /** Same person, different formatting ("+91 98765-43210" vs "09876543210") map to the same key. */
    fun key(address: String): String {
        val digits = address.filter { it.isDigit() }
        return if (digits.length >= 7) digits.takeLast(10) else address.trim().lowercase()
    }

    fun nameFor(address: String): String? = names[key(address)]

    private fun rebuildNames() {
        val m = HashMap<String, String>()
        contacts.value.forEach { if (it.number.isNotBlank() && it.name.isNotBlank()) m.putIfAbsent(key(it.number), it.name) }
        names = m
    }

    @Synchronized
    fun contactsPage(offset: Int, items: List<Contact>, more: Boolean) {
        if (offset == 0) stageContacts.clear()
        stageContacts += items
        if (!more) {
            contacts.value = stageContacts.toList().sortedBy { it.name.lowercase() }
            stageContacts.clear()
            rebuildNames()
            write("contacts.json", JSONArray().also { a ->
                contacts.value.forEach { a.put(JSONObject().put("n", it.name).put("p", it.number)) }
            })
        }
    }

    @Synchronized
    fun callsPage(offset: Int, items: List<CallEntry>, more: Boolean) {
        if (offset == 0) stageCalls.clear()
        stageCalls += items
        if (!more) {
            calls.value = stageCalls.toList().sortedByDescending { it.ts }
            stageCalls.clear()
            write("calls.json", JSONArray().also { a ->
                calls.value.forEach {
                    a.put(
                        JSONObject().put("id", it.id).put("p", it.number).put("n", it.name ?: "")
                            .put("ty", it.type).put("ts", it.ts).put("d", it.duration)
                    )
                }
            })
        }
    }

    @Synchronized
    fun clear() {
        contacts.value = emptyList()
        calls.value = emptyList()
        names = emptyMap()
        stageContacts.clear()
        stageCalls.clear()
        File(dir, "contacts.json").delete()
        File(dir, "calls.json").delete()
    }

    private fun write(name: String, arr: JSONArray) {
        try { File(dir, name).writeText(arr.toString()) } catch (_: Exception) {}
    }

    private fun read(name: String): JSONArray = try {
        val f = File(dir, name)
        if (f.exists()) JSONArray(f.readText()) else JSONArray()
    } catch (_: Exception) {
        JSONArray()
    }

    private fun loadContacts(): List<Contact> = read("contacts.json").let { a ->
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Contact(o.optString("n"), o.optString("p")) } }
    }

    private fun loadCalls(): List<CallEntry> = read("calls.json").let { a ->
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            CallEntry(
                o.getString("id"), o.optString("p"), o.optString("n").takeIf { s -> s.isNotEmpty() },
                o.optInt("ty"), o.optLong("ts"), o.optLong("d"),
            )
        }
    }
}
