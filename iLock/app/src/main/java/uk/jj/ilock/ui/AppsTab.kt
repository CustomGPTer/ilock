// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.ilock.core.Relock
import uk.jj.ilock.data.AppInfo
import uk.jj.ilock.data.AppRepo
import uk.jj.ilock.data.AppRule
import uk.jj.ilock.data.NotifMode
import uk.jj.ilock.data.Perms
import uk.jj.ilock.data.Store

@Composable
fun AppsTab(activity: MainActivity) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var category by rememberSaveable { mutableStateOf("All categories") }
    var categoriesOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AppInfo?>(null) }
    val locked = Store.locked

    val list = AppRepo.apps.filter {
        (query.isBlank() || it.label.contains(query, ignoreCase = true) || it.pkg.contains(query, ignoreCase = true)) &&
            (category == "All categories" || AppRepo.category(it) == category) &&
            when (filter) {
                1 -> it.pkg in locked
                2 -> it.pkg !in locked
                else -> true
            }
    }.sortedWith(compareByDescending<AppInfo> { it.pkg in locked }.thenBy { it.label.lowercase() })

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Apps")
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
            placeholder = { Text("Search apps") },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(filter == 0, { filter = 0 }, { Text("All ${AppRepo.apps.size}") })
            FilterChip(filter == 1, { filter = 1 }, { Text("Locked ${AppRepo.apps.count { it.pkg in locked }}") })
            FilterChip(filter == 2, { filter = 2 }, { Text("Unlocked") })
        }
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { categoriesOpen = true }) { Text(category) }
            TextButton(onClick = { Store.locked = Store.locked + list.map { it.pkg } }, enabled = list.isNotEmpty()) { Text("Lock shown") }
            TextButton(onClick = { Store.locked = Store.locked - list.map { it.pkg }.toSet() }, enabled = list.isNotEmpty()) { Text("Unlock shown") }
        }
        if (list.isEmpty()) {
            EmptyState(Icons.Rounded.Search, if (AppRepo.apps.isEmpty()) "Loading your apps" else "Nothing here", if (filter == 1) "Tap the padlock next to an app to lock it." else "Try a different search.")
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.pkg }) { a ->
                val on = a.pkg in locked
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surface)
                        .clickable { Store.setLocked(a.pkg, !on) }.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(a.pkg, 44)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val notes = ruleSummary(a.pkg)
                        if (notes.isNotEmpty()) Text(notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { editing = a }) { Icon(Icons.Rounded.Tune, "Options for ${a.label}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (on) Icons.Rounded.Lock else Icons.Rounded.LockOpen, if (on) "Locked" else "Unlocked",
                            tint = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
            }
        }
    }

    editing?.let { a -> AppSheet(activity, a) { editing = null } }
    if (categoriesOpen) {
        val categories = listOf("All categories", "Banking", "Messaging", "Social", "Productivity", "Other")
        ChoiceDialog("App category", categories, categories.indexOf(category).coerceAtLeast(0), onPick = { category = categories[it] }, onDismiss = { categoriesOpen = false })
    }
}

private fun ruleSummary(pkg: String): String {
    val r = Store.rule(pkg)
    val parts = ArrayList<String>()
    if (r.relock >= 0) parts.add(relockLabel(r.relock, r.delaySec))
    if (r.fakeCrash) parts.add("Crash cover")
    if (r.notif == NotifMode.MASK) parts.add("Notifications masked")
    if (r.notif == NotifMode.HIDE) parts.add("Notifications hidden")
    if (pkg in Store.quickGroup) parts.add("Quick Lock")
    return parts.joinToString(" · ")
}

val RELOCK_OPTIONS = listOf(
    Triple("As soon as I leave the app", Relock.IMMEDIATE, 0),
    Triple("After 1 minute away", Relock.DELAY, 60),
    Triple("After 30 seconds away", Relock.DELAY, 30),
    Triple("After 5 minutes away", Relock.DELAY, 300),
    Triple("After 15 minutes away", Relock.DELAY, 900),
    Triple("After 30 minutes away", Relock.DELAY, 1800),
    Triple("After 1 hour away", Relock.DELAY, 3600),
    Triple("When the screen turns off", Relock.SCREEN_OFF, 0),
)

fun relockLabel(mode: Int, delaySec: Int): String = when (mode) {
    Relock.IMMEDIATE -> "Relocks on leaving"
    Relock.DELAY -> if (delaySec < 60 || delaySec % 60 != 0) "Relocks after $delaySec sec" else "Relocks after ${delaySec / 60} min"
    else -> "Relocks at screen off"
}

