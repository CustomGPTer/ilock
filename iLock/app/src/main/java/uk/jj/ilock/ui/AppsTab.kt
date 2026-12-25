// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import uk.jj.ilock.Words
import uk.jj.ilock.Str
import uk.jj.ilock.R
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
        ScreenHeader(Str.t(R.string.tab_apps))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, Str.t(R.string.clear)) } },
            placeholder = { Text(Str.t(R.string.search_apps)) },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(filter == 0, { filter = 0 }, { Text(Str.f(R.string.all, AppRepo.apps.size)) })
            FilterChip(filter == 1, { filter = 1 }, { Text(Str.f(R.string.locked_2, AppRepo.apps.count { it.pkg in locked })) })
            FilterChip(filter == 2, { filter = 2 }, { Text(Str.t(R.string.unlocked_2)) })
        }
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { categoriesOpen = true }) { Text(Words.category(category)) }
            TextButton(onClick = { Store.locked = Store.locked + list.map { it.pkg } }, enabled = list.isNotEmpty()) { Text(Str.t(R.string.lock_shown)) }
            TextButton(onClick = { Store.locked = Store.locked - list.map { it.pkg }.toSet() }, enabled = list.isNotEmpty()) { Text(Str.t(R.string.unlock_shown)) }
        }
        if (list.isEmpty()) {
            EmptyState(Icons.Rounded.Search, if (AppRepo.apps.isEmpty()) Str.t(R.string.loading_your_apps) else Str.t(R.string.nothing_here), if (filter == 1) Str.t(R.string.tap_the_padlock_next_to_an) else Str.t(R.string.try_a_different_search))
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
                    IconButton(onClick = { editing = a }) { Icon(Icons.Rounded.Tune, Str.f(R.string.options_for, a.label), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (on) Icons.Rounded.Lock else Icons.Rounded.LockOpen, if (on) Str.t(R.string.locked) else Str.t(R.string.unlocked_2),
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
        ChoiceDialog(Str.t(R.string.app_category), categories.map { Words.category(it) }, categories.indexOf(category).coerceAtLeast(0), onPick = { category = categories[it] }, onDismiss = { categoriesOpen = false })
    }
}

private fun ruleSummary(pkg: String): String {
    val r = Store.rule(pkg)
    val parts = ArrayList<String>()
    if (r.relock >= 0) parts.add(relockLabel(r.relock, r.delaySec))
    if (r.fakeCrash) parts.add(Str.t(R.string.crash_cover))
    if (r.notif == NotifMode.MASK) parts.add(Str.t(R.string.notifications_masked))
    if (r.notif == NotifMode.HIDE) parts.add(Str.t(R.string.notifications_hidden))
    if (pkg in Store.quickGroup) parts.add(Str.t(R.string.quick_lock))
    return parts.joinToString(" · ")
}

val RELOCK_OPTIONS = listOf(
    Triple(R.string.relock_leave, Relock.IMMEDIATE, 0),
    Triple(R.string.relock_1_minute, Relock.DELAY, 60),
    Triple(R.string.relock_30_seconds, Relock.DELAY, 30),
    Triple(R.string.relock_5_minutes, Relock.DELAY, 300),
    Triple(R.string.relock_15_minutes, Relock.DELAY, 900),
    Triple(R.string.relock_30_minutes, Relock.DELAY, 1800),
    Triple(R.string.relock_1_hour, Relock.DELAY, 3600),
    Triple(R.string.relock_screen_off, Relock.SCREEN_OFF, 0),
)

fun relockLabel(mode: Int, delaySec: Int): String = when (mode) {
    Relock.IMMEDIATE -> Str.t(R.string.relocks_leaving)
    Relock.DELAY -> if (delaySec < 60 || delaySec % 60 != 0) Str.f(R.string.relocks_seconds, delaySec) else Str.f(R.string.relocks_minutes, delaySec / 60)
    else -> Str.t(R.string.relocks_screen_off)
}

/** The same rule in a few words, for the value beside a setting. */
fun relockValue(mode: Int, delaySec: Int): String = when (mode) {
    Relock.IMMEDIATE -> Str.t(R.string.value_leaving)
    Relock.DELAY -> if (delaySec < 60 || delaySec % 60 != 0) Str.f(R.string.value_seconds, delaySec) else Str.f(R.string.value_minutes, delaySec / 60)
    else -> Str.t(R.string.value_screen_off)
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
                Icons.Rounded.Timer, Str.t(R.string.relock_rule),
                if (rule.relock < 0) Str.t(R.string.using_your_default) else Str.t(R.string.set_just_for_this_app),
                value = if (rule.relock < 0) Str.t(R.string.t_default) else relockValue(rule.relock, rule.delaySec),
                onClick = { relockDialog = true },
            )
            SwitchRow(Icons.Rounded.BugReport, Str.t(R.string.crash_cover), Str.t(R.string.shows_a_fake_keeps_stopping_message), checked = rule.fakeCrash) {
                Store.setRule(app.pkg, rule.copy(fakeCrash = it))
            }
            RowItem(
                Icons.Rounded.NotificationsOff, Str.t(R.string.notification_privacy),
                when {
                    !isLocked -> Str.t(R.string.applies_once_the_app_is_locked)
                    rule.notif != NotifMode.OFF && !listener -> Str.t(R.string.needs_notification_access_tap_to_allow)
                    else -> Str.t(R.string.what_shows_when_this_app_sends)
                },
                value = listOf(Str.t(R.string.off), Str.t(R.string.mask), Str.t(R.string.hide))[rule.notif.coerceIn(0, 2)],
                onClick = { if (rule.notif != NotifMode.OFF && !listener) Perms.openNotifListener(activity) else notifDialog = true },
            )
            SwitchRow(Icons.Rounded.Bolt, Str.t(R.string.in_the_quick_lock_list), Str.t(R.string.locks_when_you_tap_the_widget), checked = app.pkg in Store.quickGroup) {
                Store.quickGroup = if (it) Store.quickGroup + app.pkg else Store.quickGroup - app.pkg
            }
            SwitchRow(Icons.Rounded.People, Str.t(R.string.allowed_in_hand_over_mode), Str.t(R.string.opens_without_your_code_while_hand), checked = app.pkg in Store.handoverAllowed) {
                Store.handoverAllowed = if (it) Store.handoverAllowed + app.pkg else Store.handoverAllowed - app.pkg
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.End) {
                if (rule != AppRule()) TextButton(onClick = { Store.setRule(app.pkg, AppRule()) }) { Text(Str.t(R.string.reset_options)) }
                TextButton(onClick = onDismiss) { Text(Str.t(R.string.done)) }
            }
        }
    }

    if (relockDialog) {
        val options = listOf(Str.t(R.string.use_my_default)) + RELOCK_OPTIONS.map { Str.t(it.first) } + Str.t(R.string.custom_interval)
        ChoiceDialog(Str.f(R.string.relock, app.label), options, if (rule.relock < 0) 0 else relockIndex(rule.relock, rule.delaySec) + 1, onPick = { i ->
            if (i == 0) Store.setRule(app.pkg, rule.copy(relock = -1, delaySec = 60))
            else if (i == options.lastIndex) customDelay = true
            else Store.setRule(app.pkg, rule.copy(relock = RELOCK_OPTIONS[i - 1].second, delaySec = RELOCK_OPTIONS[i - 1].third.coerceAtLeast(1)))
        }, onDismiss = { relockDialog = false })
    }
    if (customDelay) CustomDelayDialog(rule.delaySec, onPick = { Store.setRule(app.pkg, rule.copy(relock = Relock.DELAY, delaySec = it)) }, onDismiss = { customDelay = false })
    if (notifDialog) {
        ChoiceDialog(
            Str.f(R.string.notifications_from, app.label),
            listOf(Str.t(R.string.off_show_them_as_normal), Str.t(R.string.mask_show_that_something_arrived_hide), Str.t(R.string.hide_remove_them_and_keep_them)),
            rule.notif.coerceIn(0, 2),
            onPick = { i ->
                Store.setRule(app.pkg, rule.copy(notif = i))
                if (i != NotifMode.OFF && !Perms.notifListener(activity)) Perms.openNotifListener(activity)
            },
            onDismiss = { notifDialog = false },
        )
    }
}
