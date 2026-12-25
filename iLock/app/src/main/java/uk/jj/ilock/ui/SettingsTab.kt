// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import uk.jj.ilock.Words
import uk.jj.ilock.Str
import uk.jj.ilock.R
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
        if (!granted) Toast.makeText(activity, Str.t(R.string.camera_permission_is_needed_for_the), Toast.LENGTH_LONG).show()
        bump++
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader(Str.t(R.string.tab_settings))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            listOf("All", "Protection", "Appearance", "Privacy", "Help").forEach { name -> FilterChip(section == name, { section = name }, { Text(Words.section(name)) }) }
        }

        Panel {
            RowItem(Icons.Rounded.Security, Str.t(R.string.protection_diagnostics), Str.t(R.string.see_which_permissions_and_services_are), onClick = { dialog = "diagnostics" })
            RowDivider()
            RowItem(Icons.Rounded.PrivacyTip, Str.t(R.string.privacy_summary), Str.t(R.string.review_local_data_and_retention), onClick = { dialog = "privacy" })
        }

        if (visible("Protection")) {
        SectionTitle(Str.t(R.string.security))
        Panel {
            val kind = when (Store.credType) {
                CredType.PASSWORD -> Str.t(R.string.method_password)
                CredType.PATTERN -> Str.t(R.string.method_pattern)
                CredType.KNOCK -> Str.t(R.string.method_knock)
                else -> if (Store.credLen > 0) Str.f(R.string.digit_pin, Store.credLen) else "PIN"
            }
            RowItem(Icons.Rounded.Pin, Str.t(R.string.change_code), Str.t(R.string.pin_password_pattern_or_knock_code), value = kind, onClick = onChangeCode)
            RowDivider()
            RowItem(
                Icons.Rounded.Key, Str.t(R.string.recovery_code_and_security_question),
                if (Store.secQuestion.isNotEmpty()) Str.t(R.string.recovery_code_saved_security_question_set) else Str.t(R.string.recovery_code_saved_no_security_question),
                onClick = { dialog = "recovery" },
            )
            RowDivider()
            SwitchRow(
                Icons.Rounded.Fingerprint, Str.t(R.string.fingerprint_or_face_unlock),
                if (bioReady) Str.t(R.string.unlock_with_what_your_phone_already) else Str.t(R.string.set_up_a_fingerprint_or_face),
                checked = Store.biometric && bioReady,
            ) { if (bioReady) Store.biometric = it }
            if (Store.biometric && bioReady) {
                RowDivider()
                SwitchRow(Icons.Rounded.FlashOn, Str.t(R.string.ask_for_it_straight_away), Str.t(R.string.the_fingerprint_prompt_opens_as_soon), checked = Store.autoBiometric) { Store.autoBiometric = it }
            }
            RowDivider()
            SwitchRow(Icons.Rounded.PowerSettingsNew, Str.t(R.string.protection), if (Store.masterOn) Str.t(R.string.ilock_is_locking_your_apps) else Str.t(R.string.off_nothing_is_locked), checked = Store.masterOn, tint = if (Store.masterOn) Tone.Green else Tone.Red) {
                if (it) {
                    Store.masterOn = true
                    Guard.ensureRunning()
                } else dialog = "master"
            }
        }

        SectionTitle(Str.t(R.string.locking))
        Panel {
            RowItem(
                Icons.Rounded.Timer, Str.t(R.string.relock_by_default), Str.t(R.string.when_an_unlocked_app_asks_for),
                value = relockValue(Store.relockMode, Store.relockDelaySec),
                onClick = { dialog = "relock" },
            )
            RowDivider()
            SwitchRow(Icons.Rounded.Bedtime, Str.t(R.string.safe_time_window), Str.t(R.string.no_locks_between_two_times_of), checked = Store.safeWindowOn) { Store.safeWindowOn = it }
            RowDivider()
            RowItem(Icons.Rounded.PauseCircle, Str.t(R.string.pause_duration), Str.t(R.string.duration_of_a_manual_pause), value = Str.f(R.string.minutes, Store.pauseMinutes), onClick = { dialog = "pause" })
            if (Store.safeWindowOn) {
                RowDivider()
                RowItem(Icons.Rounded.Schedule, Str.t(R.string.starts), value = formatMinutes(Store.safeStartMin), onClick = { dialog = "start" })
                RowDivider()
                RowItem(Icons.Rounded.Schedule, Str.t(R.string.ends), value = formatMinutes(Store.safeEndMin), onClick = { dialog = "end" })
            }
        }

        SectionTitle(Str.t(R.string.tamper_protection))
        Panel {
            SwitchRow(Icons.Rounded.Security, Str.t(R.string.lock_settings_and_uninstalling), Str.t(R.string.the_settings_app_and_uninstall_prompts), checked = Store.tamperSettings) { Store.tamperSettings = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Store, Str.t(R.string.lock_app_stores), Str.t(R.string.play_store_and_galaxy_store_ask), checked = Store.tamperStores) { Store.tamperStores = it }
            RowDivider()
            SwitchRow(Icons.Rounded.AdminPanelSettings, Str.t(R.string.prevent_uninstall), Str.t(R.string.android_refuses_to_uninstall_ilock_until), checked = admin) {
                if (it) Perms.openAdmin(activity) else {
                    Perms.removeAdmin(activity)
                    bump++
                }
            }
            RowDivider()
            SwitchRow(Icons.Rounded.NewReleases, Str.t(R.string.offer_to_lock_new_apps), Str.t(R.string.a_notification_with_a_lock_button), checked = Store.offerNewApps) { Store.offerNewApps = it }
        }

        SectionTitle(Str.t(R.string.wrong_attempts))
        Panel {
            RowItem(
                Icons.Rounded.Warning, Str.t(R.string.wrong_tries_before_a_wait), Str.t(R.string.waits_grow_30_seconds_1_minute),
                value = "${Store.attemptThreshold}", tint = Tone.Amber, onClick = { dialog = "attempts" },
            )
            RowDivider()
            SwitchRow(
                Icons.Rounded.CameraFront, Str.t(R.string.intruder_photo),
                Str.t(R.string.photographs_whoever_hits_that_number_of),
                checked = Store.intruderPhoto && camera, tint = Tone.Amber,
            ) {
                if (!it) Store.intruderPhoto = false
                else if (camera) Store.intruderPhoto = true
                else cameraLauncher.launch(Manifest.permission.CAMERA)
            }
        }
        }

        if (visible("Appearance")) {
        SectionTitle(Str.t(R.string.lock_screen))
        Panel {
            RowItem(Icons.Rounded.ColorLens, Str.t(R.string.lock_screen_themes), Str.t(R.string.t_12_premium_palettes_and_a_custom), value = if (Store.smartTheme) Str.t(R.string.smart) else if (Store.lockTheme == 12) Str.t(R.string.custom) else Str.t(LOCK_PALETTES[Store.lockTheme.coerceIn(0, 11)].first), onClick = { dialog = "lockTheme" })
            RowDivider()
            SwitchRow(Icons.Rounded.ColorLens, Str.t(R.string.match_the_apps_colour), Str.t(R.string.the_lock_screen_takes_on_the), checked = Store.smartTheme) { Store.smartTheme = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Shuffle, Str.t(R.string.scramble_the_keypad), Str.t(R.string.numbers_change_places_each_time_so), checked = Store.scrambleKeys) { Store.scrambleKeys = it }
            RowDivider()
            SwitchRow(Icons.Rounded.VisibilityOff, Str.t(R.string.hide_key_presses), Str.t(R.string.keys_do_not_light_up_when), checked = Store.hidePresses) { Store.hidePresses = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Pattern, Str.t(R.string.hide_the_pattern), Str.t(R.string.no_lines_are_drawn_as_you), checked = Store.invisiblePattern) { Store.invisiblePattern = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Vibration, Str.t(R.string.vibrate_on_touch), checked = Store.vibrateTouch) { Store.vibrateTouch = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Vibration, Str.t(R.string.vibrate_on_a_wrong_code), checked = Store.vibrateWrong) { Store.vibrateWrong = it }
            RowDivider()
            SwitchRow(Icons.Rounded.Shield, Str.t(R.string.private_authentication_screens), Str.t(R.string.limit_screenshots_on_password_and_recovery), checked = Store.secureScreens) { Store.secureScreens = it }
            RowDivider()
            SwitchRow(Icons.Rounded.VisibilityOff, Str.t(R.string.private_clipboard_preview), Str.t(R.string.hide_the_recovery_code_preview_in), checked = Store.privateClipboardPreview) { Store.privateClipboardPreview = it }
        }

        SectionTitle(Str.t(R.string.appearance_and_disguise))
        Panel {
            RowItem(Icons.Rounded.DarkMode, Str.t(R.string.theme), value = listOf(Str.t(R.string.follow_phone), Str.t(R.string.dark), Str.t(R.string.light))[Store.themeMode.coerceIn(0, 2)], onClick = { dialog = "theme" })
            RowDivider()
            RowItem(Icons.Rounded.Language, Str.t(R.string.language), value = Str.name(Str.language()), onClick = { dialog = "language" })
            RowDivider()
            SwitchRow(Icons.Rounded.Calculate, Str.t(R.string.disguise_as_calculator), Str.t(R.string.changes_ilocks_name_and_icon_on), checked = Store.disguiseIcon) {
                Store.disguiseIcon = it
                MainActivity.applyDisguise(activity, it)
                Toast.makeText(activity, Str.t(R.string.your_home_screen_may_take_a), Toast.LENGTH_LONG).show()
            }
        }
        }

        if (visible("Privacy")) {
        SectionTitle(Str.t(R.string.local_data_and_backup))
        Panel {
            RowItem(Icons.Rounded.CloudOff, Str.t(R.string.encrypted_settings_backup), Str.t(R.string.save_selected_preferences_to_a_file), onClick = { dialog = "backup" })
            RowDivider()
            RowItem(Icons.Rounded.CloudOff, Str.t(R.string.restore_settings), Str.t(R.string.open_an_encrypted_backup_your_current), onClick = { dialog = "restore" })
            RowDivider()
            RowItem(Icons.Rounded.Timer, Str.t(R.string.record_retention), Str.t(R.string.automatic_deletion_only_when_you_choose), value = if (Store.retainDays == 0) Str.t(R.string.until_cleared) else Str.q(R.plurals.days, Store.retainDays, Store.retainDays), onClick = { dialog = "retention" })
            RowDivider()
            SwitchRow(Icons.Rounded.Notifications, Str.t(R.string.keep_notification_content), Str.t(R.string.optional_otherwise_record_only_app_name), checked = Store.keepNotificationText) { value ->
                if (value) dialog = "notificationContent" else { Store.keepNotificationText = false; dialog = "redact" }
            }
            RowDivider()
            RowItem(Icons.Rounded.QueryStats, Str.t(R.string.device_statistics), Str.t(R.string.optional_usage_and_aggregate_network_totals), onClick = { dialog = "stats" })
            RowDivider()
            RowItem(Icons.Rounded.Apps, Str.t(R.string.clean_unused_app_entries), Str.t(R.string.remove_selections_for_apps_no_longer), onClick = { dialog = "cleanup" })
            RowDivider()
            RowItem(Icons.Rounded.Warning, Str.t(R.string.reset_preferences), Str.t(R.string.restore_appearance_and_convenience_defaults_keep), tint = Tone.Amber, onClick = { dialog = "reset" })
        }
        }

        if (visible("Help")) {
        SectionTitle(Str.t(R.string.more))
        Panel {
            RowItem(Icons.Rounded.Apps, Str.t(R.string.permissions), Str.t(R.string.check_everything_ilock_needs_is_switched), onClick = onOpenPerms)
            RowDivider()
            RowItem(Icons.Rounded.Info, Str.t(R.string.help_and_troubleshooting), Str.t(R.string.common_questions_and_android_limitations), onClick = { dialog = "faq" })
            RowDivider()
            RowItem(
                Icons.Rounded.Notifications, Str.t(R.string.notification_access), Str.t(R.string.needed_to_mask_or_hide_notifications),
                value = if (listener) Str.t(R.string.on) else Str.t(R.string.off), onClick = { Perms.openNotifListener(activity) },
            )
            RowDivider()
            RowItem(Icons.Rounded.SystemUpdate, Str.t(R.string.check_for_updates), Str.t(R.string.opens_the_ilock_page_on_torusapps), onClick = {
                try {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UPDATES_URL)))
                } catch (_: Exception) {
                    Toast.makeText(activity, Str.t(R.string.no_browser_found), Toast.LENGTH_SHORT).show()
                }
            })
            RowDivider()
            RowItem(Icons.Rounded.CloudOff, Str.t(R.string.private_by_design), Str.t(R.string.no_internet_permission_ilock_does_not))
            RowDivider()
            RowItem(Icons.Rounded.Info, "iLock", Str.f(R.string.version_developer, BuildConfig.VERSION_NAME))
        }

        SectionTitle(Str.t(R.string.about))
        Panel {
            RowItem(Icons.Rounded.Language, Str.t(R.string.website), uk.jj.ilock.TorusLinks.PAGE.removePrefix("https://"), onClick = { openLink(activity, uk.jj.ilock.TorusLinks.PAGE) })
            RowDivider()
            RowItem(Icons.Rounded.Widgets, Str.t(R.string.more_apps), "torusapps.com", onClick = { openLink(activity, uk.jj.ilock.TorusLinks.HOME) })
            RowDivider()
            RowItem(Icons.Rounded.PrivacyTip, Str.t(R.string.privacy_policy), uk.jj.ilock.TorusLinks.PRIVACY.removePrefix("https://"), onClick = { openLink(activity, uk.jj.ilock.TorusLinks.PRIVACY) })
            RowDivider()
            RowItem(Icons.Rounded.Email, Str.t(R.string.email), uk.jj.ilock.TorusLinks.EMAIL, onClick = { openLink(activity, "mailto:" + uk.jj.ilock.TorusLinks.EMAIL) })
            RowDivider()
            RowItem(Icons.Rounded.Info, Str.t(R.string.open_source_gpl_3_0), Str.t(R.string.view_source_and_licence), onClick = { openLink(activity, uk.jj.ilock.TorusLinks.SOURCE) })
            RowDivider()
            RowItem(Icons.Rounded.Info, Str.t(R.string.credit), uk.jj.ilock.TorusLinks.CREDIT)
        }
        }
        Spacer(Modifier.height(28.dp))
    }

    when (dialog) {
        "relock" -> {
            ChoiceDialog(Str.t(R.string.relock_by_default), RELOCK_OPTIONS.map { Str.t(it.first) } + Str.t(R.string.custom_interval), relockIndex(Store.relockMode, Store.relockDelaySec), onPick = { i ->
                if (i == RELOCK_OPTIONS.size) dialog = "customRelock"
                else { Store.relockMode = RELOCK_OPTIONS[i].second; if (RELOCK_OPTIONS[i].third > 0) Store.relockDelaySec = RELOCK_OPTIONS[i].third; Guard.engine.lockAllNow() }
            }, onDismiss = { if (dialog == "relock") dialog = "" })
        }
        "customRelock" -> CustomDelayDialog(Store.relockDelaySec, onPick = { Store.relockMode = uk.jj.ilock.core.Relock.DELAY; Store.relockDelaySec = it; Guard.engine.lockAllNow() }, onDismiss = { dialog = "" })
        "attempts" -> {
            val options = listOf(1, 2, 3, 5)
            ChoiceDialog(Str.t(R.string.wrong_tries_before_a_wait), options.map { Str.q(R.plurals.wrong_tries, it, it) }, options.indexOf(Store.attemptThreshold).coerceAtLeast(0), onPick = { Store.attemptThreshold = options[it] }, onDismiss = { dialog = "" })
        }
        "theme" -> ChoiceDialog(Str.t(R.string.theme), listOf(Str.t(R.string.follow_phone), Str.t(R.string.dark), Str.t(R.string.light)), Store.themeMode.coerceIn(0, 2), onPick = { Store.themeMode = it }, onDismiss = { dialog = "" })
        "language" -> {
            val tags = listOf("") + Str.LANGUAGES
            ChoiceDialog(Str.t(R.string.language), tags.map { Str.name(it) }, tags.indexOf(Str.language()).coerceAtLeast(0), onPick = { i ->
                if (tags[i] != Str.language()) { Str.choose(tags[i]); Guard.languageChanged(); activity.recreate() }
            }, onDismiss = { dialog = "" })
        }
        "pause" -> { val options = listOf(1, 5, 15, 30, 60); ChoiceDialog(Str.t(R.string.pause_duration), options.map { Str.f(R.string.minutes, it) }, options.indexOf(Store.pauseMinutes).coerceAtLeast(0), onPick = { Store.pauseMinutes = options[it] }, onDismiss = { dialog = "" }) }
        "lockTheme" -> LockThemeDialog { dialog = "" }
        "diagnostics" -> DiagnosticsDialog(activity) { dialog = "" }
        "privacy" -> PrivacyDialog { dialog = "" }
        "backup" -> BackupDialog(activity, true) { dialog = "" }
        "restore" -> BackupDialog(activity, false) { dialog = "" }
        "stats" -> UsageDialog(activity) { dialog = "" }
        "faq" -> FaqDialog { dialog = "" }
        "retention" -> { val choices = listOf(0, 7, 30, 90); ChoiceDialog(Str.t(R.string.record_retention), choices.map { if (it == 0) Str.t(R.string.keep_until_cleared) else Str.q(R.plurals.delete_older, it, it) }, choices.indexOf(Store.retainDays).coerceAtLeast(0), onPick = { Store.retainDays = choices[it]; uk.jj.ilock.data.EventLog.trim(); uk.jj.ilock.data.NotifLog.trim() }, onDismiss = { dialog = "" }) }
        "notificationContent" -> ConfirmDialog(Str.t(R.string.keep_notification_contents), Str.t(R.string.only_enable_for_your_own_notifications), Str.t(R.string.enable), onConfirm = { Store.keepNotificationText = true }, onDismiss = { dialog = "" })
        "redact" -> ConfirmDialog(Str.t(R.string.remove_previously_saved_content), Str.t(R.string.delete_message_titles_and_text_from), Str.t(R.string.remove_text), onConfirm = { uk.jj.ilock.data.NotifLog.redact() }, onDismiss = { dialog = "" })
        "cleanup" -> ConfirmDialog(Str.t(R.string.clean_unused_selections), Str.t(R.string.only_entries_android_confirms_are_no), Str.t(R.string.clean), onConfirm = {
            fun missing(pkg: String): Boolean = try { activity.packageManager.getApplicationInfo(pkg, 0); false } catch (_: android.content.pm.PackageManager.NameNotFoundException) { true }
            Store.locked = Store.locked.filterNot(::missing).toSet(); Store.quickGroup = Store.quickGroup.filterNot(::missing).toSet(); Store.handoverAllowed = Store.handoverAllowed.filterNot(::missing).toSet()
            Store.rules.keys.toList().filter(::missing).forEach { Store.setRule(it, uk.jj.ilock.data.AppRule()) }
        }, onDismiss = { dialog = "" })
        "reset" -> ConfirmDialog(Str.t(R.string.reset_preferences_2), Str.t(R.string.your_unlock_code_recovery_code_protected), Str.t(R.string.reset_preferences), onConfirm = {
            Store.themeMode = 1; Store.lockTheme = 0; Store.smartTheme = true; Store.customColour = 0xFF12305F.toInt(); Store.pauseMinutes = 15; Store.relockMode = uk.jj.ilock.core.Relock.SCREEN_OFF; Store.relockDelaySec = 60; Store.vibrateTouch = true; Store.vibrateWrong = true; Store.secureScreens = true; Store.showUsageStats = false
        }, onDismiss = { dialog = "" })
        "start" -> TimeDialog(Str.t(R.string.safe_window_starts), Store.safeStartMin, onPick = { Store.safeStartMin = it }, onDismiss = { dialog = "" })
        "end" -> TimeDialog(Str.t(R.string.safe_window_ends), Store.safeEndMin, onPick = { Store.safeEndMin = it }, onDismiss = { dialog = "" })
        "master" -> ConfirmDialog(Str.t(R.string.turn_protection_off), Str.t(R.string.no_app_will_ask_for_your), Str.t(R.string.turn_off), onConfirm = { Store.masterOn = false }, onDismiss = { dialog = "" })
        "recovery" -> ConfirmDialog(
            Str.t(R.string.make_a_new_recovery_code), Str.t(R.string.your_old_recovery_code_stops_working),
            Str.t(R.string.t_continue), onConfirm = { showRecovery = true }, onDismiss = { dialog = "" },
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
        Toast.makeText(ctx, if (url.startsWith("mailto:")) Str.t(R.string.no_email_app_found) else Str.t(R.string.no_browser_found), Toast.LENGTH_SHORT).show()
    }
}
