// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import uk.jj.ilock.Str
import uk.jj.ilock.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ripple
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.ilock.data.CredType
import uk.jj.ilock.data.Store

/** How the pads look and behave. Setup screens use plain defaults; the lock screen follows the settings. */
data class PadStyle(
    val content: Color,
    val accent: Color,
    val scramble: Boolean = false,
    val hidePresses: Boolean = false,
    val invisiblePattern: Boolean = false,
    val haptics: Boolean = true,
)

@Composable
fun lockPadStyle(content: Color, accent: Color) = PadStyle(
    content = content,
    accent = accent,
    scramble = Store.scrambleKeys,
    hidePresses = Store.hidePresses,
    invisiblePattern = Store.invisiblePattern,
    haptics = Store.vibrateTouch,
)

/**
 * One entry pad for whichever kind of code is in use.
 * [length] 0 means "any length, confirm with a button". [resetKey] changes to clear the pad.
 */
@Composable
fun CredentialPad(
    type: Int,
    length: Int,
    style: PadStyle,
    enabled: Boolean,
    resetKey: Int,
    error: Boolean,
    onSubmit: (String) -> Unit,
) {
    when (type) {
        CredType.PATTERN -> PatternPad(style, enabled, resetKey, error, onSubmit)
        CredType.KNOCK -> KnockPad(length, style, enabled, resetKey, error, onSubmit)
        CredType.PASSWORD -> PasswordPad(style, enabled, resetKey, error, onSubmit)
        else -> PinPad(length, style, enabled, resetKey, error, onSubmit)
    }
}

@Composable
private fun Dots(total: Int, filled: Int, style: PadStyle, error: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(18.dp)) {
        val shown = if (total > 0) total else filled.coerceAtLeast(1)
        repeat(shown) { i ->
            val on = i < filled
            Box(
                Modifier
                    .size(if (on) 14.dp else 12.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            error -> Tone.Red
                            on -> style.content
                            else -> style.content.copy(alpha = 0.22f)
                        }
                    )
            )
        }
    }
}

@Composable
fun PinPad(length: Int, style: PadStyle, enabled: Boolean, resetKey: Int, error: Boolean, onSubmit: (String) -> Unit) {
    var pin by remember(resetKey) { mutableStateOf("") }
    val order = remember(resetKey, style.scramble) {
        if (style.scramble) (0..9).shuffled() else listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 0)
    }
    val haptic = LocalHapticFeedback.current

    fun press(d: Int) {
        if (!enabled || pin.length >= (if (length > 0) length else 16)) return
        if (style.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        pin += d
        if (length > 0 && pin.length == length) onSubmit(pin)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Dots(length, pin.length, style, error)
        Spacer(Modifier.height(28.dp))
        for (row in 0 until 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                for (col in 0 until 3) Key(order[row * 3 + col].toString(), style, enabled) { press(order[row * 3 + col]) }
            }
            Spacer(Modifier.height(14.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            if (length == 0) {
                IconKey(style, enabled && pin.length >= 4, filled = true, onClick = { onSubmit(pin) }) {
                    Icon(Icons.Rounded.Check, Str.t(R.string.confirm), tint = Color.White)
                }
            } else {
                Spacer(Modifier.size(74.dp))
            }
            Key(order[9].toString(), style, enabled) { press(order[9]) }
            IconKey(style, enabled && pin.isNotEmpty(), filled = false, onClick = { pin = pin.dropLast(1) }) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, Str.t(R.string.delete), tint = style.content.copy(alpha = if (pin.isNotEmpty()) 0.9f else 0.3f))
            }
        }
    }
}

