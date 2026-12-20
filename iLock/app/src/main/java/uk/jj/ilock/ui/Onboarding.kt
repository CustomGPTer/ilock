// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Pattern
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.ilock.data.Auth
import uk.jj.ilock.data.CredType
import uk.jj.ilock.data.Perms
import uk.jj.ilock.data.Store
import uk.jj.ilock.service.Guard
import kotlinx.coroutines.launch

@Composable
fun Onboarding(activity: MainActivity, onFinished: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }
    when (step) {
        0 -> Welcome { step = 1 }
        1 -> CodeSetupFlow(title = "Create your code", onBack = { step = 0 }) { step = 2 }
        2 -> RecoverySetup(first = true) { step = 3 }
        else -> PermissionList(activity, onboarding = true, onBack = null) {
            Store.setupDone = true
            Guard.ensureRunning()
            onFinished()
        }
    }
}

@Composable
private fun Welcome(onStart: () -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF12305F), Tone.Ink, Tone.Ink)))
            .systemBarsPadding().padding(28.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        Box(
            Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Tone.Blue, Tone.BlueDeep))),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size(44.dp)) }
        Spacer(Modifier.height(28.dp))
        Text("iLock", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold)
        Text("Your apps. Your code. Nobody else.", color = Color.White.copy(alpha = 0.75f), fontSize = 18.sp)
        Spacer(Modifier.height(40.dp))
        Point(Icons.Rounded.Shield, "Locks any app", "PIN, password, pattern, knock code or fingerprint.")
        Point(Icons.Rounded.CloudOff, "Cannot go online", "iLock has no internet permission. Nothing leaves this phone.")
        Point(Icons.Rounded.VisibilityOff, "No adverts, ever", "No ads, no premium tier, no tracking.")
        Spacer(Modifier.weight(1f))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) {
            Text("Get started", fontSize = 17.sp)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Point(icon: ImageVector, title: String, text: String) {
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(text, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
        }
    }
}

private class Method(val label: String, val hint: String, val icon: ImageVector, val type: Int, val length: Int)

private val METHODS = listOf(
    Method("4-digit PIN", "Quick to type", Icons.Rounded.Dialpad, CredType.PIN, 4),
    Method("6-digit PIN", "Stronger, still quick", Icons.Rounded.Pin, CredType.PIN, 6),
    Method("PIN of any length", "4 to 16 digits, hides how long it is", Icons.Rounded.Pin, CredType.PIN, 0),
    Method("Password", "Letters, numbers and symbols", Icons.Rounded.Password, CredType.PASSWORD, 0),
    Method("Pattern", "Join at least 4 dots", Icons.Rounded.Pattern, CredType.PATTERN, 0),
    Method("Knock code", "Tap 4 to 8 times on four squares", Icons.Rounded.GridView, CredType.KNOCK, 0),
)

