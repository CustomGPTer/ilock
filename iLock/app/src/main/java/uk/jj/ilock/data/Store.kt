// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import uk.jj.ilock.core.Relock
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Per-app overrides. A value of -1 for [relock] means "use the default". */
data class AppRule(
    val relock: Int = -1,
    val delaySec: Int = 60,
    val fakeCrash: Boolean = false,
    val notif: Int = NotifMode.OFF,
)

object NotifMode {
    const val OFF = 0
    const val MASK = 1   // show that something arrived, hide who and what
    const val HIDE = 2   // remove it and keep it in the iLock log
}

object CredType {
    const val PIN = 0
    const val PASSWORD = 1
    const val PATTERN = 2
    const val KNOCK = 3
}

/** A setting kept in SharedPreferences and mirrored in Compose state so screens update by themselves. */
class Pref<T>(private val key: String, private val def: T) : ReadWriteProperty<Any?, T> {
    companion object {
        private val entries = mutableListOf<Pref<*>>()
        fun refreshAll() { entries.forEach { it.refresh() } }
    }
    init { entries.add(this) }
    private var state: MutableState<T>? = null

    @Synchronized private fun st(): MutableState<T> = state ?: mutableStateOf(read()).also { state = it }

    @Suppress("UNCHECKED_CAST")
    private fun read(): T = try { when (def) {
        is Boolean -> Store.sp.getBoolean(key, def)
        is Int -> Store.sp.getInt(key, def)
        is Long -> Store.sp.getLong(key, def)
        is String -> Store.sp.getString(key, def) ?: def
        is Set<*> -> HashSet(Store.sp.getStringSet(key, def as Set<String>) ?: emptySet())
        else -> error("Unsupported setting type")
    } as T } catch (_: ClassCastException) { def }

    fun refresh() { state?.value = read() }

    override fun getValue(thisRef: Any?, property: KProperty<*>): T = st().value

    @Suppress("UNCHECKED_CAST")
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        st().value = value
        val e = Store.sp.edit()
        when (value) {
            is Boolean -> e.putBoolean(key, value)
            is Int -> e.putInt(key, value)
            is Long -> e.putLong(key, value)
            is String -> e.putString(key, value)
            is Set<*> -> e.putStringSet(key, HashSet(value as Set<String>))
        }
        e.apply()
    }
}

