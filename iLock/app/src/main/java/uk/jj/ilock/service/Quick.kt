// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.service

import uk.jj.ilock.Str
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import uk.jj.ilock.R
import uk.jj.ilock.data.Event
import uk.jj.ilock.data.EventLog
import uk.jj.ilock.data.Perms
import uk.jj.ilock.data.Store
import uk.jj.ilock.ui.LockActivity
import java.io.File

/**
 * Quick Lock: one tap on the home-screen widget or the quick-settings tile locks the apps on your
 * Quick Lock list and re-locks everything else, without opening iLock. Turning it off needs your code.
 */
object Quick {
    fun turnOn(ctx: Context, toast: Boolean = true) {
        if (!Store.setupDone) return
        Store.quickOn = true
        Guard.lockNow()
        refresh(ctx)
        if (toast) {
            val n = Store.quickGroup.size
            val msg = if (n == 0) Str.t(R.string.all_locked_apps_re_locked_add) else Str.q(R.plurals.quick_locked, n, n)
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun turnOff(ctx: Context) {
        Store.quickOn = false
        refresh(ctx)
    }

    fun offIntent(ctx: Context): Intent = LockActivity.intent(ctx, ctx.packageName, LockActivity.ACTION_QUICK_OFF)

    fun refresh(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, QuickLockWidget::class.java))
        for (id in ids) mgr.updateAppWidget(id, QuickLockWidget.views(ctx))
        try {
            TileService.requestListeningState(ctx, ComponentName(ctx, QuickTileService::class.java))
        } catch (_: Exception) {
        }
    }
}

class QuickLockWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, views(ctx))
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION_LOCK) Quick.turnOn(ctx)
    }

    companion object {
        const val ACTION_LOCK = "uk.jj.ilock.QUICK_LOCK"

        fun views(ctx: Context): RemoteViews {
            val on = Store.setupDone && Store.quickOn
            val v = RemoteViews(ctx.packageName, R.layout.widget_quick)
            v.setInt(R.id.widget_root, "setBackgroundResource", if (on) R.drawable.widget_bg_on else R.drawable.widget_bg)
            v.setTextViewText(R.id.widget_title, if (on) Str.t(R.string.w_locked) else Str.t(R.string.w_lock))
            v.setTextViewText(R.id.widget_sub, if (on) Str.t(R.string.w_tap) else Str.t(R.string.w_quick))
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pi = if (on) PendingIntent.getActivity(ctx, 1, Quick.offIntent(ctx), flags)
            else PendingIntent.getBroadcast(ctx, 2, Intent(ctx, QuickLockWidget::class.java).setAction(ACTION_LOCK), flags)
            v.setOnClickPendingIntent(R.id.widget_root, pi)
            return v
        }
    }
}

class QuickTileService : TileService() {

    override fun onStartListening() {
        val t = qsTile ?: return
        val on = Store.setupDone && Store.quickOn
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = Str.t(R.string.quick_lock)
        t.icon = Icon.createWithResource(this, R.drawable.ic_lock_small)
        t.subtitle = if (on) Str.t(R.string.on) else Str.t(R.string.off)
        t.updateTile()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        if (!Store.setupDone) return
        if (!Store.quickOn) {
            Quick.turnOn(this)
            onStartListening()
        } else {
            val i = Quick.offIntent(this)
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    startActivityAndCollapse(
                        PendingIntent.getActivity(this, 3, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    )
                } else {
                    startActivityAndCollapse(i)
                }
            } catch (_: Exception) {
            }
        }
    }
}

/** Takes one front-camera photo after repeated wrong codes and files it in the break-in log. */
object Intruder {
    fun capture(activity: FragmentActivity, pkg: String) {
        if (!Store.intruderPhoto || !Perms.camera(activity)) return
        try {
            val future = ProcessCameraProvider.getInstance(activity)
            val exec = ContextCompat.getMainExecutor(activity)
            future.addListener({
                try {
                    val provider = future.get()
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    provider.unbindAll()
                    provider.bindToLifecycle(activity, CameraSelector.DEFAULT_FRONT_CAMERA, capture)
                    val file = File(EventLog.photoDir(), "${System.currentTimeMillis()}.jpg")
                    val out = ImageCapture.OutputFileOptions.Builder(file).build()
                    capture.takePicture(out, exec, object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(r: ImageCapture.OutputFileResults) {
                            EventLog.add(Event.INTRUDER, pkg, file.name)
                            provider.unbindAll()
                        }

                        override fun onError(e: ImageCaptureException) {
                            file.delete()
                            provider.unbindAll()
                        }
                    })
                } catch (_: Exception) {
                }
            }, exec)
        } catch (_: Exception) {
        }
    }
}