/** Choose a kind of code, enter it, then enter it again to confirm. Used at setup, on change and after recovery. */
@Composable
fun CodeSetupFlow(title: String, onBack: (() -> Unit)?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var saving by remember { mutableStateOf(false) }
    var method by remember { mutableStateOf<Method?>(null) }
    var first by remember { mutableStateOf("") }
    var resetKey by remember { mutableIntStateOf(0) }
    var mismatch by remember { mutableStateOf(false) }
    val m = method

    BackHandler(enabled = m != null || onBack != null) {
        when {
            first.isNotEmpty() -> { first = ""; mismatch = false; resetKey++ }
            m != null -> method = null
            else -> onBack?.invoke()
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding()) {
        val stepBack: () -> Unit = {
            if (first.isNotEmpty()) {
                first = ""
                mismatch = false
                resetKey++
            } else method = null
        }
        ScreenHeader(title, onBack = if (m != null) stepBack else onBack)
        if (m == null) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Text(
                    "Pick how you want to unlock. You can change this later in Settings.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                )
                Panel {
                    METHODS.forEachIndexed { i, it ->
                        RowItem(it.icon, it.label, it.hint, onClick = { method = it; first = ""; mismatch = false; resetKey++ })
                        if (i < METHODS.size - 1) RowDivider()
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        } else {
            val confirming = first.isNotEmpty()
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(if (confirming) "Enter it again to confirm" else "Set your ${m.label.lowercase()}", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (mismatch) "Those did not match. Start again." else m.hint,
                        color = if (mismatch) Tone.Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val style = PadStyle(content = MaterialTheme.colorScheme.onBackground, accent = MaterialTheme.colorScheme.primary)
                // While confirming a knock code the pad knows how many taps to expect.
                val length = if (m.type == CredType.KNOCK && confirming) first.length else m.length
                CredentialPad(m.type, length, style, enabled = !saving, resetKey = resetKey, error = false) { entered ->
                    if (!confirming) {
                        first = entered
                        mismatch = false
                        resetKey++
                    } else if (entered == first) {
                        val stored = if (m.type == CredType.KNOCK) first.length else m.length
                        saving = true
                        scope.launch {
                            try { Auth.setCredential(m.type, stored, entered); Auth.onSuccess(); onDone() }
                            catch (_: Exception) { android.widget.Toast.makeText(ctx, "Unable to save code. Try again.", android.widget.Toast.LENGTH_LONG).show(); first = ""; resetKey++ }
                            finally { saving = false }
                        }
                    } else {
                        first = ""
                        mismatch = true
                        resetKey++
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

val QUESTIONS = listOf(
    "What was the name of your primary school teacher?",
    "What was the first film you saw at the cinema?",
    "What was the name of your first pet?",
    "What is your magic keyword?",
)

/** Shows the recovery code once and offers an optional security question. */
@Composable
fun RecoverySetup(first: Boolean, onDone: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val code = remember { Auth.newRecoveryCode() }
    var saved by remember { mutableStateOf(false) }
    var useQuestion by rememberSaveable { mutableStateOf(false) }
    var question by rememberSaveable { mutableIntStateOf(0) }
    var answer by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        ScreenHeader(if (first) "Save your recovery code" else "New recovery code")
        Text(
            "If you forget your code, this is how you get back in. Write it down and keep it somewhere safe. It is shown once.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
        )
        Panel {
            Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(code, fontFamily = FontFamily.Monospace, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("iLock recovery code", code)
                    if (Build.VERSION.SDK_INT >= 33 && Store.privateClipboardPreview) clip.description.extras = android.os.PersistableBundle().apply {
                        putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                    }
                    cm.setPrimaryClip(clip)
                }) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copy")
                }
            }
        }
        Row(Modifier.fillMaxWidth().clickable { saved = !saved }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = saved, onCheckedChange = { saved = it })
            Text("I have saved this code somewhere safe")
        }
        SectionTitle("Optional")
        Panel {
            SwitchRow(Icons.Rounded.Password, "Add a security question", "Easier to remember, but someone who knows you could guess it", checked = useQuestion) { useQuestion = it }
            if (useQuestion) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    QUESTIONS.forEachIndexed { i, q ->
                        Row(Modifier.fillMaxWidth().clickable { question = i }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(selected = question == i, onClick = { question = i })
                            Text(q, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = answer, onValueChange = { answer = it.take(60) }, singleLine = true,
                        placeholder = { Text("Your answer") }, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                saving = true
                scope.launch {
                    try { Auth.confirmRecovery(code, if (useQuestion) QUESTIONS[question] else "", if (useQuestion) answer else ""); onDone() }
                    catch (_: Exception) { android.widget.Toast.makeText(ctx, "Unable to save recovery settings. Try again.", android.widget.Toast.LENGTH_LONG).show() }
                    finally { saving = false }
                }
            },
            enabled = !saving && saved && (!useQuestion || answer.isNotBlank()),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(18.dp),
        ) { Text(if (saving) "Saving…" else "Continue") }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun PermissionScreen(activity: MainActivity, onBack: () -> Unit) {
    PermissionList(activity, onboarding = false, onBack = onBack, onDone = onBack)
}

/** The permission checklist: used at setup and from Settings. Re-checks every time you come back to iLock. */
@Composable
fun PermissionList(activity: MainActivity, onboarding: Boolean, onBack: (() -> Unit)?, onDone: () -> Unit) {
    val tick = activity.resumeTick
    var bump by remember { mutableIntStateOf(0) }
    val state = remember(tick, bump) {
        listOf(
            Perms.accessibility(activity), Perms.usage(activity), Perms.overlay(activity),
            Perms.battery(activity), Perms.notifications(activity),
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Perms.openAppNotifications(activity)
        bump++
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        ScreenHeader(if (onboarding) "Switch on protection" else "Permissions", onBack = onBack)
        Text(
            "iLock needs to see which app is open so it can lock it. Instant locking does that best. Without it, usage access plus Display over other apps together do the same job a little slower.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
        )
        PermCard(
            Icons.Rounded.Accessibility, "Instant locking", "Accessibility service. Recommended.",
            "Locks the moment an app opens. Tap Enable, choose iLock under Installed apps and switch it on. " +
                "If Android says it is a restricted setting, come back and tap Blocked?, open the menu at the " +
                "top right of that screen, choose Allow restricted settings, then tap Enable again.",
            state[0],
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { Perms.openAccessibility(activity) }) { Text("Enable") }
                OutlinedButton(onClick = { Perms.openAppInfo(activity) }) { Text("Blocked? App info") }
            }
        }
        PermCard(
            Icons.Rounded.QueryStats, "Usage access", "Back-up way to lock, and needed for the reports",
            "With Display over other apps, this locks apps if the accessibility service is ever switched off.",
            state[1],
        ) { Button(onClick = { Perms.openUsage(activity) }) { Text("Allow") } }
        PermCard(
            Icons.Rounded.Layers, "Display over other apps", "Covers a locked app instantly",
            "Lets the lock appear before any of the app can be seen.",
            state[2],
        ) { Button(onClick = { Perms.openOverlay(activity) }) { Text("Allow") } }
        PermCard(
            Icons.Rounded.BatteryChargingFull, "No battery limits", "Keeps iLock awake",
            "Stops Android putting iLock to sleep, which would leave apps unlocked.",
            state[3],
        ) { Button(onClick = { Perms.openBattery(activity) }) { Text("Allow") } }
        PermCard(
            Icons.Rounded.Notifications, "Notifications", "Alerts when a new app is installed",
            "Used to offer to lock new apps and for masked notifications.",
            state[4],
        ) {
            Button(onClick = {
                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else Perms.openAppNotifications(activity)
            }) { Text("Allow") }
        }
        Spacer(Modifier.height(16.dp))
        if (onboarding) {
            val ready = state[0] || (state[1] && state[2])
            Button(
                onClick = onDone, enabled = ready,
                modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp),
            ) { Text(if (ready) "Finish" else "Allow instant locking to continue") }
            if (ready && !state[2]) {
                Text(
                    "Tip: allow Display over other apps as well for the cleanest lock.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(6.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PermCard(icon: ImageVector, title: String, subtitle: String, detail: String, granted: Boolean, action: @Composable () -> Unit) {
    Panel(Modifier.padding(vertical = 6.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, if (granted) Tone.Green else MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (granted) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(Tone.Green.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, "On", tint = Tone.Green, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (!granted) {
                Spacer(Modifier.height(10.dp))
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                action()
            }
        }
    }
}