object Store {
    lateinit var context: Context
        private set
    lateinit var sp: SharedPreferences
        private set

    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        context = ctx.applicationContext
        sp = ctx.applicationContext.getSharedPreferences("ilock", Context.MODE_PRIVATE)
        loadRules()
    }

    // Setup and the unlock code
    var setupDone by Pref("setupDone", false)
    private val typePref = Pref("credType", CredType.PIN)
    private val lengthPref = Pref("credLen", 0)
    private val hashPref = Pref("credHash", "")
    private val saltPref = Pref("credSalt", "")
    private val recoveryHashPref = Pref("recoveryHash", "")
    private val recoverySaltPref = Pref("recoverySalt", "")
    private val questionPref = Pref("secQuestion", "")
    private val answerHashPref = Pref("secHash", "")
    private val answerSaltPref = Pref("secSalt", "")
    var credType by typePref
    var credLen by lengthPref
    var credHash by hashPref
    var credSalt by saltPref
    var recoveryHash by recoveryHashPref
    var recoverySalt by recoverySaltPref
    var secQuestion by questionPref
    var secHash by answerHashPref
    var secSalt by answerSaltPref

    fun saveCredential(type: Int, length: Int, salt: String, hash: String) {
        check(sp.edit().putInt("credType", type).putInt("credLen", length).putString("credSalt", salt).putString("credHash", hash).commit())
        typePref.refresh(); lengthPref.refresh(); saltPref.refresh(); hashPref.refresh()
    }

    fun saveRecovery(salt: String, hash: String, question: String, answerSalt: String, answerHash: String) {
        check(sp.edit().putString("recoverySalt", salt).putString("recoveryHash", hash).putString("secQuestion", question).putString("secSalt", answerSalt).putString("secHash", answerHash).commit())
        recoverySaltPref.refresh(); recoveryHashPref.refresh(); questionPref.refresh(); answerSaltPref.refresh(); answerHashPref.refresh()
    }

    /** Used for validated grouped settings updates; publish the new state only after the disk commit. */
    fun commitPreferences(edit: SharedPreferences.Editor.() -> Unit) {
        val editor = sp.edit().apply(edit)
        check(editor.commit()) { "Could not save preferences" }
        Pref.refreshAll()
    }
    var biometric by Pref("biometric", false)

    // Locking
    var masterOn by Pref("masterOn", true)
    var locked by Pref("locked", emptySet<String>())
    var relockMode by Pref("relockMode", Relock.SCREEN_OFF)
    var relockDelaySec by Pref("relockDelaySec", 60)
    var safeWindowOn by Pref("safeWindowOn", false)
    var safeStartMin by Pref("safeStartMin", 22 * 60)
    var safeEndMin by Pref("safeEndMin", 7 * 60)
    var pauseUntil by Pref("pauseUntil", 0L)
    var pauseMinutes by Pref("pauseMinutes", 15)

    // Quick Lock (widget and tile) and hand-over mode
    var quickGroup by Pref("quickGroup", emptySet<String>())
    var quickOn by Pref("quickOn", false)
    var handoverAllowed by Pref("handoverAllowed", emptySet<String>())
    var handoverOn by Pref("handoverOn", false)

    // Tamper protection
    var tamperSettings by Pref("tamperSettings", false)
    var tamperStores by Pref("tamperStores", false)
    var offerNewApps by Pref("offerNewApps", true)

    // Wrong attempts
    var attemptThreshold by Pref("attemptThreshold", 3)
    var intruderPhoto by Pref("intruderPhoto", false)
    var failCount by Pref("failCount", 0)
    var lockoutUntil by Pref("lockoutUntil", 0L)   // wall-clock time
    var lockoutElapsed by Pref("lockoutElapsed", 0L)
    var lockoutBoot by Pref("lockoutBoot", -1)

    // Lock screen behaviour
    var smartTheme by Pref("smartTheme", true)
    var scrambleKeys by Pref("scrambleKeys", false)
    var hidePresses by Pref("hidePresses", false)
    var invisiblePattern by Pref("invisiblePattern", false)
    var vibrateTouch by Pref("vibrateTouch", true)
    var vibrateWrong by Pref("vibrateWrong", true)
    var autoBiometric by Pref("autoBiometric", true)

    // Appearance and disguise
    var themeMode by Pref("themeMode", 1)          // 0 system, 1 dark, 2 light
    var lockTheme by Pref("lockTheme", 0)
    var customColour by Pref("customColour", 0xFF12305F.toInt())
    var secureScreens by Pref("secureScreens", true)
    var privateClipboardPreview by Pref("privateClipboardPreview", true)
    var retainDays by Pref("retainDays", 0)
    var keepNotificationText by Pref("keepNotificationText", false)
    var showUsageStats by Pref("showUsageStats", false)
    var disguiseIcon by Pref("disguiseIcon", false)

    // Per-app rules
    val rules = mutableStateMapOf<String, AppRule>()

    fun rule(pkg: String): AppRule = rules[pkg] ?: AppRule()

    fun setRule(pkg: String, rule: AppRule) {
        if (rule == AppRule()) rules.remove(pkg) else rules[pkg] = rule
        val o = JSONObject()
        for ((k, v) in rules) {
            o.put(k, JSONObject().put("r", v.relock).put("d", v.delaySec).put("f", v.fakeCrash).put("n", v.notif))
        }
        sp.edit().putString("rules", o.toString()).apply()
    }

    private fun loadRules() {
        try {
            val o = JSONObject(sp.getString("rules", "{}") ?: "{}")
            for (k in o.keys()) {
                val v = o.getJSONObject(k)
                rules[k] = AppRule(v.optInt("r", -1), v.optInt("d", 60), v.optBoolean("f", false), v.optInt("n", 0))
            }
        } catch (_: Exception) {
        }
    }

    fun setLocked(pkg: String, on: Boolean) {
        locked = if (on) locked + pkg else locked - pkg
    }
}
