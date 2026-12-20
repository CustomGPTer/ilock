// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.data

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.telecom.TelecomManager
import uk.jj.ilock.core.EngineConfig
import uk.jj.ilock.core.Hasher
import uk.jj.ilock.core.Lockout
import uk.jj.ilock.core.RelockRule
import uk.jj.ilock.core.inWindow
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns the saved settings into answers for the lock engine. */
object Rules : EngineConfig {
    val SETTINGS_PKGS = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller",
    )
    val STORE_PKGS = setOf("com.android.vending", "com.sec.android.app.samsungapps")

    /** System pop-up screens (share sheet, permission prompts). Showing one is not "leaving" the app. */
    val TRANSIENT = setOf(
        "android", "com.android.systemui",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.samsung.android.permissioncontroller", "com.android.intentresolver",
    )

    private var own = "uk.jj.ilock"
    private var essentials: Set<String> = emptySet()

    /** While iLock itself has sent you to Settings to grant something, Settings is not locked. */
    @Volatile
    var graceUntil = 0L

    fun init(ctx: Context) {
        own = ctx.packageName
        val pm = ctx.packageManager
        val homes = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }
        val dialer = try {
            (ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).defaultDialerPackage
        } catch (_: Exception) {
            null
        }
        essentials = (homes + listOfNotNull(dialer) + listOf(
            own, "android", "com.android.systemui",
            "com.android.incallui", "com.samsung.android.incallui",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.samsung.android.permissioncontroller", "com.android.emergency",
        )).toSet()
    }

    fun startGrace(ms: Long = 90_000) {
        graceUntil = SystemClock.elapsedRealtime() + ms
    }

    fun inGrace(): Boolean = SystemClock.elapsedRealtime() < graceUntil

    override val masterOn: Boolean get() = Store.setupDone && Store.masterOn

    override fun isProtected(pkg: String): Boolean {
        if (pkg == own) return false
        if (Store.handoverOn) return pkg !in essentials && pkg !in Store.handoverAllowed
        if (pkg in Store.locked) return true
        if (Store.quickOn && pkg in Store.quickGroup) return true
        if (inGrace()) return false
        if (Store.tamperSettings && pkg in SETTINGS_PKGS) return true
        if (Store.tamperStores && pkg in STORE_PKGS) return true
        return false
    }

    override fun ruleFor(pkg: String): RelockRule {
        val r = Store.rule(pkg)
        return if (r.relock >= 0) RelockRule(r.relock, r.delaySec * 1000L)
        else RelockRule(Store.relockMode, Store.relockDelaySec * 1000L)
    }

    override fun standDown(pkg: String): Boolean {
        if (Store.handoverOn) return false
        if (Store.quickOn && pkg in Store.quickGroup) return false
        if (Store.pauseUntil > System.currentTimeMillis()) return true
        if (Store.safeWindowOn) {
            val c = Calendar.getInstance()
            val minute = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
            if (inWindow(minute, Store.safeStartMin, Store.safeEndMin)) return true
        }
        return false
    }

    fun paused(): Boolean = Store.pauseUntil > System.currentTimeMillis()
}

/** Checking codes and counting wrong attempts. */
object Auth {
    class Fail(val count: Int, val thresholdHit: Boolean)

    suspend fun check(input: String): Boolean = withContext(Dispatchers.Default) {
        val salt = Store.credSalt
        val hash = Store.credHash
        val matches = Hasher.matches(input, salt, hash)
        if (matches && Hasher.needsUpgrade(hash)) {
            val upgraded = Hasher.hash(input, salt)
            withContext(Dispatchers.Main) { if (Store.credHash == hash) runCatching { Store.saveCredential(Store.credType, Store.credLen, salt, upgraded) } }
        }
        matches
    }

    suspend fun checkRecovery(input: String): Boolean = withContext(Dispatchers.Default) {
        val normalized = Hasher.normaliseRecovery(input); val salt = Store.recoverySalt; val hash = Store.recoveryHash
        val matched = Hasher.matches(normalized, salt, hash)
        if (matched && Hasher.needsUpgrade(hash)) { val upgraded = Hasher.hash(normalized, salt); withContext(Dispatchers.Main) { if (Store.recoveryHash == hash) Store.recoveryHash = upgraded } }
        matched
    }

    suspend fun checkAnswer(input: String): Boolean = withContext(Dispatchers.Default) {
        val normalized = Hasher.normaliseAnswer(input); val salt = Store.secSalt; val hash = Store.secHash
        val matched = Hasher.matches(normalized, salt, hash)
        if (matched && Hasher.needsUpgrade(hash)) { val upgraded = Hasher.hash(normalized, salt); withContext(Dispatchers.Main) { if (Store.secHash == hash) Store.secHash = upgraded } }
        matched
    }

    suspend fun setCredential(type: Int, length: Int, secret: String) {
        val salt = Hasher.newSalt()
        val hash = withContext(Dispatchers.Default) { Hasher.hash(secret, salt) }
        Store.saveCredential(type, length, salt, hash)
    }

    /** Generates a draft; the old code stays valid until the owner confirms the replacement. */
    fun newRecoveryCode(): String = Hasher.newRecoveryCode()

    suspend fun confirmRecovery(code: String, question: String, answer: String) {
        val salt = Hasher.newSalt()
        val answerSalt = if (question.isBlank() || answer.isBlank()) "" else Hasher.newSalt()
        val hashes = withContext(Dispatchers.Default) { Hasher.hash(Hasher.normaliseRecovery(code), salt) to if (answerSalt.isEmpty()) "" else Hasher.hash(Hasher.normaliseAnswer(answer), answerSalt) }
        Store.saveRecovery(salt, hashes.first, if (answerSalt.isEmpty()) "" else question, answerSalt, hashes.second)
    }

    fun setSecurityQuestion(question: String, answer: String) {
        if (question.isBlank() || answer.isBlank()) {
            Store.secQuestion = ""; Store.secHash = ""; Store.secSalt = ""
            return
        }
        val salt = Hasher.newSalt()
        Store.secSalt = salt
        Store.secHash = Hasher.hash(Hasher.normaliseAnswer(answer), salt)
        Store.secQuestion = question
    }

    fun onSuccess() {
        Store.failCount = 0
        Store.lockoutUntil = 0L
        Store.lockoutElapsed = 0L
    }

    fun onFail(): Fail {
        val n = Store.failCount + 1
        Store.failCount = n
        val t = Store.attemptThreshold.coerceAtLeast(1)
        val hit = n % t == 0
        if (hit) {
            val wait = Lockout.delayMs(n / t - 1)
            Store.lockoutUntil = System.currentTimeMillis() + wait
            Store.lockoutElapsed = SystemClock.elapsedRealtime() + wait
            Store.lockoutBoot = bootCount()
        }
        return Fail(n, hit)
    }

    private val currentBoot by lazy { runCatching { android.provider.Settings.Global.getInt(Store.context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1) }
    private fun bootCount(): Int = currentBoot

    fun lockoutRemainingMs(): Long = if (Store.lockoutElapsed > 0 && Store.lockoutBoot >= 0 && Store.lockoutBoot == bootCount()) {
        (Store.lockoutElapsed - SystemClock.elapsedRealtime()).coerceIn(0, 300_000)
    } else (Store.lockoutUntil - System.currentTimeMillis()).coerceIn(0, 300_000)
}
