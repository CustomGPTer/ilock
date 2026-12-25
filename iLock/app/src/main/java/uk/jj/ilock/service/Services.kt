// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.service

import uk.jj.ilock.Str
import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.admin.DeviceAdminReceiver
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import uk.jj.ilock.R
import uk.jj.ilock.data.AppRepo
import uk.jj.ilock.data.NotifLog
import uk.jj.ilock.data.NotifMode
import uk.jj.ilock.data.Store
import uk.jj.ilock.ui.MainActivity

/** Main detection route: Android tells this service the moment a different screen comes to the front. */
class GuardAccessibilityService : AccessibilityService() {
    private val isActivity = HashMap<String, Boolean>()

    override fun onServiceConnected() {
        Guard.init(this)
        Guard.a11y = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: return
        // Only full screens count. Pop-ups, keyboards and the notification shade are not a change of app.
        val key = "$pkg/$cls"
        val real = isActivity.getOrPut(key) {
            if (isActivity.size > 400) isActivity.clear()
            try {
                packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
        if (real) Guard.onForeground(pkg, cls)
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        Guard.a11y = null
        Guard.ensureRunning()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (Guard.a11y === this) Guard.a11y = null
        super.onDestroy()
    }
}

/** Fallback detection route: checks a few times a second which app was opened last, using usage access. */
class WatchService : Service() {
    companion object {
        @Volatile var running = false
            private set

        fun notification(ctx: Context): Notification {
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            return NotificationCompat.Builder(ctx, Guard.CH_STATUS)
                .setSmallIcon(R.drawable.ic_lock_small)
                .setContentTitle(Str.t(R.string.ilock_is_protecting_your_apps))
                .setOngoing(true)
                .setContentIntent(open)
                .build()
        }
    }
    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private val main = Handler(Looper.getMainLooper())
    private var lastEvent = 0L

    private val poll = object : Runnable {
        override fun run() {
            val interactive = (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
            if (Guard.a11y != null || !Store.masterOn || !uk.jj.ilock.data.Perms.usage(this@WatchService) || !uk.jj.ilock.data.Perms.overlay(this@WatchService)) {
                running = false
                main.post { stopSelf() }
                return
            }
            if (interactive) tick()
            handler.postDelayed(this, if (interactive) 300L else 1500L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Guard.init(this)
        val n: Notification = notification(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                ServiceCompat.startForeground(this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1, n)
            }
        } catch (_: Exception) {
            stopSelf()
            return
        }
        thread = HandlerThread("ilock-watch").apply { start() }
        handler = Handler(thread.looper)
        running = true
        lastEvent = System.currentTimeMillis() - 2000
        handler.post(poll)
    }

    private fun tick() {
        try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(lastEvent - 500, now + 500)
            val e = UsageEvents.Event()
            var pkg: String? = null
            var cls: String? = null
            var newest = lastEvent
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED && e.timeStamp > lastEvent) {
                    pkg = e.packageName
                    cls = e.className
                    if (e.timeStamp > newest) newest = e.timeStamp
                }
            }
            lastEvent = newest
            val p = pkg ?: return
            val c = cls
            main.post { Guard.onForeground(p, c) }
        } catch (_: Exception) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        if (::thread.isInitialized) thread.quitSafely()
        super.onDestroy()
    }
}

/** Notification privacy for locked apps: mask or hide, and keep the original in the iLock log. */
class NotifGuardService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName
        if (pkg == packageName || !Store.setupDone || !Store.masterOn || pkg !in Store.locked) return
        val mode = Store.rule(pkg).notif
        if (mode == NotifMode.OFF) return
        val n = sbn.notification
        if (sbn.isOngoing || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return
        if (n.category == Notification.CATEGORY_CALL) return
        val summary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
        if (!summary) {
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))
                ?.toString().orEmpty()
            if (title.isNotEmpty() || text.isNotEmpty()) NotifLog.add(pkg, title, text)
        }
        try {
            cancelNotification(sbn.key)
        } catch (_: Exception) {
        }
        if (mode == NotifMode.MASK && !summary) postMask(pkg)
    }

    private fun postMask(pkg: String) {
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        val pi = launch?.let {
            PendingIntent.getActivity(this, pkg.hashCode(), it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val masked = NotificationCompat.Builder(this, Guard.CH_MASKED)
            .setSmallIcon(R.drawable.ic_lock_small)
            .setContentTitle(AppRepo.label(this, pkg))
            .setContentText(Str.t(R.string.new_notification_unlock_to_read_it))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
        try {
            getSystemService(NotificationManager::class.java).notify("mask", pkg.hashCode(), masked)
        } catch (_: SecurityException) {
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Guard.init(ctx)
        Guard.ensureRunningSoon()
    }
}

/** Handles the "Lock" button on the new-app notification. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION_LOCK_APP) return
        val pkg = intent.getStringExtra("pkg") ?: return
        Store.setLocked(pkg, true)
        ctx.getSystemService(NotificationManager::class.java).cancel(pkg.hashCode())
    }

    companion object {
        const val ACTION_LOCK_APP = "uk.jj.ilock.LOCK_APP"
    }
}

/** Device admin is used for one thing only: Android will not uninstall an app while it is an active admin. */
class AdminReceiver : DeviceAdminReceiver()