@Composable
private fun Key(label: String, style: PadStyle, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(74.dp)
            .clip(CircleShape)
            .background(style.content.copy(alpha = if (enabled) 0.10f else 0.05f))
            .clickable(
                interactionSource = source,
                indication = if (style.hidePresses) null else ripple(color = style.content),
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = style.content.copy(alpha = if (enabled) 1f else 0.4f), fontSize = 28.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun IconKey(style: PadStyle, enabled: Boolean, filled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(74.dp)
            .clip(CircleShape)
            .background(if (filled) style.accent.copy(alpha = if (enabled) 1f else 0.3f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun PatternPad(style: PadStyle, enabled: Boolean, resetKey: Int, error: Boolean, onSubmit: (String) -> Unit) {
    var path by remember(resetKey) { mutableStateOf(listOf<Int>()) }
    var finger by remember(resetKey) { mutableStateOf<Offset?>(null) }
    val haptic = LocalHapticFeedback.current

    Canvas(
        Modifier
            .size(288.dp)
            .pointerInput(resetKey, enabled) {
                val cell = size.width / 3f
                fun centre(i: Int) = Offset(cell * (i % 3) + cell / 2, cell * (i / 3) + cell / 2)
                fun hit(o: Offset) {
                    for (i in 0 until 9) {
                        if (i in path) continue
                        if ((centre(i) - o).getDistance() < cell * 0.32f) {
                            val last = path.lastOrNull()
                            val add = ArrayList<Int>(2)
                            if (last != null) {
                                // A straight swipe over a dot picks that dot up too.
                                val r = last / 3 + i / 3
                                val c = last % 3 + i % 3
                                if (r % 2 == 0 && c % 2 == 0) {
                                    val mid = (r / 2) * 3 + c / 2
                                    if (mid !in path && mid != i && mid != last) add.add(mid)
                                }
                            }
                            add.add(i)
                            path = path + add
                            if (style.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            return
                        }
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!enabled) return@awaitEachGesture
                    path = emptyList()
                    finger = down.position
                    hit(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        finger = ch.position
                        hit(ch.position)
                        ch.consume()
                    }
                    finger = null
                    if (path.size >= 4) onSubmit(path.joinToString("")) else path = emptyList()
                }
            }
    ) {
        val cell = size.width / 3f
        fun centre(i: Int) = Offset(cell * (i % 3) + cell / 2, cell * (i / 3) + cell / 2)
        val line = if (error) Tone.Red else style.accent
        if (!style.invisiblePattern || error) {
            for (k in 0 until path.size - 1) {
                drawLine(line.copy(alpha = 0.75f), centre(path[k]), centre(path[k + 1]), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
            }
            val f = finger
            if (f != null && path.isNotEmpty()) {
                drawLine(line.copy(alpha = 0.4f), centre(path.last()), f, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        for (i in 0 until 9) {
            val picked = i in path && (!style.invisiblePattern || error)
            if (picked) {
                drawCircle(line.copy(alpha = 0.18f), radius = 26.dp.toPx(), center = centre(i))
                drawCircle(line, radius = 26.dp.toPx(), center = centre(i), style = Stroke(2.dp.toPx()))
            }
            drawCircle(if (picked) line else style.content.copy(alpha = 0.55f), radius = 7.dp.toPx(), center = centre(i))
        }
    }
}

@Composable
fun KnockPad(length: Int, style: PadStyle, enabled: Boolean, resetKey: Int, error: Boolean, onSubmit: (String) -> Unit) {
    var knocks by remember(resetKey) { mutableStateOf("") }
    val haptic = LocalHapticFeedback.current

    fun knock(i: Int) {
        if (!enabled || knocks.length >= (if (length > 0) length else 8)) return
        if (style.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        knocks += i
        if (length > 0 && knocks.length == length) onSubmit(knocks)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Dots(length, knocks.length, style, error)
        Spacer(Modifier.height(24.dp))
        for (row in 0 until 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (col in 0 until 2) {
                    val i = row * 2 + col
                    val source = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(132.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(style.content.copy(alpha = 0.09f))
                            .clickable(
                                interactionSource = source,
                                indication = if (style.hidePresses) null else ripple(color = style.content),
                                enabled = enabled,
                            ) { knock(i) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (length == 0) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { knocks = "" },
                    enabled = knocks.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = style.content.copy(alpha = 0.12f), contentColor = style.content),
                ) { Text(Str.t(R.string.clear)) }
                Button(
                    onClick = { onSubmit(knocks) },
                    enabled = knocks.length >= 4,
                    colors = ButtonDefaults.buttonColors(containerColor = style.accent, contentColor = Color.White),
                ) { Text(Str.t(R.string.done)) }
            }
        }
    }
}

@Composable
fun PasswordPad(style: PadStyle, enabled: Boolean, resetKey: Int, error: Boolean, onSubmit: (String) -> Unit) {
    var text by remember(resetKey) { mutableStateOf("") }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { if (it.length <= 64) text = it },
            enabled = enabled,
            singleLine = true,
            isError = error,
            placeholder = { Text(Str.t(R.string.method_password)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (text.length >= 4) onSubmit(text) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = style.content,
                unfocusedTextColor = style.content,
                focusedBorderColor = style.accent,
                unfocusedBorderColor = style.content.copy(alpha = 0.4f),
                cursorColor = style.accent,
                focusedPlaceholderColor = style.content.copy(alpha = 0.5f),
                unfocusedPlaceholderColor = style.content.copy(alpha = 0.5f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onSubmit(text) },
            enabled = enabled && text.length >= 4,
            colors = ButtonDefaults.buttonColors(containerColor = style.accent, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) { Text(Str.t(R.string.confirm)) }
        Spacer(Modifier.width(1.dp))
    }
}
