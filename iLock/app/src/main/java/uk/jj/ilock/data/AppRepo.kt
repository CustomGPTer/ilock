// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppInfo(val pkg: String, val label: String)

/** The list of apps on the phone that can be opened, with cached icons and colours. */
object AppRepo {
    val apps = mutableStateListOf<AppInfo>()
    var generation by mutableIntStateOf(0)
        private set
    private val icons = LruCache<String, Bitmap>(250)
    private val colours = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val labels = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val updated = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private val SENSITIVE = listOf(
        "whatsapp", "messag", "mms", "telegram", "signal", "messenger", "facebook", "instagram", "snapchat",
        "tiktok", "twitter", "gallery", "photos", "gmail", "email", "outlook", "mail", "bank", "barclays",
        "natwest", "lloyds", "halifax", "hsbc", "santander", "nationwide", "monzo", "starling", "revolut",
        "paypal", "wallet", "pay", "authenticator", "drive", "dropbox", "onedrive", "files", "contacts",
        "notes", "linkedin", "tinder", "bumble", "hinge", "amazon", "ebay", "vinted", "crypto", "coinbase",
    )

    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        val launchable = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != ctx.packageName }
        var changed = false
        val list = launchable.map { pkg ->
            val stamp = try { pm.getPackageInfo(pkg, 0).lastUpdateTime } catch (_: Exception) { 0L }
            if (updated.put(pkg, stamp) != stamp) { changed = true; icons.remove(pkg); colours.remove(pkg); labels.remove(pkg) }
            AppInfo(pkg, label(ctx, pkg))
        }.sortedBy { it.label.lowercase() }
        withContext(Dispatchers.Main) {
            if (apps.toList() != list) { apps.clear(); apps.addAll(list); changed = true }
            if (changed) generation++
        }
    }

    fun label(ctx: Context, pkg: String): String = labels[pkg] ?: try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().also { labels[pkg] = it }
    } catch (_: Exception) {
        pkg
    }

    fun icon(ctx: Context, pkg: String): Bitmap? = icons.get(pkg) ?: try {
        ctx.packageManager.getApplicationIcon(pkg).toBitmap(144, 144).also { icons.put(pkg, it) }
    } catch (_: Exception) {
        null
    }

    /** The app's main colour, taken from its icon, for the smart lock screen. */
    fun colour(ctx: Context, pkg: String): Int? = colours[pkg] ?: try {
        val bmp = icon(ctx, pkg) ?: return null
        val p = Palette.from(bmp).generate()
        (p.vibrantSwatch ?: p.dominantSwatch ?: p.mutedSwatch)?.rgb?.also { colours[pkg] = it }
    } catch (_: Exception) {
        null
    }

    /** Apps that usually hold private things and are not locked yet. */
    fun suggestions(): List<AppInfo> = apps.filter { a ->
        a.pkg !in Store.locked && SENSITIVE.any { a.pkg.lowercase().contains(it) || a.label.lowercase().contains(it) }
    }

    fun category(a: AppInfo): String {
        val key = (a.pkg + " " + a.label).lowercase()
        return when {
            listOf("bank", "wallet", "paypal", "revolut", "monzo", "santander", "lloyds", "hsbc", "natwest").any { it in key } -> "Banking"
            listOf("whatsapp", "telegram", "signal", "messag", "mms").any { it in key } -> "Messaging"
            listOf("instagram", "facebook", "tiktok", "snapchat", "reddit", "linkedin").any { it in key } -> "Social"
            listOf("office", "mail", "calendar", "notes", "drive", "docs", "outlook").any { it in key } -> "Productivity"
            else -> "Other"
        }
    }
}
