// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CameraFront
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pattern
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import uk.jj.ilock.BuildConfig
import uk.jj.ilock.data.CredType
import uk.jj.ilock.data.Perms
import uk.jj.ilock.data.Store
import uk.jj.ilock.service.Guard

private const val UPDATES_URL = uk.jj.ilock.TorusLinks.PAGE

@Composable
fun SettingsTab(activity: MainActivity, onOpenPerms: () -> Unit, onChangeCode: () -> Unit) {
    val tick = activity.resumeTick
    var bump by remember { mutableIntStateOf(0) }
    val bioReady = remember(tick) { biometricReady(activity) }
    val admin = remember(tick, bump) { Perms.admin(activity) }
    val camera = remember(tick, bump) { Perms.camera(activity) }
    val listener = remember(tick) { Perms.notifListener(activity) }
    var dialog by remember { mutableStateOf("") }
    var showRecovery by remember { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf("All") }
    fun visible(name: String) = section == "All" || section == name

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Store.intruderPhoto = granted
        if (!granted) Toast.makeText(activity, "Camera permission is needed for the intruder photo", Toast.LENGTH_LONG).show()
        bump++
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Settings")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            listOf("All", "Protection", "Appearance", "Privacy", "Help").forEach { name -> FilterChip(section == name, { section = name }, { Text(name) }) }
        }

        Panel {
            RowItem(Icons.Rounded.Security, "Protection diagnostics", "See which permissions and services are actually active", onClick = { dialog = "diagnostics" })
            RowDivider()
            RowItem(Icons.Rounded.PrivacyTip, "Privacy summary", "Review local data and retention", onClick = { dialog = "privacy" })
        }

        if (visible("Protection")) {
        SectionTitle("Security")
        Panel {
            val kind = when (Store.credType) {
                CredType.PASSWORD -> "Password"
                CredType.PATTERN -> "Pattern"
                CredType.KNOCK -> "Knock code"
                else -> if (Store.credLen > 0) "${Store.credLen}-digit PIN" else "PIN"
            }
            RowItem(Icons.Rounded.Pin, "Change code", "PIN, password, pattern or knock code", value = kind, onClick = onChangeCode)
            RowDivider()
            RowItem(
                Icons.Rounded.Key, "Recovery code and security question",
                if (Store.secQuestion.isNotEmpty()) "Recovery code saved, security question set" else "Recovery code saved, no security question",
                onClick = { dialog = "recovery" },
            )
            RowDivider()
            SwitchRow(
                Icons.Rounded.Fingerprint, "Fingerprint or face unlock",
                if (bioReady) "Unlock with what your phone already knows" else "Set up a fingerprint or face in your phone settings first",
                checked = Store.biometric && bioReady,
            ) { if (bioReady) Store.biometric = it }
            if (Store.biometric && bioReady) {
                RowDivider()
                SwitchRow(Icons.Rounded.FlashOn, "Ask for it straight away", "The fingerprint prompt opens as soon as the lock appears", checked = Store.autoBiometric) { Store.autoBiometric = it }
            }
            RowDivider()
            SwitchRow(Icons.Rounded.PowerSettingsNew, "Protection", if (Store.masterOn) "iLock is locking your apps" else "Off: nothing is locked", checked = Store.masterOn, tint = if (Store.masterOn) Tone.Green else Tone.Red) {
                if (it) {
                    Store.masterOn = true
                    Guard.ensureRunning()
                } else dialog = "master"
            }
        }

        SectionTitle("Locking")
        Panel {
            RowItem(
                Icons.Rounded.Timer, "Relock by default", "When an unlocked app asks for the code again",
                value = relockLabel(Store.relockMode, Store.relockDelaySec).removePrefix("Relocks "),
                onClick = { dialog = "relock" },
            )
            RowDivider()
            SwitchRow(Icons.Rounded.Bedtime, "Safe time window", "No locks between two times of day you choose", checked = Store.safeWindowOn) { Store.safeWindowOn = it }
            RowDivider()
            RowItem(Icons.Rounded.PauseCircle, "Pause duration", "Duration of a manual pause", value = "${Store.pauseMinutes} min", onClick = { dialog = "pause" })
            if (Store.safeWindowOn) {
                RowDivider()
                RowItem(Icons.Rounded.Schedule, "Starts", value = formatMinutes(Store.safeStartMin), onClick = { dialog = "start" })
                RowDivider()
                RowItem(Icons.Rounded.Schedule, "Ends", value = formatMinutes(Store.safeEndMin), onClick = { dialog = "end" })
            }
        }

        SectionTitle("Tamper protection")
        Panel {
            SwitchRow(Icons.Rounded.Security, "Lock Settings and uninstalling", "The Settings app and uninstall prompts ask for your code, so iLock cannot be removed or switched off", checked = Store.tamperSettings) { Store.tamperSettings = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Store, "Lock app stores", "Play Store and Galaxy Store ask for your code", checked = Store.tamperStores) { Store.tamperStores = it }
            RowDivider()
            SwitchRow(Icons.Rounded.AdminPanelSettings, "Prevent uninstall", "Android refuses to uninstall iLock until this is switched off here", checked = admin) {
                if (it) Perms.openAdmin(activity) else {
                    Perms.removeAdmin(activity)
                    bump++
                }
            }
            RowDivider()
            SwitchRow(Icons.Rounded.NewReleases, "Offer to lock new apps", "A notification with a Lock button when an app is installed", checked = Store.offerNewApps) { Store.offerNewApps = it }
        }

        SectionTitle("Wrong attempts")
        Panel {
            RowItem(
                Icons.Rounded.Warning, "Wrong tries before a wait", "Waits grow: 30 seconds, 1 minute, then 5 minutes",
                value = "${Store.attemptThreshold}", tint = Tone.Amber, onClick = { dialog = "attempts" },
            )
            RowDivider()
            SwitchRow(
                Icons.Rounded.CameraFront, "Intruder photo",
                "Photographs whoever hits that number of wrong tries. Android shows its green camera dot while it does.",
                checked = Store.intruderPhoto && camera, tint = Tone.Amber,
            ) {
                if (!it) Store.intruderPhoto = false
                else if (camera) Store.intruderPhoto = true
                else cameraLauncher.launch(Manifest.permission.CAMERA)
            }
        }
        }

        if (visible("Appearance")) {
        SectionTitle("Lock screen")
        Panel {
            RowItem(Icons.Rounded.ColorLens, "Lock screen themes", "12 premium palettes and a custom colour", value = if (Store.smartTheme) "Smart" else if (Store.lockTheme == 12) "Custom" else LOCK_PALETTES[Store.lockTheme.coerceIn(0, 11)].first, onClick = { dialog = "lockTheme" })
            RowDivider()
            SwitchRow(Icons.Rounded.ColorLens, "Match the app's colour", "The lock screen takes on the colour of the app behind it", checked = Store.smartTheme) { Store.smartTheme = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Shuffle, "Scramble the keypad", "Numbers change places each time, so smudges and watching give nothing away", checked = Store.scrambleKeys) { Store.scrambleKeys = it }
            RowDivider()
            SwitchRow(Icons.Rounded.VisibilityOff, "Hide key presses", "Keys do not light up when touched", checked = Store.hidePresses) { Store.hidePresses = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Pattern, "Hide the pattern", "No lines are drawn as you trace your pattern", checked = Store.invisiblePattern) { Store.invisiblePattern = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Vibration, "Vibrate on touch", checked = Store.vibrateTouch) { Store.vibrateTouch = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Vibration, "Vibrate on a wrong code", checked = Store.vibrateWrong) { Store.vibrateWrong = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Shield, "Private authentication screens", "Limit screenshots on password and recovery screens. Copy and paste still work.", checked = Store.secureScreens) { Store.secureScreens = it }
            RowDivider()
            SwitchRow(Icons.Rounded.VisibilityOff, "Private clipboard preview", "Hide the recovery code preview in Android. Copy and paste to other apps remain enabled.", checked = Store.privateClipboardPreview) { Store.privateClipboardPreview = it }
        }

        SectionTitle("Appearance and disguise")
        Panel {
            RowItem(Icons.Rounded.DarkMode, "Theme", value = listOf("Follow phone", "Dark", "Light")[Store.themeMode.coerceIn(0, 2)], onClick = { dialog = "theme" })
            RowDivider()
            SwitchRow(Icons.Rounded.Calculate, "Disguise as Calculator", "Changes iLock's name and icon on your home screen", checked = Store.disguiseIcon) {
                Store.disguiseIcon = it
                MainActivity.applyDisguise(activity, it)
                Toast.makeText(activity, "Your home screen may take a few seconds to update", Toast.LENGTH_LONG).show()
            }
        }
        }

        if (visible("Privacy")) {
        SectionTitle("Local data and backup")
        Panel {
            RowItem(Icons.Rounded.CloudOff, "Encrypted settings backup", "Save selected preferences to a file", onClick = { dialog = "backup" })
            RowDivider()
            RowItem(Icons.Rounded.CloudOff, "Restore settings", "Open an encrypted backup; your current code is preserved", onClick = { dialog = "restore" })
            RowDivider()
            RowItem(Icons.Rounded.Timer, "Record retention", "Automatic deletion only when you choose a duration", value = if (Store.retainDays == 0) "Until cleared" else "${Store.retainDays} days", onClick = { dialog = "retention" })
            RowDivider()
            SwitchRow(Icons.Rounded.Notifications, "Keep notification content", "Optional. Otherwise record only app name and time.", checked = Store.keepNotificationText) { value ->
                if (value) dialog = "notificationContent" else { Store.keepNotificationText = false; dialog = "redact" }
            }
            RowDivider()
            RowItem(Icons.Rounded.QueryStats, "Device statistics", "Optional usage and aggregate network totals", onClick = { dialog = "stats" })
            RowDivider()
            RowItem(Icons.Rounded.Apps, "Clean unused app entries", "Remove selections for apps no longer installed", onClick = { dialog = "cleanup" })
            RowDivider()
            RowItem(Icons.Rounded.Warning, "Reset preferences", "Restore appearance and convenience defaults; keep your code and protected apps", tint = Tone.Amber, onClick = { dialog = "reset" })
        }
        }

        if (visible("Help")) {
        SectionTitle("More")
        Panel {
            RowItem(Icons.Rounded.Apps, "Permissions", "Check everything iLock needs is switched on", onClick = onOpenPerms)
            RowDivider()
            RowItem(Icons.Rounded.Info, "Help and troubleshooting", "Common questions and Android limitations", onClick = { dialog = "faq" })
            RowDivider()
            RowItem(
                Icons.Rounded.Notifications, "Notification access", "Needed to mask or hide notifications from locked apps",
                value = if (listener) "On" else "Off", onClick = { Perms.openNotifListener(activity) },
            )
            RowDivider()
            RowItem(Icons.Rounded.SystemUpdate, "Check for updates", "Opens the iLock page on TorusApps.com in your browser", onClick = {
                try {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UPDATES_URL)))
                } catch (_: Exception) {
                    Toast.makeText(activity, "No browser found", Toast.LENGTH_SHORT).show()
                }
            })
            RowDivider()
            RowItem(Icons.Rounded.CloudOff, "Private by design", "No internet permission. iLock does not transmit logs or credentials. Settings export is optional and user-selected.")
            RowDivider()
            RowItem(Icons.Rounded.Info, "iLock", "Version ${BuildConfig.VERSION_NAME} · ${uk.jj.ilock.TorusLinks.DEVELOPER}")
        }

        SectionTitle("About")
        Panel {
            RowItem(Icons.Rounded.Language, "Website", uk.jj.ilock.TorusLinks.PAGE.removePrefix("https://"), onClick = { openLink(activity, uk.jj.ilock.TorusLinks.PAGE) })
            RowDivider()
            RowItem(Icons.Rounded.Widgets, "More apps", "torusapps.com", onClick = { openLink(activity, uk.jj.ilock.TorusLinks.HOME) })
            RowDivider()
            RowItem(Icons.Rounded.PrivacyTip, "Privacy policy", uk.jj.ilock.TorusLinks.PRIVACY.removePrefix("https://"), onClick = { openLink(activity, uk.jj.ilock.TorusLinks.PRIVACY) })
            RowDivider()
            RowItem(Icons.Rounded.Email, "Email", uk.jj.ilock.TorusLinks.EMAIL, onClick = { openLink(activity, "mailto:" + uk.jj.ilock.TorusLinks.EMAIL) })
            RowDivider()
            RowItem(Icons.Rounded.Info, "Open source (GPL-3.0)", "View source and licence", onClick = { openLink(activity, uk.jj.ilock.TorusLinks.SOURCE) })
            RowDivider()
            RowItem(Icons.Rounded.Info, "Credit", uk.jj.ilock.TorusLinks.CREDIT)
        }
        }
        Spacer(Modifier.height(28.dp))
    }

    when (dialog) {
        "relock" -> {
            ChoiceDialog("Relock by default", RELOCK_OPTIONS.map { it.first } + "Custom interval", relockIndex(Store.relockMode, Store.relockDelaySec), onPick = { i ->
                if (i == RELOCK_OPTIONS.size) dialog = "customRelock"
                else { Store.relockMode = RELOCK_OPTIONS[i].second; if (RELOCK_OPTIONS[i].third > 0) Store.relockDelaySec = RELOCK_OPTIONS[i].third; Guard.engine.lockAllNow() }
            }, onDismiss = { if (dialog == "relock") dialog = "" })
        }
        "customRelock" -> CustomDelayDialog(Store.relockDelaySec, onPick = { Store.relockMode = uk.jj.ilock.core.Relock.DELAY; Store.relockDelaySec = it; Guard.engine.lockAllNow() }, onDismiss = { dialog = "" })
        "attempts" -> {
            val options = listOf(1, 2, 3, 5)
            ChoiceDialog("Wrong tries before a wait", options.map { "$it wrong ${if (it == 1) "try" else "tries"}" }, options.indexOf(Store.attemptThreshold).coerceAtLeast(0), onPick = { Store.attemptThreshold = options[it] }, onDismiss = { dialog = "" })
        }
        "theme" -> ChoiceDialog("Theme", listOf("Follow phone", "Dark", "Light"), Store.themeMode.coerceIn(0, 2), onPick = { Store.themeMode = it }, onDismiss = { dialog = "" })
        "pause" -> { val options = listOf(1, 5, 15, 30, 60); ChoiceDialog("Pause duration", options.map { "$it min" }, options.indexOf(Store.pauseMinutes).coerceAtLeast(0), onPick = { Store.pauseMinutes = options[it] }, onDismiss = { dialog = "" }) }
        "lockTheme" -> LockThemeDialog { dialog = "" }
        "diagnostics" -> DiagnosticsDialog(activity) { dialog = "" }
        "privacy" -> PrivacyDialog { dialog = "" }
        "backup" -> BackupDialog(activity, true) { dialog = "" }
        "restore" -> BackupDialog(activity, false) { dialog = "" }
        "stats" -> UsageDialog(activity) { dialog = "" }
        "faq" -> FaqDialog { dialog = "" }
        "retention" -> { val choices = listOf(0, 7, 30, 90); ChoiceDialog("Record retention", choices.map { if (it == 0) "Keep until cleared" else "Delete older than $it days" }, choices.indexOf(Store.retainDays).coerceAtLeast(0), onPick = { Store.retainDays = choices[it]; uk.jj.ilock.data.EventLog.trim(); uk.jj.ilock.data.NotifLog.trim() }, onDismiss = { dialog = "" }) }
        "notificationContent" -> ConfirmDialog("Keep notification contents?", "Only enable for your own notifications. The app may store private message text locally until you clear it.", "Enable", onConfirm = { Store.keepNotificationText = true }, onDismiss = { dialog = "" })
        "redact" -> ConfirmDialog("Remove previously saved content?", "Delete message titles and text from existing notification records, but keep app and time.", "Remove text", onConfirm = { uk.jj.ilock.data.NotifLog.redact() }, onDismiss = { dialog = "" })
        "cleanup" -> ConfirmDialog("Clean unused selections?", "Only entries Android confirms are no longer installed will be removed.", "Clean", onConfirm = {
            fun missing(pkg: String): Boolean = try { activity.packageManager.getApplicationInfo(pkg, 0); false } catch (_: android.content.pm.PackageManager.NameNotFoundException) { true }
            Store.locked = Store.locked.filterNot(::missing).toSet(); Store.quickGroup = Store.quickGroup.filterNot(::missing).toSet(); Store.handoverAllowed = Store.handoverAllowed.filterNot(::missing).toSet()
            Store.rules.keys.toList().filter(::missing).forEach { Store.setRule(it, uk.jj.ilock.data.AppRule()) }
        }, onDismiss = { dialog = "" })
        "reset" -> ConfirmDialog("Reset preferences?", "Your unlock code, recovery code, protected apps and stored history remain unchanged.", "Reset preferences", onConfirm = {
            Store.themeMode = 1; Store.lockTheme = 0; Store.smartTheme = true; Store.customColour = 0xFF12305F.toInt(); Store.pauseMinutes = 15; Store.relockMode = uk.jj.ilock.core.Relock.SCREEN_OFF; Store.relockDelaySec = 60; Store.vibrateTouch = true; Store.vibrateWrong = true; Store.secureScreens = true; Store.showUsageStats = false
        }, onDismiss = { dialog = "" })
        "start" -> TimeDialog("Safe window starts", Store.safeStartMin, onPick = { Store.safeStartMin = it }, onDismiss = { dialog = "" })
        "end" -> TimeDialog("Safe window ends", Store.safeEndMin, onPick = { Store.safeEndMin = it }, onDismiss = { dialog = "" })
        "master" -> ConfirmDialog("Turn protection off?", "No app will ask for your code until you turn this back on.", "Turn off", onConfirm = { Store.masterOn = false }, onDismiss = { dialog = "" })
        "recovery" -> ConfirmDialog(
            "Make a new recovery code?", "Your old recovery code stops working. You can also set or change the security question on the next screen.",
            "Continue", onConfirm = { showRecovery = true }, onDismiss = { dialog = "" },
        )
    }

    if (showRecovery) {
        Dialog(onDismissRequest = { showRecovery = false }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false, securePolicy = if (Store.secureScreens) androidx.compose.ui.window.SecureFlagPolicy.SecureOn else androidx.compose.ui.window.SecureFlagPolicy.Inherit)) {
            RecoverySetup(first = false) { showRecovery = false }
        }
    }
}

/** Opens a TorusApps.com page, or the email app, outside iLock. iLock itself never goes online. */
private fun openLink(ctx: android.content.Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        Toast.makeText(ctx, if (url.startsWith("mailto:")) "No email app found" else "No browser found", Toast.LENGTH_SHORT).show()
    }
}
