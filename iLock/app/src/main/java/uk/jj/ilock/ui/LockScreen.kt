// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import uk.jj.ilock.Words
import uk.jj.ilock.Str
import uk.jj.ilock.R
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.jj.ilock.data.AppRepo
import uk.jj.ilock.data.Auth
import uk.jj.ilock.data.CredType
import uk.jj.ilock.data.Store
import kotlin.math.roundToInt

fun biometricReady(ctx: Context): Boolean =
    BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

fun showBiometric(activity: FragmentActivity, title: String, onOk: () -> Unit) {
    if (Auth.lockoutRemainingMs() > 0) return
    try {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                Auth.onSuccess()
                onOk()
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setNegativeButtonText(Str.t(R.string.use_code))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .setConfirmationRequired(false)
            .build()
        prompt.authenticate(info)
    } catch (_: Exception) {
    }
}

/** The lock screen background: tinted with the locked app's own colour when the smart theme is on. */
@Composable
fun lockBrush(pkg: String?): Brush {
    val ctx = LocalContext.current
    val tint = remember(pkg, Store.smartTheme) {
        if (pkg != null && Store.smartTheme) AppRepo.colour(ctx, pkg) else null
    }
    val top = if (tint != null) Color(ColorUtils.blendARGB(tint, 0xFF0A0E14.toInt(), 0.55f)) else Color(ColorUtils.blendARGB(if (Store.lockTheme == 12) Store.customColour else LOCK_PALETTES[Store.lockTheme.coerceIn(0, 11)].second.toInt(), 0xFF0A0E14.toInt(), 0.28f))
    return Brush.verticalGradient(listOf(top, Tone.Ink, Tone.Ink))
}

@Composable
fun AppIcon(pkg: String, size: Int, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, pkg, AppRepo.generation) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AppRepo.icon(ctx, pkg)?.asImageBitmap() }
    }
    val picture = bmp
    if (picture != null) {
        Image(picture, null, modifier.size(size.dp).clip(RoundedCornerShape((size * 0.24f).dp)))
    } else {
        Box(modifier.size(size.dp).clip(RoundedCornerShape((size * 0.24f).dp)).background(Tone.Blue.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size((size * 0.5f).dp))
        }
    }
}

fun promptFor(type: Int): String = when (type) {
    CredType.PATTERN -> Str.t(R.string.draw_your_pattern)
    CredType.KNOCK -> Str.t(R.string.tap_your_knock_code)
    CredType.PASSWORD -> Str.t(R.string.enter_your_password)
    else -> Str.t(R.string.enter_your_pin)
}

/**
 * The full lock screen, used over locked apps and to get into iLock itself.
 * Handles checking the code, wrong-attempt waits and the shake on a wrong code.
 */
@Composable
fun LockScreen(
    title: String,
    pkg: String?,
    biometric: Boolean,
    onBiometric: () -> Unit,
    onForgot: () -> Unit,
    onVerified: () -> Unit,
    onFailed: (Auth.Fail) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var resetKey by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var remaining by remember { mutableLongStateOf(Auth.lockoutRemainingMs()) }
    val shake = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val style = lockPadStyle(Color.White, Tone.Blue)

    LaunchedEffect(Unit) {
        while (true) {
            remaining = Auth.lockoutRemainingMs()
            delay(500)
        }
    }

    fun submit(input: String) {
        if (checking || remaining > 0) return
        checking = true
        scope.launch {
            if (Auth.check(input)) {
                Auth.onSuccess()
                fade.animateTo(0.7f, tween(125))
                onVerified()
            } else {
                val f = Auth.onFail()
                onFailed(f)
                error = true
                if (Store.vibrateWrong) view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                for (x in listOf(18f, -18f, 12f, -12f, 6f, 0f)) shake.animateTo(x, tween(55))
                delay(150)
                error = false
                resetKey++
                remaining = Auth.lockoutRemainingMs()
            }
            checking = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(lockBrush(pkg)).systemBarsPadding().imePadding()) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).alpha(fade.value),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (pkg != null) AppIcon(pkg, 68) else Box(
                Modifier.size(68.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
            Spacer(Modifier.height(14.dp))
            Text(title, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(6.dp))
            val locked = remaining > 0
            Text(
                if (locked) Str.f(R.string.too_many_wrong_tries_try_again, formatWait(remaining)) else promptFor(Store.credType),
                color = if (locked) Tone.Amber else Color.White.copy(alpha = 0.7f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
        Box(Modifier.offset { IntOffset(shake.value.roundToInt(), 0) }) {
            CredentialPad(Store.credType, Store.credLen, style, enabled = remaining <= 0 && !checking, resetKey = resetKey, error = error, onSubmit = ::submit)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp).height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onForgot) { Text(Str.t(R.string.forgot_code), color = Color.White.copy(alpha = 0.7f)) }
            if (biometric) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).clickable(onClick = onBiometric),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Fingerprint, Str.t(R.string.use_fingerprint_or_face), tint = Color.White, modifier = Modifier.size(30.dp)) }
            } else Spacer(Modifier.width(52.dp))
        }
    }
    }
}

