// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import uk.jj.ilock.Str
import uk.jj.ilock.R
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.jj.ilock.data.AppRepo
import uk.jj.ilock.data.Event
import uk.jj.ilock.data.EventLog
import uk.jj.ilock.data.Perms
import uk.jj.ilock.data.Store
import uk.jj.ilock.service.Guard
import uk.jj.ilock.service.Quick
import uk.jj.ilock.service.QuickLockWidget

@Composable
fun HomeTab(activity: MainActivity, onOpenPerms: () -> Unit, onOpenApps: () -> Unit, onOpenActivity: () -> Unit) {
    val tick = activity.resumeTick
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(if (Store.pauseUntil > now) 1000 else 3000)
        }
    }
    val a11y = remember(tick, now) { Perms.accessibility(activity) && Guard.a11y != null }
    val usage = remember(tick, now) { Perms.usage(activity) }
    val overlay = remember(tick, now) { Perms.overlay(activity) }
    val battery = remember(tick, now) { Perms.battery(activity) }
    val canDetect = a11y || (usage && overlay && uk.jj.ilock.service.WatchService.running)
    val paused = Store.pauseUntil > now
    var quickPicker by remember { mutableStateOf(false) }
    var handoverPicker by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("iLock")

        // Status
        val (headline, detail, colours, icon) = when {
            !Store.masterOn -> Status(Str.t(R.string.protection_is_off), Str.t(R.string.turn_it_back_on_in_settings), listOf(Color(0xFF4B5563), Color(0xFF1F2937)), Icons.Rounded.Warning)
            !canDetect -> Status(Str.t(R.string.not_protecting_yet), Str.t(R.string.ilock_cannot_see_which_app_is), listOf(Color(0xFFB45309), Color(0xFF7C2D12)), Icons.Rounded.Warning)
            Store.handoverOn -> Status(Str.t(R.string.hand_over_mode), Str.t(R.string.everything_is_locked_except_the_apps), listOf(Color(0xFF7C3AED), Color(0xFF4C1D95)), Icons.Rounded.People)
            paused -> Status(Str.f(R.string.paused_remaining, formatWait(Store.pauseUntil - now)), Str.f(R.string.resumes_at, formatClock(Store.pauseUntil)), listOf(Color(0xFFB45309), Color(0xFF7C2D12)), Icons.Rounded.PauseCircle)
            else -> Status(if (Store.locked.isEmpty() && !Store.quickOn) Str.t(R.string.ready_to_protect) else Str.t(R.string.protection_active), Str.f(if (a11y) R.string.selected_instant_route else R.string.selected_usage_route, Store.locked.size), listOf(Tone.BlueDeep, Color(0xFF12305F)), Icons.Rounded.Shield)
        }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(colours)).padding(22.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(headline, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(detail, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (Store.masterOn && canDetect && !paused && !Store.handoverOn) {
                    Text(Str.f(R.string.selected_available, Store.locked.size, AppRepo.apps.size), color = Color.White.copy(alpha = .92f), style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.material3.LinearProgressIndicator(progress = { if (AppRepo.apps.isEmpty()) 0f else (Store.locked.size.toFloat() / AppRepo.apps.size).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape), color = Color.White, trackColor = Color.White.copy(alpha = .22f))
                    Spacer(Modifier.height(16.dp))
                }
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroButton(Icons.Rounded.Lock, Str.t(R.string.lock_now)) {
                        Guard.lockNow()
                        Toast.makeText(activity, Str.t(R.string.every_locked_app_will_ask_for), Toast.LENGTH_SHORT).show()
                    }
                    if (paused) HeroButton(Icons.Rounded.PlayCircle, Str.t(R.string.resume)) { Store.pauseUntil = 0L }
                    else HeroButton(Icons.Rounded.PauseCircle, Str.f(R.string.pause_minutes, Store.pauseMinutes)) { Store.pauseUntil = System.currentTimeMillis() + Store.pauseMinutes * 60_000L; now = System.currentTimeMillis() }
                }
            }
        }

        // Things that need fixing
        if (!canDetect || !overlay || !battery || (!a11y && usage)) {
            SectionTitle(Str.t(R.string.needs_attention))
            Panel {
                if (!canDetect) RowItem(Icons.Rounded.Warning, Str.t(R.string.locking_is_not_working), Str.t(R.string.turn_on_instant_locking_in_permissions), tint = Tone.Red, onClick = onOpenPerms)
                else if (!a11y) RowItem(Icons.Rounded.Warning, Str.t(R.string.using_the_slower_back_up), Str.t(R.string.turn_on_the_accessibility_service_for), tint = Tone.Amber, onClick = onOpenPerms)
                if (!overlay) RowItem(Icons.Rounded.Warning, Str.t(R.string.lock_can_be_slow_to_appear), Str.t(R.string.allow_display_over_other_apps), tint = Tone.Amber, onClick = onOpenPerms)
                if (!battery) RowItem(Icons.Rounded.Warning, Str.t(R.string.android_may_put_ilock_to_sleep), Str.t(R.string.remove_the_battery_limit), tint = Tone.Amber, onClick = onOpenPerms)
            }
        }

        // Counters
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("${Store.locked.size}", Str.t(R.string.locked_apps), onOpenApps)
            Stat("${remember(EventLog.items.toList(), now / 60_000) { EventLog.failsToday() }}", Str.t(R.string.wrong_tries_today), onOpenActivity)
            Stat("${EventLog.items.count { it.kind == Event.INTRUDER }}", Str.t(R.string.break_in_photos), onOpenActivity)
        }

        // Quick controls
        SectionTitle(Str.t(R.string.quick_controls))
        Panel {
            RowItem(
                Icons.Rounded.Bolt, Str.t(R.string.quick_lock),
                if (Store.quickGroup.isEmpty()) Str.t(R.string.choose_apps_to_lock_in_one)
                else Str.q(R.plurals.quick_apps, Store.quickGroup.size, Store.quickGroup.size),
                onClick = { quickPicker = true },
                trailing = {
                    Switch(checked = Store.quickOn, onCheckedChange = { if (it) Quick.turnOn(activity, toast = false) else Quick.turnOff(activity) })
                },
            )
            RowDivider()
            RowItem(
                Icons.Rounded.People, Str.t(R.string.hand_over_mode),
                if (Store.handoverAllowed.isEmpty()) Str.t(R.string.choose_the_apps_someone_else_may)
                else Str.q(R.plurals.handover_apps, Store.handoverAllowed.size, Store.handoverAllowed.size),
                tint = Color(0xFFA78BFA),
                onClick = { handoverPicker = true },
                trailing = {
                    Switch(checked = Store.handoverOn, onCheckedChange = {
                        Store.handoverOn = it
                        if (it) Guard.lockNow()
                    })
                },
            )
            RowDivider()
            RowItem(Icons.Rounded.Widgets, Str.t(R.string.add_the_quick_lock_widget), Str.t(R.string.a_home_screen_button_that_locks), onClick = {
                val mgr = AppWidgetManager.getInstance(activity)
                if (mgr.isRequestPinAppWidgetSupported) {
                    mgr.requestPinAppWidget(ComponentName(activity, QuickLockWidget::class.java), null, null)
                } else {
                    Toast.makeText(activity, Str.t(R.string.press_and_hold_your_home_screen), Toast.LENGTH_LONG).show()
                }
            })
        }

        // Suggestions
        val suggestions = remember(AppRepo.apps.size, Store.locked) { AppRepo.suggestions().take(6) }
        if (suggestions.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionTitle(Str.t(R.string.worth_locking)) }
                TextButton(onClick = { Store.locked = Store.locked + suggestions.map { it.pkg } }) { Text(Str.t(R.string.lock_all)) }
            }
            Panel {
                suggestions.forEachIndexed { i, a ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.pkg, 40)
                        Spacer(Modifier.width(14.dp))
                        Text(a.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Button(
                            onClick = { Store.setLocked(a.pkg, true) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                        ) { Text(Str.t(R.string.lock_2)) }
                    }
                    if (i < suggestions.size - 1) RowDivider()
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (quickPicker) {
        AppPickerDialog(
            Str.t(R.string.quick_lock_list), Str.t(R.string.these_apps_lock_when_you_tap),
            Store.quickGroup, onDone = { Store.quickGroup = it }, onDismiss = { quickPicker = false },
        )
    }
    if (handoverPicker) {
        AppPickerDialog(
            Str.t(R.string.allowed_in_hand_over_mode), Str.t(R.string.only_these_apps_open_without_your),
            Store.handoverAllowed, onDone = { Store.handoverAllowed = it }, onDismiss = { handoverPicker = false },
        )
    }
}

private data class Status(val headline: String, val detail: String, val colours: List<Color>, val icon: ImageVector)

@Composable
private fun HeroButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
private fun RowScope.Stat(value: String, label: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large,
        modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.large).clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
