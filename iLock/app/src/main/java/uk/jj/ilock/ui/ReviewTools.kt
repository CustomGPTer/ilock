// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import uk.jj.ilock.Str
import uk.jj.ilock.R
import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.TrafficStats
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.jj.ilock.data.AppRepo
import uk.jj.ilock.data.EventLog
import uk.jj.ilock.data.NotifLog
import uk.jj.ilock.data.Perms
import uk.jj.ilock.data.Store
import uk.jj.ilock.service.Guard
import uk.jj.ilock.service.WatchService

val LOCK_PALETTES = listOf(
    R.string.palette_midnight_blue to 0xFF12305F, R.string.palette_graphite to 0xFF293747,
    R.string.palette_ocean to 0xFF075985, R.string.palette_emerald to 0xFF064E3B,
    R.string.palette_amethyst to 0xFF5B21B6, R.string.palette_rose to 0xFF831843,
    R.string.palette_amber to 0xFF78350F, R.string.palette_arctic to 0xFF35536A,
    R.string.palette_indigo to 0xFF312E81, R.string.palette_forest to 0xFF365314,
    R.string.palette_crimson to 0xFF7F1D1D, R.string.palette_obsidian to 0xFF202124,
)

fun selectedLockColour(): Color = if (Store.lockTheme == 12) Color(Store.customColour) else Color(LOCK_PALETTES[Store.lockTheme.coerceIn(0, 11)].second)

@Composable
fun LockThemeDialog(onDismiss: () -> Unit) {
    var selected by remember { mutableIntStateOf(Store.lockTheme.coerceIn(0, 12)) }
    var custom by remember { mutableStateOf("%06X".format(Store.customColour and 0xFFFFFF)) }
    val parsed = custom.trim().removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)
    val preview = if (selected == 12) Color(0xFF000000L or (parsed ?: 0x12305FL)) else Color(LOCK_PALETTES[selected].second)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(Str.t(R.string.lock_screen_themes)) }, text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(preview, Tone.Ink))).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size(36.dp))
                Text("iLock", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Text("●  ●  ●  ●", color = Color.White, modifier = Modifier.padding(vertical = 8.dp))
                Text(Str.t(R.string.live_preview), color = Color.White.copy(alpha = .8f))
            }
            (LOCK_PALETTES.map { Str.t(it.first) } + Str.t(R.string.custom_colour)).forEachIndexed { index, label ->
                Row(Modifier.fillMaxWidth().clickable { selected = index }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected == index, onClick = { selected = index }); Text(label)
                }
            }
            if (selected == 12) OutlinedTextField(custom, { custom = it.take(7) }, label = { Text(Str.t(R.string.hex_colour_rrggbb)) }, singleLine = true)
        }
    }, confirmButton = { TextButton(enabled = selected != 12 || parsed != null, onClick = {
        Store.lockTheme = selected; Store.smartTheme = false
        if (selected == 12 && parsed != null) Store.customColour = (0xFF000000L or parsed).toInt()
        onDismiss()
    }) { Text(Str.t(R.string.apply)) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(Str.t(R.string.cancel)) } })
}

@Composable
fun BackupDialog(activity: MainActivity, exporting: Boolean, onDismiss: () -> Unit) {
    var phrase by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (exporting) Str.t(R.string.encrypted_backup) else Str.t(R.string.restore_settings)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (exporting) Str.t(R.string.save_selected_app_preferences_to_a) else Str.t(R.string.restore_the_selected_app_list_and))
            OutlinedTextField(phrase, { phrase = it.take(128) }, label = { Text(Str.t(R.string.backup_passphrase_12_characters)) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            if (exporting) OutlinedTextField(confirmation, { confirmation = it.take(128) }, label = { Text(Str.t(R.string.confirm_passphrase)) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        } },
        confirmButton = { TextButton(enabled = phrase.length >= 12 && (!exporting || phrase == confirmation), onClick = { activity.beginBackup(phrase, exporting); onDismiss() }) { Text(if (exporting) Str.t(R.string.choose_file) else Str.t(R.string.open_backup)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Str.t(R.string.cancel)) } })
}

@Composable
fun CustomDelayDialog(initial: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial.coerceIn(10, 7200).toString()) }
    val seconds = text.toIntOrNull()?.takeIf { it in 10..7200 }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(Str.t(R.string.custom_relock_interval)) }, text = {
        Column { Text(Str.t(R.string.choose_10_seconds_to_2_hours)); OutlinedTextField(text, { text = it.filter(Char::isDigit).take(4) }, label = { Text(Str.t(R.string.seconds)) }, singleLine = true) }
    }, confirmButton = { TextButton(enabled = seconds != null, onClick = { seconds?.let(onPick); onDismiss() }) { Text(Str.t(R.string.save_2)) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(Str.t(R.string.cancel)) } })
}

