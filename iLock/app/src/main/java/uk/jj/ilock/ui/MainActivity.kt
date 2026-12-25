// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import uk.jj.ilock.Str
import uk.jj.ilock.R
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import uk.jj.ilock.data.AppRepo
import uk.jj.ilock.data.Event
import uk.jj.ilock.data.EventLog
import uk.jj.ilock.data.Rules
import uk.jj.ilock.data.Store
import uk.jj.ilock.service.Guard
import uk.jj.ilock.service.Intruder

/** One-time, in-memory permission to choose a new code after a successful recovery. */
object Session {
    @Volatile
    var resetGranted = false
}

class MainActivity : FragmentActivity() {
    override fun attachBaseContext(base: Context) { super.attachBaseContext(base); Str.apply(this) }

    private var backupPhrase: String? = null
    private val exportBackup = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val phrase = backupPhrase; backupPhrase = null
        if (uri != null && phrase != null) lifecycleScope.launch {
            try {
                val snap = uk.jj.ilock.data.SettingsBackup.snapshot()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { uk.jj.ilock.data.SettingsBackup.write(this@MainActivity, uri, phrase, snap) }
                android.widget.Toast.makeText(this@MainActivity, Str.t(R.string.encrypted_backup_saved), android.widget.Toast.LENGTH_LONG).show()
            } catch (_: Exception) { android.widget.Toast.makeText(this@MainActivity, Str.t(R.string.could_not_save_backup), android.widget.Toast.LENGTH_LONG).show() }
        }
    }
    private val importBackup = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        val phrase = backupPhrase; backupPhrase = null
        if (uri != null && phrase != null) lifecycleScope.launch {
            try {
                val record = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { uk.jj.ilock.data.SettingsBackup.read(this@MainActivity, uri, phrase) }
                uk.jj.ilock.data.SettingsBackup.restore(record)
                android.widget.Toast.makeText(this@MainActivity, Str.t(R.string.settings_restored), android.widget.Toast.LENGTH_LONG).show()
            } catch (_: Exception) { android.widget.Toast.makeText(this@MainActivity, Str.t(R.string.invalid_backup_wrong_password_or_unavailable), android.widget.Toast.LENGTH_LONG).show() }
        }
    }
    fun beginBackup(phrase: String, exporting: Boolean) {
        if (!authed || phrase.length < 12) return
        backupPhrase = phrase
        if (exporting) exportBackup.launch("iLock-settings.ILOCK") else importBackup.launch(arrayOf("application/octet-stream", "*/*"))
    }
    var authed by mutableStateOf(false)
    private var resetting by mutableStateOf(false)
    private var recovering by mutableStateOf(false)
    var resumeTick by mutableIntStateOf(0)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Store.secureScreens) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        takeReset()
        // Animated opening on a cold start, only when iLock shows its own name and icon (never while disguised as Calculator).
        val firstStart = savedInstanceState == null && !openingOff && !Store.disguiseIcon
        setContent {
            var opening by rememberSaveable { mutableStateOf(firstStart) }
            ILockTheme {
                // Status-bar icons follow the screen that is showing, not the phone's own theme.
                val darkBars = isDark() || !Store.setupDone || (!authed && !resetting)
                LaunchedEffect(darkBars) {
                    val style = if (darkBars) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(style, style)
                }
                LaunchedEffect(Store.secureScreens, authed, recovering, resetting) {
                    val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
                    if (Store.secureScreens && (!authed || recovering || resetting)) window.addFlags(flag) else window.clearFlags(flag)
                }
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    when {
                        !Store.setupDone -> Onboarding(this@MainActivity) { authed = true }
                        resetting -> CodeSetupFlow(title = Str.t(R.string.choose_a_new_code), onBack = null) { resetting = false }
                        recovering -> RecoveryPanel(
                            onBack = { recovering = false },
                            onRecovered = {
                                EventLog.add(Event.RECOVERY, packageName)
                                recovering = false
                                authed = true
                                resetting = true
                            },
                            onFailed = { f -> ownFail(f.thresholdHit) },
                        )
                        !authed -> ILockTheme(forceDark = true) {
                            LockScreen(
                                title = "iLock",
                                pkg = null,
                                biometric = Store.biometric && biometricReady(this@MainActivity),
                                onBiometric = { showBiometric(this@MainActivity, Str.t(R.string.unlock_ilock)) { authed = true } },
                                onForgot = { recovering = true },
                                onVerified = { authed = true },
                                onFailed = { f -> ownFail(f.thresholdHit) },
                            )
                        }
                        else -> MainShell(this@MainActivity)
                    }
                    if (opening) uk.jj.ilock.OpeningScreen("iLock", Str.t(R.string.privacy_by_design_offline_protection), Tone.Ink, androidx.compose.ui.graphics.Color.White,
                        Tone.Blue, androidx.compose.ui.graphics.Color(0xFF326BCE), onFinished = { opening = false })
                }
            }
        }
    }

    private fun ownFail(thresholdHit: Boolean) {
        EventLog.add(Event.FAIL, packageName)
        if (thresholdHit) { EventLog.add(Event.LOCKOUT, packageName); Intruder.capture(this, packageName) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeReset()
    }

    private fun takeReset() {
        if (Session.resetGranted) {
            Session.resetGranted = false
            authed = true
            resetting = true
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
        Guard.ensureRunningSoon()
        lifecycleScope.launch { AppRepo.refresh(this@MainActivity) }
    }

    override fun onStop() {
        super.onStop()
        // Leaving iLock locks it again, unless iLock itself sent you to Settings to grant something.
        if (!isChangingConfigurations && !Rules.inGrace() && Store.setupDone) {
            authed = false
            recovering = false
        }
    }

    companion object {
        @JvmStatic var openingOff = false

        fun resetIntent(ctx: Context): Intent {
            Session.resetGranted = true
            return Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        /** Swaps the home-screen icon between iLock and a plain "Calculator". */
        fun applyDisguise(ctx: Context, on: Boolean) {
            val pm = ctx.packageManager
            val normal = ComponentName(ctx, "uk.jj.ilock.Launcher")
            val calc = ComponentName(ctx, "uk.jj.ilock.Calculator")
            val en = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            val dis = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            pm.setComponentEnabledSetting(if (on) calc else normal, en, PackageManager.DONT_KILL_APP)
            pm.setComponentEnabledSetting(if (on) normal else calc, dis, PackageManager.DONT_KILL_APP)
        }
    }
}

@Composable
fun MainShell(activity: MainActivity) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sub by rememberSaveable { mutableStateOf("") }

    BackHandler(enabled = sub.isNotEmpty() || tab != 0) {
        if (sub.isNotEmpty()) sub = "" else tab = 0
    }

    if (sub == "perms") {
        PermissionScreen(activity, onBack = { sub = "" })
        return
    }
    if (sub == "code") {
        CodeSetupFlow(title = Str.t(R.string.change_your_code), onBack = { sub = "" }) { sub = "" }
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                val items = listOf(
                    R.string.tab_home to Icons.Rounded.Shield,
                    R.string.nav_apps to Icons.Rounded.Apps,
                    R.string.tab_activity to Icons.Rounded.History,
                    R.string.nav_settings to Icons.Rounded.Settings,
                )
                items.forEachIndexed { i, (name, icon) ->
                    val label = Str.t(name)
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icon, label) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
          Box(Modifier.widthIn(max = 820.dp).fillMaxSize()) {
            when (tab) {
                0 -> HomeTab(activity, onOpenPerms = { sub = "perms" }, onOpenApps = { tab = 1 }, onOpenActivity = { tab = 2 })
                1 -> AppsTab(activity)
                2 -> ActivityTab()
                else -> SettingsTab(activity, onOpenPerms = { sub = "perms" }, onChangeCode = { sub = "code" })
            }
          }
        }
    }
}
