// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Event(val time: Long, val kind: Int, val pkg: String, val extra: String = "") {
    companion object {
        const val UNLOCK = 0
        const val FAIL = 1
        const val INTRUDER = 2     // extra = photo file name
        const val LOCKOUT = 3
        const val RECOVERY = 4
    }
}

data class HiddenNotif(val time: Long, val pkg: String, val title: String, val text: String)

/** The access log: every unlock, wrong code and break-in photo. Kept on the phone only. */
object EventLog {
    private const val MAX = 500
    val items = mutableStateListOf<Event>()
    var fileIssue by androidx.compose.runtime.mutableStateOf(false)
        private set
    private lateinit var file: File
    private lateinit var photoDir: File

    fun init(ctx: Context) {
        if (::file.isInitialized) return
        file = File(ctx.filesDir, "events.json")
        photoDir = File(ctx.filesDir, "intruders").apply { mkdirs() }
        try {
            if (file.exists()) {
                val a = JSONArray(AtomicFile(file).readFully().toString(Charsets.UTF_8))
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    items.add(Event(o.getLong("t"), o.getInt("k"), o.getString("p"), o.optString("x")))
                }
            }
        } catch (e: Exception) { fileIssue = true; Log.w("iLock", "Access records could not be loaded", e)
        }
        trim()
    }

    fun photoDir(): File = photoDir

    fun add(kind: Int, pkg: String, extra: String = "") {
        items.add(0, Event(System.currentTimeMillis(), kind, pkg, extra))
        while (items.size > MAX) remove(items.last(), save = false)
        trim(save = false)
        save()
    }

    fun remove(e: Event, save: Boolean = true) {
        items.remove(e)
        if (e.kind == Event.INTRUDER && e.extra.isNotEmpty()) File(photoDir, e.extra).delete()
        if (save) save()
    }

    fun clear() {
        items.clear()
        photoDir.listFiles()?.forEach { it.delete() }
        save()
    }

    fun removeAll(records: Collection<Event>) { records.forEach { remove(it, save = false) }; save() }
    fun trim(save: Boolean = true) {
        if (Store.retainDays <= 0) return
        val cutoff = System.currentTimeMillis() - Store.retainDays * 86_400_000L
        val old = items.filter { it.time < cutoff }
        if (old.isNotEmpty()) { old.forEach { remove(it, false) }; if (save) save() }
    }

    fun failsToday(): Int {
        val dayStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        return items.count { it.kind == Event.FAIL && it.time >= dayStart }
    }

    private fun save() {
        try {
            val a = JSONArray()
            for (e in items) a.put(JSONObject().put("t", e.time).put("k", e.kind).put("p", e.pkg).put("x", e.extra))
            writeAtomic(file, a.toString())
            fileIssue = false
        } catch (e: Exception) { fileIssue = true; Log.w("iLock", "Access records could not be saved", e)
        }
    }
}

/** Notifications that were hidden or masked for locked apps. Kept on the phone only. */
object NotifLog {
    private const val MAX = 300
    val items = mutableStateListOf<HiddenNotif>()
    var fileIssue by androidx.compose.runtime.mutableStateOf(false)
        private set
    private lateinit var file: File

    fun init(ctx: Context) {
        if (::file.isInitialized) return
        file = File(ctx.filesDir, "notifications.json")
        try {
            if (file.exists()) {
                val a = JSONArray(AtomicFile(file).readFully().toString(Charsets.UTF_8))
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    items.add(HiddenNotif(o.getLong("t"), o.getString("p"), o.optString("h"), o.optString("b")))
                }
            }
        } catch (e: Exception) { fileIssue = true; Log.w("iLock", "Notification records could not be loaded", e)
        }
        trim()
    }

    fun add(pkg: String, title: String, text: String) {
        val now = System.currentTimeMillis()
        val shownTitle = if (Store.keepNotificationText) title else ""
        val shownText = if (Store.keepNotificationText) text else ""
        val top = items.firstOrNull()
        if (top != null && top.pkg == pkg && top.title == shownTitle && top.text == shownText && now - top.time < 3000) return
        items.add(0, HiddenNotif(now, pkg, shownTitle, shownText))
        while (items.size > MAX) items.removeAt(items.size - 1)
        trim(save = false)
        save()
    }

    fun clear() {
        items.clear()
        save()
    }

    fun remove(n: HiddenNotif) { items.remove(n); save() }
    fun redact() { val clean = items.map { it.copy(title = "", text = "") }; items.clear(); items.addAll(clean); save() }
    fun trim(save: Boolean = true) {
        if (Store.retainDays <= 0) return
        val cutoff = System.currentTimeMillis() - Store.retainDays * 86_400_000L
        if (items.removeAll { it.time < cutoff } && save) save()
    }

    private fun save() {
        try {
            val a = JSONArray()
            for (n in items) a.put(JSONObject().put("t", n.time).put("p", n.pkg).put("h", n.title).put("b", n.text))
            writeAtomic(file, a.toString())
            fileIssue = false
        } catch (e: Exception) { fileIssue = true; Log.w("iLock", "Notification records could not be saved", e)
        }
    }
}

private fun writeAtomic(file: File, text: String) {
    val atomic = AtomicFile(file)
    val out = atomic.startWrite()
    try { out.write(text.toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) }
    catch (e: Exception) { atomic.failWrite(out); throw e }
}