@Composable
fun DiagnosticsDialog(activity: MainActivity, onDismiss: () -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    val checks = remember(refresh) { listOf(
        Str.t(R.string.accessibility_permission) to Perms.accessibility(activity),
        Str.t(R.string.accessibility_connected) to (Guard.a11y != null),
        Str.t(R.string.usage_access) to Perms.usage(activity),
        Str.t(R.string.display_permission) to Perms.overlay(activity),
        Str.t(R.string.fallback_service_active) to WatchService.running,
        Str.t(R.string.notifications_allowed) to Perms.notifications(activity),
        Str.t(R.string.biometric_available) to biometricReady(activity),
    ) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(Str.t(R.string.protection_diagnostics)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(Str.t(R.string.a_permission_alone_does_not_mean))
            checks.forEach { (name, ready) -> Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(name, Modifier.weight(1f)); Text(if (ready) Str.t(R.string.ready) else Str.t(R.string.not_active), color = if (ready) Tone.Green else MaterialTheme.colorScheme.onSurfaceVariant) } }
            Text(Str.t(R.string.android_may_restrict_third_party_app), style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = { refresh++ }) { Text(Str.t(R.string.refresh)) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(Str.t(R.string.close)) } })
}

@Composable
fun PrivacyDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(Str.t(R.string.local_privacy_summary)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(Str.t(R.string.no_internet_permission_no_analytics_no))
            Text(Str.f(R.string.records, EventLog.items.size, NotifLog.items.size))
            Text(Str.t(if (Store.keepNotificationText) R.string.content_recording_on else R.string.content_recording_off))
            Text(if (Store.retainDays == 0) Str.t(R.string.retention_cleared) else Str.q(R.plurals.retention_days, Store.retainDays, Store.retainDays))
            SelectionContainer { Text(Str.t(R.string.support)) }
            Text(Str.t(R.string.copy_and_paste_remain_available_only))
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text(Str.t(R.string.close)) } })
}

@Composable
fun UsageDialog(activity: MainActivity, onDismiss: () -> Unit) {
    val allowed = Store.showUsageStats && Perms.usage(activity)
    val stats by produceState<List<Pair<String, Long>>>(emptyList(), allowed) {
        if (allowed) value = withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val usm = activity.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                usm.queryAndAggregateUsageStats(now - 86_400_000, now).values
                    .filter { it.totalTimeInForeground > 0 && it.packageName in AppRepo.apps.map { a -> a.pkg } }
                    .map { AppRepo.label(activity, it.packageName) to it.totalTimeInForeground }.sortedByDescending { it.second }.take(30)
            }.getOrDefault(emptyList())
        }
    }
    fun bytes(n: Long) = if (n < 0) Str.t(R.string.unavailable) else Str.f(R.string.megabytes, String.format(Str.locale(), "%.1f", n / 1048576.0))
    AlertDialog(onDismissRequest = onDismiss, title = { Text(Str.t(R.string.device_statistics)) }, text = {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(Str.t(R.string.optional_aggregated_statistics_calculated_on_thi))
            SwitchRow(Icons.Rounded.QueryStats, Str.t(R.string.show_usage_totals), Str.t(R.string.last_24_hours_requires_usage_access), checked = Store.showUsageStats) { Store.showUsageStats = it }
            if (Store.showUsageStats && !Perms.usage(activity)) TextButton(onClick = { Perms.openUsage(activity) }) { Text(Str.t(R.string.grant_usage_access)) }
            if (allowed) {
                if (stats.isEmpty()) Text(Str.t(R.string.no_usage_totals_available_yet))
                stats.forEach { (name, ms) -> Row(Modifier.fillMaxWidth()) { Text(name, modifier = Modifier.weight(1f)); Text(Str.f(R.string.minutes, ms / 60000)) } }
            }
            HorizontalDivider()
            Text(Str.t(R.string.network_device_totals_since_boot), style = MaterialTheme.typography.titleMedium)
            Text(Str.f(R.string.received_sent, bytes(TrafficStats.getTotalRxBytes()), bytes(TrafficStats.getTotalTxBytes())))
            Text(Str.t(R.string.per_app_network_details_are_not), style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text(Str.t(R.string.close)) } })
}

@Composable
fun FaqDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(Str.t(R.string.help_troubleshooting)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                Str.t(R.string.why_isnt_protection_active) to Str.t(R.string.open_permissions_and_diagnostics_confirm_ilock),
                Str.t(R.string.forgot_your_code) to Str.t(R.string.use_the_recovery_code_shown_when),
                Str.t(R.string.can_i_copy_and_paste) to Str.t(R.string.yes_normal_android_copy_and_paste),
                Str.t(R.string.does_ilock_use_the_internet) to Str.t(R.string.no_website_and_updates_open_in),
                Str.t(R.string.is_all_app_content_protected) to Str.t(R.string.third_party_app_lockers_provide_an),
            ).forEach { (q, a) -> Text(q, style = MaterialTheme.typography.titleMedium); Text(a, style = MaterialTheme.typography.bodyMedium) }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text(Str.t(R.string.close)) } })
}
