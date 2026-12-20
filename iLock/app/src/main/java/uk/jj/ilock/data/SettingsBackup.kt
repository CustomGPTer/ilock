// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import uk.jj.ilock.core.BackupCrypto

/** Portable, user-selected local file. No credentials, photos, notifications, or device permissions. */
object SettingsBackup {
    fun snapshot(): JSONObject = JSONObject().put("version", 1)
        .put("locked", JSONArray(Store.locked.toList()))
        .put("quickGroup", JSONArray(Store.quickGroup.toList()))
        .put("handoverAllowed", JSONArray(Store.handoverAllowed.toList()))
        .put("relockRules", JSONObject().apply { Store.rules.forEach { (pkg, rule) -> if (rule.relock >= 0) put(pkg, JSONObject().put("mode", rule.relock).put("delay", rule.delaySec)) } })
        .put("theme", Store.themeMode).put("lockTheme", Store.lockTheme).put("colour", Store.customColour)
        .put("smartTheme", Store.smartTheme).put("relock", Store.relockMode).put("delay", Store.relockDelaySec)
        .put("pauseMinutes", Store.pauseMinutes).put("retention", Store.retainDays)
        .put("secureScreens", Store.secureScreens).put("vibrateTouch", Store.vibrateTouch).put("vibrateWrong", Store.vibrateWrong)
        .put("privateClipboardPreview", Store.privateClipboardPreview)
    fun write(ctx: Context, uri: Uri, passphrase: String, snapshot: JSONObject) {
        val encrypted = BackupCrypto.encrypt(snapshot.toString().toByteArray(Charsets.UTF_8), passphrase)
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(encrypted) }
            ?: error("File is unavailable")
    }
    fun read(ctx: Context, uri: Uri, passphrase: String): JSONObject {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
            var total = 0
            while (true) { val read = input.read(buffer); if (read < 0) break; total += read; require(total <= BackupCrypto.MAX_BYTES); output.write(buffer, 0, read) }
            output.toByteArray()
        } ?: error("File is unavailable")
        val clear = BackupCrypto.decrypt(bytes, passphrase)
        return JSONObject(clear.toString(Charsets.UTF_8)).also { require(it.optInt("version") == 1) }
    }
    fun restore(json: JSONObject) {
        fun installed(pkg: String): Boolean = pkg != Store.context.packageName && try { Store.context.packageManager.getApplicationInfo(pkg, 0); true } catch (_: Exception) { false }
        fun packages(key: String): Set<String> {
            val a = json.optJSONArray(key) ?: JSONArray()
            require(a.length() <= 10000)
            return (0 until a.length()).map { a.getString(it) }.filter(::installed).toSet()
        }
        val locked = packages("locked"); val quick = packages("quickGroup"); val allowed = packages("handoverAllowed")
        Store.commitPreferences {
            putStringSet("locked", locked); putStringSet("quickGroup", quick); putStringSet("handoverAllowed", allowed)
            putInt("themeMode", json.optInt("theme", 1).coerceIn(0, 2)); putInt("lockTheme", json.optInt("lockTheme", 0).coerceIn(0, 12))
            putInt("customColour", json.optInt("colour", 0xFF12305F.toInt()) or 0xFF000000.toInt()); putBoolean("smartTheme", json.optBoolean("smartTheme", true))
            putInt("relockMode", json.optInt("relock", 2).coerceIn(0, 2)); putInt("relockDelaySec", json.optInt("delay", 60).coerceIn(10, 7200)); putInt("pauseMinutes", json.optInt("pauseMinutes", 15).coerceIn(1, 60))
            // Retention is intentionally not applied: importing a file must not delete local history.
            putBoolean("secureScreens", json.optBoolean("secureScreens", true)); putBoolean("privateClipboardPreview", json.optBoolean("privateClipboardPreview", true))
            putBoolean("vibrateTouch", json.optBoolean("vibrateTouch", true)); putBoolean("vibrateWrong", json.optBoolean("vibrateWrong", true))
        }
        json.optJSONObject("relockRules")?.let { rules ->
            rules.keys().asSequence().take(10000).filter(::installed).forEach { pkg ->
                val r = rules.optJSONObject(pkg) ?: return@forEach
                Store.setRule(pkg, Store.rule(pkg).copy(relock = r.optInt("mode", -1).coerceIn(-1, 2), delaySec = r.optInt("delay", 60).coerceIn(10, 7200)))
            }
        }
    }
}
