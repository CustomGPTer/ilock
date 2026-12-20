// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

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
    "Midnight blue" to 0xFF12305F, "Graphite" to 0xFF293747,
    "Ocean" to 0xFF075985, "Emerald" to 0xFF064E3B,
    "Amethyst" to 0xFF5B21B6, "Rose" to 0xFF831843,
    "Amber" to 0xFF78350F, "Arctic" to 0xFF35536A,
    "Indigo" to 0xFF312E81, "Forest" to 0xFF365314,
    "Crimson" to 0xFF7F1D1D, "Obsidian" to 0xFF202124,
)

fun selectedLockColour(): Color = if (Store.lockTheme == 12) Color(Store.customColour) else Color(LOCK_PALETTES[Store.lockTheme.coerceIn(0, 11)].second)

@Composable
fun LockThemeDialog(onDismiss: () -> Unit) {
    var selected by remember { mutableIntStateOf(Store.lockTheme.coerceIn(0, 12)) }
    var custom by remember { mutableStateOf("%06X".format(Store.customColour and 0xFFFFFF)) }
    val parsed = custom.trim().removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)
    val preview = if (selected == 12) Color(0xFF000000L or (parsed ?: 0x12305FL)) else Color(LOCK_PALETTES[selected].second)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Lock screen themes") }, text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(preview, Tone.Ink))).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size(36.dp))
                Text("iLock", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Text("●  ●  ●  ●", color = Color.White, modifier = Modifier.padding(vertical = 8.dp))
                Text("Live preview", color = Color.White.copy(alpha = .8f))
            }
            (LOCK_PALETTES.map { it.first } + "Custom colour").forEachIndexed { index, label ->
                Row(Modifier.fillMaxWidth().clickable { selected = index }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected == index, onClick = { selected = index }); Text(label)
                }
            }
            if (selected == 12) OutlinedTextField(custom, { custom = it.take(7) }, label = { Text("Hex colour (RRGGBB)") }, singleLine = true)
        }
    }, confirmButton = { TextButton(enabled = selected != 12 || parsed != null, onClick = {
        Store.lockTheme = selected; Store.smartTheme = false
        if (selected == 12 && parsed != null) Store.customColour = (0xFF000000L or parsed).toInt()
        onDismiss()
    }) { Text("Apply") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
fun BackupDialog(activity: MainActivity, exporting: Boolean, onDismiss: () -> Unit) {
    var phrase by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (exporting) "Encrypted backup" else "Restore settings") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (exporting) "Save selected app preferences to a file you choose. Your PIN, recovery code, event history and notification contents are excluded." else "Restore the selected-app list and appearance preferences from your encrypted backup. Your current unlock code stays unchanged.")
            OutlinedTextField(phrase, { phrase = it.take(128) }, label = { Text("Backup passphrase (12+ characters)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            if (exporting) OutlinedTextField(confirmation, { confirmation = it.take(128) }, label = { Text("Confirm passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        } },
        confirmButton = { TextButton(enabled = phrase.length >= 12 && (!exporting || phrase == confirmation), onClick = { activity.beginBackup(phrase, exporting); onDismiss() }) { Text(if (exporting) "Choose file" else "Open backup") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
fun CustomDelayDialog(initial: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial.coerceIn(10, 7200).toString()) }
    val seconds = text.toIntOrNull()?.takeIf { it in 10..7200 }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Custom relock interval") }, text = {
        Column { Text("Choose 10 seconds to 2 hours."); OutlinedTextField(text, { text = it.filter(Char::isDigit).take(4) }, label = { Text("Seconds") }, singleLine = true) }
    }, confirmButton = { TextButton(enabled = seconds != null, onClick = { seconds?.let(onPick); onDismiss() }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
fun DiagnosticsDialog(activity: MainActivity, onDismiss: () -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    val checks = remember(refresh) { listOf(
        "Accessibility permission" to Perms.accessibility(activity),
        "Accessibility connected" to (Guard.a11y != null),
        "Usage access" to Perms.usage(activity),
        "Display permission" to Perms.overlay(activity),
        "Fallback service active" to WatchService.running,
        "Notifications allowed" to Perms.notifications(activity),
        "Biometric available" to biometricReady(activity),
    ) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Protection diagnostics") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("A permission alone does not mean protection is active. Checks are local and do not change your permissions.")
            checks.forEach { (name, ready) -> Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(name, Modifier.weight(1f)); Text(if (ready) "Ready" else "Not active", color = if (ready) Tone.Green else MaterialTheme.colorScheme.onSurfaceVariant) } }
            Text("Android may restrict third-party app lockers. iLock cannot guarantee protection from device-level changes or show a protected app's own recent-screen preview securely.", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = { refresh++ }) { Text("Refresh") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}

@Composable
fun PrivacyDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Local privacy summary") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("No internet permission • No analytics • No accounts")
            Text("${EventLog.items.size} activity records · ${NotifLog.items.size} notification records")
            Text("Notification content recording: ${if (Store.keepNotificationText) "On" else "Off"}")
            Text("Retention: ${if (Store.retainDays == 0) "Until cleared (record count limits apply)" else "${Store.retainDays} days"}")
            SelectionContainer { Text("Support: hello@torusapps.com") }
            Text("Copy and paste remain available. Only recovery code previews may be marked sensitive by Android.")
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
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
    fun bytes(n: Long) = if (n < 0) "Unavailable" else "%.1f MB".format(n / 1048576.0)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Device statistics") }, text = {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Optional aggregated statistics, calculated on this device only. No browsing or notification content is collected.")
            SwitchRow(Icons.Rounded.QueryStats, "Show usage totals", "Last 24 hours; requires usage access", checked = Store.showUsageStats) { Store.showUsageStats = it }
            if (Store.showUsageStats && !Perms.usage(activity)) TextButton(onClick = { Perms.openUsage(activity) }) { Text("Grant usage access") }
            if (allowed) {
                if (stats.isEmpty()) Text("No usage totals available yet.")
                stats.forEach { (name, ms) -> Row(Modifier.fillMaxWidth()) { Text(name, modifier = Modifier.weight(1f)); Text("${ms / 60000} min") } }
            }
            HorizontalDivider()
            Text("Network (device totals since boot)", style = MaterialTheme.typography.titleMedium)
            Text("Received: ${bytes(TrafficStats.getTotalRxBytes())}\nSent: ${bytes(TrafficStats.getTotalTxBytes())}")
            Text("Per-app network details are not requested or collected.", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}

@Composable
fun FaqDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Help & troubleshooting") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                "Why isn't protection active?" to "Open Permissions and Diagnostics. Confirm iLock is connected, and review Android's available options. You remain in control of every permission.",
                "Forgot your code?" to "Use the recovery code shown when you set up iLock or your optional security question. If neither is available, use Android's supported app management options; removing app data also removes iLock preferences.",
                "Can I copy and paste?" to "Yes. Normal Android copy and paste work inside and outside Settings. Recovery code copying is available; keep its destination private.",
                "Does iLock use the internet?" to "No. Website and updates open in your chosen browser. Backup files are written only to a location you select.",
                "Is all app content protected?" to "Third-party app lockers provide an additional screen gate; Android and individual apps control their own previews, notifications and device management.",
            ).forEach { (q, a) -> Text(q, style = MaterialTheme.typography.titleMedium); Text(a, style = MaterialTheme.typography.bodyMedium) }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}