fun relockIndex(mode: Int, delaySec: Int): Int =
    RELOCK_OPTIONS.indexOfFirst { it.second == mode && (mode != Relock.DELAY || it.third == delaySec) }.coerceAtLeast(0)

/** Per-app options: its own relock rule, crash cover, notification privacy, and list membership. */
@Composable
private fun AppSheet(activity: MainActivity, app: AppInfo, onDismiss: () -> Unit) {
    val rule = Store.rule(app.pkg)
    val isLocked = app.pkg in Store.locked
    var relockDialog by remember { mutableStateOf(false) }
    var customDelay by remember { mutableStateOf(false) }
    var notifDialog by remember { mutableStateOf(false) }
    val tick = activity.resumeTick
    val listener = remember(tick) { Perms.notifListener(activity) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.pkg, 48)
                Spacer(Modifier.width(14.dp))
                Text(app.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Switch(checked = isLocked, onCheckedChange = { Store.setLocked(app.pkg, it) })
            }
            Spacer(Modifier.height(8.dp))
            RowItem(
                Icons.Rounded.Timer, "Relock rule",
                if (rule.relock < 0) "Using your default" else "Set just for this app",
                value = if (rule.relock < 0) "Default" else relockLabel(rule.relock, rule.delaySec).removePrefix("Relocks "),
                onClick = { relockDialog = true },
            )
            SwitchRow(Icons.Rounded.BugReport, "Crash cover", "Shows a fake \"keeps stopping\" message. Press and hold its heading to unlock.", checked = rule.fakeCrash) {
                Store.setRule(app.pkg, rule.copy(fakeCrash = it))
            }
            RowItem(
                Icons.Rounded.NotificationsOff, "Notification privacy",
                when {
                    !isLocked -> "Applies once the app is locked"
                    rule.notif != NotifMode.OFF && !listener -> "Needs notification access. Tap to allow."
                    else -> "What shows when this app sends a notification"
                },
                value = listOf("Off", "Mask", "Hide")[rule.notif.coerceIn(0, 2)],
                onClick = { if (rule.notif != NotifMode.OFF && !listener) Perms.openNotifListener(activity) else notifDialog = true },
            )
            SwitchRow(Icons.Rounded.Bolt, "In the Quick Lock list", "Locks when you tap the widget or tile", checked = app.pkg in Store.quickGroup) {
                Store.quickGroup = if (it) Store.quickGroup + app.pkg else Store.quickGroup - app.pkg
            }
            SwitchRow(Icons.Rounded.People, "Allowed in hand-over mode", "Opens without your code while hand-over mode is on", checked = app.pkg in Store.handoverAllowed) {
                Store.handoverAllowed = if (it) Store.handoverAllowed + app.pkg else Store.handoverAllowed - app.pkg
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.End) {
                if (rule != AppRule()) TextButton(onClick = { Store.setRule(app.pkg, AppRule()) }) { Text("Reset options") }
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        }
    }

    if (relockDialog) {
        val options = listOf("Use my default") + RELOCK_OPTIONS.map { it.first } + "Custom interval"
        ChoiceDialog("Relock ${app.label}", options, if (rule.relock < 0) 0 else relockIndex(rule.relock, rule.delaySec) + 1, onPick = { i ->
            if (i == 0) Store.setRule(app.pkg, rule.copy(relock = -1, delaySec = 60))
            else if (i == options.lastIndex) customDelay = true
            else Store.setRule(app.pkg, rule.copy(relock = RELOCK_OPTIONS[i - 1].second, delaySec = RELOCK_OPTIONS[i - 1].third.coerceAtLeast(1)))
        }, onDismiss = { relockDialog = false })
    }
    if (customDelay) CustomDelayDialog(rule.delaySec, onPick = { Store.setRule(app.pkg, rule.copy(relock = Relock.DELAY, delaySec = it)) }, onDismiss = { customDelay = false })
    if (notifDialog) {
        ChoiceDialog(
            "Notifications from ${app.label}",
            listOf("Off: show them as normal", "Mask: show that something arrived, hide who and what", "Hide: remove them and keep them in iLock"),
            rule.notif.coerceIn(0, 2),
            onPick = { i ->
                Store.setRule(app.pkg, rule.copy(notif = i))
                if (i != NotifMode.OFF && !Perms.notifListener(activity)) Perms.openNotifListener(activity)
            },
            onDismiss = { notifDialog = false },
        )
    }
}
