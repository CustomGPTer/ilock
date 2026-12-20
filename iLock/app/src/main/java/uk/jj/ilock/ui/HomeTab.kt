// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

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
            !Store.masterOn -> Status("Protection is off", "Turn it back on in Settings.", listOf(Color(0xFF4B5563), Color(0xFF1F2937)), Icons.Rounded.Warning)
            !canDetect -> Status("Not protecting yet", "iLock cannot see which app is open. Fix this below.", listOf(Color(0xFFB45309), Color(0xFF7C2D12)), Icons.Rounded.Warning)
            Store.handoverOn -> Status("Hand-over mode", "Everything is locked except the apps you allowed.", listOf(Color(0xFF7C3AED), Color(0xFF4C1D95)), Icons.Rounded.People)
            paused -> Status("Paused · ${formatWait(Store.pauseUntil - now)} remaining", "Resumes at ${formatClock(Store.pauseUntil)}.", listOf(Color(0xFFB45309), Color(0xFF7C2D12)), Icons.Rounded.PauseCircle)
            else -> Status(if (Store.locked.isEmpty() && !Store.quickOn) "Ready to protect" else "Protection active", "${Store.locked.size} selected · ${if (a11y) "Instant route active" else "Usage route active"}", listOf(Tone.BlueDeep, Color(0xFF12305F)), Icons.Rounded.Shield)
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
                    Text("${Store.locked.size} selected / ${AppRepo.apps.size} available", color = Color.White.copy(alpha = .92f), style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.material3.LinearProgressIndicator(progress = { if (AppRepo.apps.isEmpty()) 0f else (Store.locked.size.toFloat() / AppRepo.apps.size).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape), color = Color.White, trackColor = Color.White.copy(alpha = .22f))
                    Spacer(Modifier.height(16.dp))
                }
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroButton(Icons.Rounded.Lock, "Lock now") {
                        Guard.lockNow()
                        Toast.makeText(activity, "Every locked app will ask for your code again", Toast.LENGTH_SHORT).show()
                    }
                    if (paused) HeroButton(Icons.Rounded.PlayCircle, "Resume") { Store.pauseUntil = 0L }
                    else HeroButton(Icons.Rounded.PauseCircle, "Pause ${Store.pauseMinutes} min") { Store.pauseUntil = System.currentTimeMillis() + Store.pauseMinutes * 60_000L; now = System.currentTimeMillis() }
                }
            }
        }

        // Things that need fixing
        if (!canDetect || !overlay || !battery || (!a11y && usage)) {
            SectionTitle("Needs attention")
            Panel {
                if (!canDetect) RowItem(Icons.Rounded.Warning, "Locking is not working", "Turn on instant locking in Permissions", tint = Tone.Red, onClick = onOpenPerms)
                else if (!a11y) RowItem(Icons.Rounded.Warning, "Using the slower back-up", "Turn on the accessibility service for instant locking", tint = Tone.Amber, onClick = onOpenPerms)
                if (!overlay) RowItem(Icons.Rounded.Warning, "Lock can be slow to appear", "Allow Display over other apps", tint = Tone.Amber, onClick = onOpenPerms)
                if (!battery) RowItem(Icons.Rounded.Warning, "Android may put iLock to sleep", "Remove the battery limit", tint = Tone.Amber, onClick = onOpenPerms)
            }
        }

        // Counters
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("${Store.locked.size}", "Locked apps", onOpenApps)
            Stat("${remember(EventLog.items.toList(), now / 60_000) { EventLog.failsToday() }}", "Wrong tries today", onOpenActivity)
            Stat("${EventLog.items.count { it.kind == Event.INTRUDER }}", "Break-in photos", onOpenActivity)
        }

        // Quick controls
        SectionTitle("Quick controls")
        Panel {
            RowItem(
                Icons.Rounded.Bolt, "Quick Lock",
                if (Store.quickGroup.isEmpty()) "Choose apps to lock in one tap from the widget"
                else "${Store.quickGroup.size} app${if (Store.quickGroup.size == 1) "" else "s"} lock in one tap from the widget",
                onClick = { quickPicker = true },
                trailing = {
                    Switch(checked = Store.quickOn, onCheckedChange = { if (it) Quick.turnOn(activity, toast = false) else Quick.turnOff(activity) })
                },
            )
            RowDivider()
            RowItem(
                Icons.Rounded.People, "Hand-over mode",
                if (Store.handoverAllowed.isEmpty()) "Choose the apps someone else may use"
                else "Locks everything except ${Store.handoverAllowed.size} allowed app${if (Store.handoverAllowed.size == 1) "" else "s"}",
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
            RowItem(Icons.Rounded.Widgets, "Add the Quick Lock widget", "A home-screen button that locks without opening iLock", onClick = {
                val mgr = AppWidgetManager.getInstance(activity)
                if (mgr.isRequestPinAppWidgetSupported) {
                    mgr.requestPinAppWidget(ComponentName(activity, QuickLockWidget::class.java), null, null)
                } else {
                    Toast.makeText(activity, "Press and hold your home screen, choose Widgets, then iLock", Toast.LENGTH_LONG).show()
                }
            })
        }

        // Suggestions
        val suggestions = remember(AppRepo.apps.size, Store.locked) { AppRepo.suggestions().take(6) }
        if (suggestions.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionTitle("Worth locking") }
                TextButton(onClick = { Store.locked = Store.locked + suggestions.map { it.pkg } }) { Text("Lock all") }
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
                        ) { Text("Lock") }
                    }
                    if (i < suggestions.size - 1) RowDivider()
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (quickPicker) {
        AppPickerDialog(
            "Quick Lock list", "These apps lock when you tap the widget or tile, even if they are not normally locked.",
            Store.quickGroup, onDone = { Store.quickGroup = it }, onDismiss = { quickPicker = false },
        )
    }
    if (handoverPicker) {
        AppPickerDialog(
            "Allowed in hand-over mode", "Only these apps open without your code while hand-over mode is on.",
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
