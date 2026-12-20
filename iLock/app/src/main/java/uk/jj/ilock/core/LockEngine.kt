// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.core

/** When an unlocked app locks again. */
object Relock {
    const val IMMEDIATE = 0   // as soon as you leave the app
    const val DELAY = 1       // after being away for a set time
    const val SCREEN_OFF = 2  // when the screen turns off
}

data class RelockRule(val mode: Int, val delayMs: Long)

/** Everything the engine needs to know about the user's settings. */
interface EngineConfig {
    val masterOn: Boolean
    fun isProtected(pkg: String): Boolean
    fun ruleFor(pkg: String): RelockRule
    /** True when iLock should stand down for this app right now (pause, safe time window). */
    fun standDown(pkg: String): Boolean
}

/**
 * Decides whether the app that has just come to the front needs the lock screen.
 * Pure logic: no Android classes, so it is covered by unit tests.
 */
class LockEngine(private val cfg: EngineConfig, private val clock: () -> Long) {

    private class Session(var leftAt: Long?)

    private val sessions = HashMap<String, Session>()

    var foreground: String? = null
        private set

    /** Call whenever a different app comes to the front. Returns true if it must be locked now. */
    fun onForeground(pkg: String): Boolean {
        val now = clock()
        val prev = foreground
        if (prev != null && prev != pkg) markLeft(prev, now)
        foreground = pkg
        return needsLock(pkg)
    }

    fun needsLock(pkg: String): Boolean {
        if (!cfg.masterOn || !cfg.isProtected(pkg) || cfg.standDown(pkg)) return false
        val s = sessions[pkg] ?: return true
        val left = s.leftAt
        if (left == null) return false
        val rule = cfg.ruleFor(pkg)
        val expired = when (rule.mode) {
            Relock.IMMEDIATE -> true
            Relock.DELAY -> clock() - left >= rule.delayMs
            else -> false
        }
        return if (expired) {
            sessions.remove(pkg)
            true
        } else {
            if (foreground == pkg) s.leftAt = null
            false
        }
    }

    fun onUnlocked(pkg: String) {
        sessions[pkg] = Session(if (foreground == pkg || foreground == null) null else clock())
    }

    fun onScreenOff() {
        val now = clock()
        val it = sessions.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            when (cfg.ruleFor(e.key).mode) {
                Relock.DELAY -> if (e.value.leftAt == null) e.value.leftAt = now
                else -> it.remove()
            }
        }
    }

    /** Forget every unlock, so each protected app asks for the code again. */
    fun lockAllNow() = sessions.clear()

    fun isUnlocked(pkg: String): Boolean = sessions.containsKey(pkg)

    private fun markLeft(pkg: String, now: Long) {
        val s = sessions[pkg] ?: return
        if (cfg.ruleFor(pkg).mode == Relock.IMMEDIATE) sessions.remove(pkg)
        else if (s.leftAt == null) s.leftAt = now
    }
}

/** Waits that grow after repeated wrong codes: 30 seconds, 1 minute, then 5 minutes. */
object Lockout {
    fun delayMs(level: Int): Long = when {
        level <= 0 -> 30_000L
        level == 1 -> 60_000L
        else -> 300_000L
    }
}

/** True when minute-of-day [now] falls inside a window that may wrap past midnight. */
fun inWindow(now: Int, start: Int, end: Int): Boolean =
    if (start == end) false
    else if (start < end) now in start until end
    else now >= start || now < end
