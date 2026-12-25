// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import uk.jj.ilock.Str
import uk.jj.ilock.R
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import uk.jj.ilock.data.AppRepo
import uk.jj.ilock.data.Auth
import uk.jj.ilock.data.Event
import uk.jj.ilock.data.EventLog
import uk.jj.ilock.data.Store
import uk.jj.ilock.service.Guard
import uk.jj.ilock.service.Intruder
import uk.jj.ilock.service.Quick

/** The lock screen shown over a locked app. Also used to switch Quick Lock off from the widget or tile. */
class LockActivity : FragmentActivity() {
    override fun attachBaseContext(base: Context) { super.attachBaseContext(base); Str.apply(this) }

    private var pkg by mutableStateOf("")
    private var action by mutableStateOf("")
    private var cover by mutableStateOf(false)
    private var recovering by mutableStateOf(false)
    private var done = false
    private var bioAt = 0L
    private var autoBioPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (Store.secureScreens) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        read(intent, fresh = true)
        onBackPressedDispatcher.addCallback(this) {
            if (recovering) recovering = false else leave()
        }
        setContent {
            ILockTheme(forceDark = true) {
                val own = pkg == packageName
                val label = if (own) "iLock" else AppRepo.label(this, pkg)
                when {
                    recovering -> RecoveryPanel(
                        onBack = { recovering = false },
                        onRecovered = {
                            EventLog.add(Event.RECOVERY, pkg)
                            done = true
                            startActivity(MainActivity.resetIntent(this))
                            finish()
                        },
                        onFailed = ::failed,
                    )
                    cover -> FakeCrash(label, onClose = ::leave, onReveal = { cover = false; autoBio() })
                    else -> LockScreen(
                        title = if (action == ACTION_QUICK_OFF) Str.t(R.string.turn_off_quick_lock) else label,
                        pkg = if (own) null else pkg,
                        biometric = Store.biometric && biometricReady(this),
                        onBiometric = ::bio,
                        onForgot = { recovering = true },
                        onVerified = ::verified,
                        onFailed = ::failed,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        read(intent, fresh = false)
    }

    private fun read(i: Intent, fresh: Boolean) {
        val p = i.getStringExtra(EXTRA_PKG) ?: packageName
        val a = i.getStringExtra(EXTRA_ACTION) ?: ""
        // The same app asking again (it opened another of its own screens) must not restart the lock.
        if (!fresh && !done && p == pkg && a == action) return
        pkg = p
        action = a
        done = false
        recovering = false
        cover = action.isEmpty() && pkg != packageName && Store.rule(pkg).fakeCrash
        autoBioPending = !cover
    }

    override fun onResume() {
        super.onResume()
        Guard.lockVisiblePkg = if (action.isEmpty()) pkg else null
        Guard.hideCurtainSoon()
        if (autoBioPending) {
            autoBioPending = false
            window.decorView.post { autoBio() }
        }
    }

    private fun autoBio() {
        if (Store.autoBiometric && Store.biometric && biometricReady(this) && !isFinishing) bio()
    }

    private fun bio() {
        bioAt = SystemClock.elapsedRealtime()
        val name = if (pkg == packageName) "iLock" else AppRepo.label(this, pkg)
        showBiometric(this, Str.f(R.string.unlock, name), ::verified)
    }

    private fun verified() {
        if (done) return
        done = true
        if (action == ACTION_QUICK_OFF) {
            Quick.turnOff(this)
        } else {
            Guard.engine.onUnlocked(pkg)
            EventLog.add(Event.UNLOCK, pkg)
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    private fun failed(f: Auth.Fail) {
        EventLog.add(Event.FAIL, pkg)
        if (f.thresholdHit) { EventLog.add(Event.LOCKOUT, pkg); Intruder.capture(this, pkg) }
    }

    /** Back or "Close app": go to the home screen so the locked app is never shown. */
    private fun leave() {
        done = true
        try {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
        finish()
    }

    override fun onPause() {
        Guard.lockVisiblePkg = null
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        // Leaving by the Home button closes the lock screen; it comes back when the app is opened again.
        val bioRecent = SystemClock.elapsedRealtime() - bioAt < 30_000
        if (!done && !isChangingConfigurations && !bioRecent) finish()
    }

    companion object {
        const val EXTRA_PKG = "pkg"
        const val EXTRA_ACTION = "action"
        const val ACTION_QUICK_OFF = "quick_off"

        fun intent(ctx: Context, pkg: String, action: String = ""): Intent =
            Intent(ctx, LockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(EXTRA_PKG, pkg)
                .putExtra(EXTRA_ACTION, action)
    }
}
