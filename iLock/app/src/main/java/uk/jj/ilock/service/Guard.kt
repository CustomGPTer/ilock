// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.service

import uk.jj.ilock.Str
import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import uk.jj.ilock.R
import uk.jj.ilock.core.LockEngine
import uk.jj.ilock.data.AppRepo
import uk.jj.ilock.data.Perms
import uk.jj.ilock.data.Rules
import uk.jj.ilock.data.Store
import uk.jj.ilock.ui.LockActivity

/**
 * The centre of the locker. Both ways of spotting the app in front (accessibility service and the
 * usage-access fallback) report here, and this decides whether to put the lock screen up.
 */
object Guard {
    const val CH_STATUS = "status"
    const val CH_NEW_APPS = "new_apps"
    const val CH_MASKED = "masked"

    lateinit var app: Context
        private set
    val engine = LockEngine(Rules) { SystemClock.elapsedRealtime() }

    @Volatile
    var a11y: AccessibilityService? = null

    /** The app the lock screen is currently showing for, or null when no lock screen is up. */
    @Volatile
    var lockVisiblePkg: String? = null

    private val main = Handler(Looper.getMainLooper())
    private var curtain: View? = null
    private var curtainWm: WindowManager? = null
    private val dropCurtain = Runnable { hideCurtain() }
    private var lockClass = ""

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        lockClass = LockActivity::class.java.name
        Rules.init(app)
        createChannels()
        registerReceivers()
    }

    private fun createChannels() {
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, Str.t(R.string.protection_status), NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) }
        )
        nm.createNotificationChannel(NotificationChannel(CH_NEW_APPS, Str.t(R.string.new_app_installed), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(
            NotificationChannel(CH_MASKED, Str.t(R.string.hidden_notification_alerts), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    /** After another language is picked: the notification channels, the ongoing notification, the widget and the tile. */
    fun languageChanged() {
        if (!::app.isInitialized) return
        createChannels()
        if (WatchService.running) try {
            app.getSystemService(NotificationManager::class.java).notify(1, WatchService.notification(app))
        } catch (_: SecurityException) {
        }
        Quick.refresh(app)
    }

    private fun registerReceivers() {
        val screen = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_SCREEN_OFF -> engine.onScreenOff()
                    Intent.ACTION_USER_PRESENT -> recheck()
                    Intent.ACTION_SCREEN_ON -> {
                        val km = c.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                        if (!km.isKeyguardLocked) recheck()
                    }
                }
            }
        }
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(app, screen, f, ContextCompat.RECEIVER_NOT_EXPORTED)

        val added = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                val pkg = i.data?.schemeSpecificPart ?: return
                offerToLock(pkg)
            }
        }
        val pf = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") }
        ContextCompat.registerReceiver(app, added, pf, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** Reported by the accessibility service or the usage-access watcher, on the main thread. */
    fun onForeground(pkg: String, cls: String?) {
        if (pkg == app.packageName && cls == lockClass) return
        if (cls != null && cls.startsWith("com.android.incallui")) return
        if (pkg in Rules.TRANSIENT && !Store.handoverOn) return
        if (engine.onForeground(pkg) && lockVisiblePkg != pkg) showLock(pkg)
    }

    fun recheck() {
        val fg = engine.foreground ?: return
        if (fg != app.packageName && engine.needsLock(fg) && lockVisiblePkg != fg) showLock(fg)
    }

    /** Re-lock everything now. Used by the widget, the tile and the Home screen. */
    fun lockNow() {
        engine.lockAllNow()
        recheck()
    }

    fun showLock(pkg: String) {
        if (lockVisiblePkg == null) showCurtain()
        try {
            // Started from the accessibility service when it is running: Android always lets that
            // service open a screen over another app.
            (a11y ?: app).startActivity(LockActivity.intent(app, pkg))
        } catch (_: Exception) {
            hideCurtain()
        }
    }

    /**
     * A plain cover put over the screen the instant a locked app appears, so none of it shows
     * while the lock screen opens. It is taken away as soon as the lock screen is up.
     */
    private fun showCurtain() {
        if (curtain != null) {
            main.removeCallbacks(dropCurtain)
            main.postDelayed(dropCurtain, 2000)
            return
        }
        val svc = a11y
        val ctx: Context
        val type: Int
        if (svc != null) {
            ctx = svc
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else if (Perms.overlay(app)) {
            ctx = app
            type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else return
        try {
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val v = FrameLayout(ctx).apply {
                setBackgroundColor(Color.rgb(10, 14, 20))
                val size = (72 * resources.displayMetrics.density).toInt()
                addView(
                    ImageView(ctx).apply { setImageResource(R.drawable.ic_lock_small) },
                    FrameLayout.LayoutParams(size, size, Gravity.CENTER),
                )
            }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE,
            )
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            wm.addView(v, lp)
            curtain = v
            curtainWm = wm
            main.postDelayed(dropCurtain, 2000)
        } catch (_: Exception) {
            curtain = null
            curtainWm = null
        }
    }

    fun hideCurtainSoon() {
        main.removeCallbacks(dropCurtain)
        main.postDelayed(dropCurtain, 120)
    }

    private fun hideCurtain() {
        main.removeCallbacks(dropCurtain)
        val v = curtain ?: return
        try {
            curtainWm?.removeViewImmediate(v)
        } catch (_: Exception) {
        }
        curtain = null
        curtainWm = null
    }

    /** Starts the usage-access watcher when the accessibility service is not doing the job. */
    fun ensureRunning() {
        if (!Store.setupDone || !Store.masterOn) return
        if (a11y != null) return
        // The fallback needs both: usage access to see the app, and the overlay permission to be
        // allowed to open the lock screen from the background.
        if (!Perms.usage(app) || !Perms.overlay(app)) return
        try {
            ContextCompat.startForegroundService(app, Intent(app, WatchService::class.java))
        } catch (_: Exception) {
        }
    }

    /** Gives the accessibility service a moment to connect before falling back to the watcher. */
    fun ensureRunningSoon() {
        main.postDelayed({ ensureRunning() }, 2500)
    }

    private fun offerToLock(pkg: String) {
        if (!Store.setupDone || !Store.offerNewApps || pkg in Store.locked || !Perms.notifications(app)) return
        if (app.packageManager.getLaunchIntentForPackage(pkg) == null) return
        val label = AppRepo.label(app, pkg)
        val lock = PendingIntent.getBroadcast(
            app, pkg.hashCode(),
            Intent(app, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_LOCK_APP).putExtra("pkg", pkg),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(app, CH_NEW_APPS)
            .setSmallIcon(R.drawable.ic_lock_small)
            .setContentTitle(Str.f(R.string.lock, label))
            .setContentText(Str.f(R.string.was_just_installed_tap_lock_to, label))
            .setAutoCancel(true)
            .addAction(0, Str.t(R.string.lock_2), lock)
            .build()
        try {
            app.getSystemService(NotificationManager::class.java).notify(pkg.hashCode(), n)
        } catch (_: SecurityException) {
        }
    }
}