fun formatWait(ms: Long): String {
    val s = ((ms + 999) / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}

/** Getting back in with the recovery code or the security question, when the code is forgotten. */
@Composable
fun RecoveryPanel(onBack: () -> Unit, onRecovered: () -> Unit, onFailed: (Auth.Fail) -> Unit) {
    val scope = rememberCoroutineScope()
    val hasQuestion = Store.secQuestion.isNotEmpty() && Store.secHash.isNotEmpty()
    var useQuestion by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var remaining by remember { mutableLongStateOf(Auth.lockoutRemainingMs()) }

    LaunchedEffect(Unit) {
        while (true) {
            remaining = Auth.lockoutRemainingMs()
            delay(500)
        }
    }

    Column(
        Modifier.fillMaxSize().background(lockBrush(null)).systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(40.dp))
        Text(Str.t(R.string.forgot_your_code), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            Str.t(R.string.prove_it_is_you_then_choose),
            color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        if (hasQuestion) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chip = FilterChipDefaults.filterChipColors(
                    labelColor = Color.White.copy(alpha = 0.8f),
                    selectedContainerColor = Tone.Blue,
                    selectedLabelColor = Color.White,
                )
                FilterChip(!useQuestion, { useQuestion = false; text = ""; message = "" }, { Text(Str.t(R.string.recovery_code)) }, colors = chip)
                FilterChip(useQuestion, { useQuestion = true; text = ""; message = "" }, { Text(Str.t(R.string.security_question)) }, colors = chip)
            }
            Spacer(Modifier.height(20.dp))
        }
        Text(
            if (useQuestion) Words.question(Store.secQuestion) else Str.t(R.string.enter_the_12_character_recovery_code),
            color = Color.White, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(80); message = "" },
            singleLine = true,
            placeholder = { Text(if (useQuestion) Str.t(R.string.your_answer) else "XXXX-XXXX-XXXX") },
            keyboardOptions = KeyboardOptions(
                capitalization = if (useQuestion) KeyboardCapitalization.None else KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Tone.Blue,
                unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                cursorColor = Tone.Blue,
                focusedPlaceholderColor = Color.White.copy(alpha = 0.4f),
                unfocusedPlaceholderColor = Color.White.copy(alpha = 0.4f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        val wait = remaining > 0
        Text(
            if (wait) Str.f(R.string.too_many_wrong_tries_try_again, formatWait(remaining)) else message,
            color = Tone.Amber, fontSize = 14.sp, modifier = Modifier.height(22.dp),
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                busy = true
                scope.launch {
                    val ok = if (useQuestion) Auth.checkAnswer(text) else Auth.checkRecovery(text)
                    if (ok) {
                        Auth.onSuccess()
                        onRecovered()
                    } else {
                        onFailed(Auth.onFail())
                        message = Str.t(R.string.that_does_not_match)
                        remaining = Auth.lockoutRemainingMs()
                    }
                    busy = false
                }
            },
            enabled = !busy && !wait && text.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = Tone.Blue, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(Str.t(R.string.verify)) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack) { Text(Str.t(R.string.back), color = Color.White.copy(alpha = 0.8f)) }
    }
}

/** Disguise: looks like the app has crashed. Press and hold the heading to reach the real lock. */
@Composable
fun FakeCrash(label: String, onClose: () -> Unit, onReveal: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(horizontal = 28.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF252A33)).padding(24.dp),
        ) {
            Text(
                Str.f(R.string.keeps_stopping, label),
                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.combinedClickable(onClick = {}, onLongClick = onReveal),
            )
            Spacer(Modifier.height(20.dp))
            Text(Str.t(R.string.app_info), color = Color.White.copy(alpha = 0.9f), fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onClose).padding(vertical = 12.dp))
            Text(Str.t(R.string.close_app), color = Color.White.copy(alpha = 0.9f), fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onClose).padding(vertical = 12.dp))
        }
    }
}
