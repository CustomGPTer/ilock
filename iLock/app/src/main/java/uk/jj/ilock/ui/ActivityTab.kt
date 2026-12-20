// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraFront
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import uk.jj.ilock.data.AppRepo
import uk.jj.ilock.data.Event
import uk.jj.ilock.data.EventLog
import uk.jj.ilock.data.NotifLog
import java.io.File

@Composable
fun ActivityTab() {
    val ctx = LocalContext.current
    var view by rememberSaveable { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableIntStateOf(0) }
    var dateFilter by remember { mutableStateOf(false) }
    var deleteEvent by remember { mutableStateOf<Event?>(null) }
    var deleteNotif by remember { mutableStateOf<uk.jj.ilock.data.HiddenNotif?>(null) }
    var photo by remember { mutableStateOf<Event?>(null) }
    val own = ctx.packageName

    fun name(pkg: String) = if (pkg == own) "iLock" else AppRepo.label(ctx, pkg)
    val now = System.currentTimeMillis()
    fun matches(pkg: String, time: Long, extra: String = "") = (days == 0 || time >= now - days * 86_400_000L) && (query.isBlank() || name(pkg).contains(query, true) || extra.contains(query, true))

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Activity", action = {
            IconButton(onClick = { confirmClear = true }) { Icon(Icons.Rounded.DeleteSweep, "Clear this list") }
        })
        if (EventLog.fileIssue || NotifLog.fileIssue) Text("Some local records could not be read or saved. Check available device storage.", color = Tone.Amber, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(view == 0, { view = 0 }, { Text("Access log") })
            FilterChip(view == 1, { view = 1 }, { Text("Break-ins") })
            FilterChip(view == 2, { view = 2 }, { Text("Notifications") })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Search records") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, modifier = Modifier.weight(1f))
            TextButton(onClick = { dateFilter = true }) { Text(if (days == 0) "All dates" else "$days days") }
        }
        when (view) {
            0 -> {
                val events = EventLog.items.filter { it.kind != Event.INTRUDER && matches(it.pkg, it.time) }
                if (events.isEmpty()) EmptyState(Icons.Rounded.History, "Nothing yet", "Every unlock and every wrong code on a locked app is listed here.")
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(events) { e ->
                        val (icon, tint, text) = when (e.kind) {
                            Event.FAIL -> Triple(Icons.Rounded.Warning, Tone.Red, "Wrong code on ${name(e.pkg)}")
                            Event.RECOVERY -> Triple(Icons.Rounded.Key, Tone.Amber, "Recovery used to reset the code")
                            Event.LOCKOUT -> Triple(Icons.Rounded.Warning, Tone.Amber, "Temporary lockout on ${name(e.pkg)}")
                            else -> Triple(Icons.Rounded.LockOpen, Tone.Green, "Unlocked ${name(e.pkg)}")
                        }
                        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconBadge(icon, tint)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatStamp(e.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { deleteEvent = e }) { Icon(Icons.Rounded.Delete, "Delete record") }
                            }
                        }
                    }
                }
            }
            1 -> {
                val shots = EventLog.items.filter { it.kind == Event.INTRUDER && matches(it.pkg, it.time) }
                if (shots.isEmpty()) EmptyState(Icons.Rounded.CameraFront, "No break-in photos", "Turn on the intruder photo in Settings to photograph whoever keeps getting the code wrong.")
                LazyVerticalGrid(
                    GridCells.Fixed(2), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(shots) { e ->
                        Column(Modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surface).clickable { photo = e }) {
                            val bmp by androidx.compose.runtime.produceState<ImageBitmap?>(null, e.extra) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadPhoto(File(EventLog.photoDir(), e.extra), 4) } }
                            Box(Modifier.fillMaxWidth().aspectRatio(0.8f).background(Color.Black)) {
                                bmp?.let { Image(it, "Break-in photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                            }
                            Column(Modifier.padding(10.dp)) {
                                Text(name(e.pkg), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatStamp(e.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            else -> {
                if (NotifLog.items.isEmpty()) EmptyState(Icons.Rounded.NotificationsOff, "No hidden notifications", "Set an app's notification privacy to Mask or Hide and what it sends is kept here for you.")
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(NotifLog.items.filter { matches(it.pkg, it.time, if (uk.jj.ilock.data.Store.keepNotificationText) it.title + " " + it.text else "") }) { n ->
                        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
                            Row(Modifier.fillMaxWidth().padding(14.dp)) {
                                AppIcon(n.pkg, 38)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Row {
                                        Text(if (uk.jj.ilock.data.Store.keepNotificationText) n.title.ifEmpty { name(n.pkg) } else name(n.pkg), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text(formatStamp(n.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (uk.jj.ilock.data.Store.keepNotificationText && n.text.isNotEmpty()) Text(n.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { deleteNotif = n }) { Icon(Icons.Rounded.Delete, "Delete record") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (dateFilter) { val options = listOf(0, 1, 7, 30); ChoiceDialog("Date filter", listOf("All dates", "Last 24 hours", "Last 7 days", "Last 30 days"), options.indexOf(days).coerceAtLeast(0), onPick = { days = options[it] }, onDismiss = { dateFilter = false }) }
    deleteEvent?.let { record -> ConfirmDialog("Delete record?", "This cannot be undone.", "Delete", onConfirm = { EventLog.remove(record) }, onDismiss = { deleteEvent = null }) }
    deleteNotif?.let { record -> ConfirmDialog("Delete record?", "This cannot be undone.", "Delete", onConfirm = { NotifLog.remove(record) }, onDismiss = { deleteNotif = null }) }

    if (confirmClear) {
        val what = listOf("the access log", "all break-in photos", "the hidden notifications")[view]
        ConfirmDialog("Clear $what?", "This cannot be undone.", "Clear", onConfirm = {
            when (view) {
                0 -> EventLog.removeAll(EventLog.items.filter { it.kind != Event.INTRUDER })
                1 -> EventLog.removeAll(EventLog.items.filter { it.kind == Event.INTRUDER })
                else -> NotifLog.clear()
            }
        }, onDismiss = { confirmClear = false })
    }

    photo?.let { e ->
        Dialog(onDismissRequest = { photo = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Color.Black).padding(top = 36.dp, bottom = 24.dp)) {
                val bmp by androidx.compose.runtime.produceState<ImageBitmap?>(null, e.extra) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadPhoto(File(EventLog.photoDir(), e.extra), 2) } }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    bmp?.let { Image(it, "Break-in photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))) }
                }
                Text("${name(e.pkg)} · ${formatStamp(e.time)}", color = Color.White, modifier = Modifier.padding(16.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { deleteEvent = e; photo = null }) { Text("Delete", color = Tone.Red) }
                    TextButton(onClick = { photo = null }) { Text("Close", color = Color.White) }
                }
            }
        }
    }
}

private fun loadPhoto(file: File, sample: Int): ImageBitmap? = try {
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val raw = BitmapFactory.decodeFile(file.path, opts)
    // The camera stores which way up the photo is as a tag, so turn the picture to match.
    val orientation = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270f
        else -> 0f
    }
    val flip = orientation in listOf(ExifInterface.ORIENTATION_FLIP_HORIZONTAL, ExifInterface.ORIENTATION_FLIP_VERTICAL, ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE)
    val upright = if (raw != null && (degrees != 0f || flip)) {
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { if (orientation == ExifInterface.ORIENTATION_FLIP_VERTICAL) postScale(1f, -1f) else if (flip) postScale(-1f, 1f); postRotate(degrees) }, true).also { if (it !== raw) raw.recycle() }
    } else raw
    upright?.asImageBitmap()
} catch (_: Throwable) {
    null
}
