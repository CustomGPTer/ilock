// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.ilock.data.Store

object Tone {
    val Blue = Color(0xFF2868CF)
    val BlueDeep = Color(0xFF214FA3)
    val Green = Color(0xFF34D399)
    val Amber = Color(0xFFFBBF24)
    val Red = Color(0xFFF87171)
    val Ink = Color(0xFF0A0E14)
}

private val Dark = darkColorScheme(
    primary = Color(0xFF84B6FF),
    onPrimary = Color(0xFF07182F),
    primaryContainer = Color(0xFF12305F),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Tone.Green,
    onSecondary = Color(0xFF05231A),
    background = Tone.Ink,
    onBackground = Color(0xFFE8EDF5),
    surface = Color(0xFF151B24),
    onSurface = Color(0xFFE8EDF5),
    surfaceVariant = Color(0xFF1A2230),
    onSurfaceVariant = Color(0xFF9AA7BA),
    surfaceContainer = Color(0xFF121821),
    surfaceContainerHigh = Color(0xFF1A2230),
    surfaceContainerHighest = Color(0xFF222C3D),
    surfaceContainerLow = Color(0xFF0F141C),
    outline = Color(0xFF334056),
    outlineVariant = Color(0xFF222C3D),
    error = Tone.Red,
    onError = Color(0xFF2B0A0A),
)

private val Light = lightColorScheme(
    primary = Color(0xFF1F6FEB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9FF),
    onPrimaryContainer = Color(0xFF0B2A5C),
    secondary = Color(0xFF0E9F6E),
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF111827),
    surface = Color.White,
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEAEFF6),
    onSurfaceVariant = Color(0xFF566176),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEAEFF6),
    surfaceContainerHighest = Color(0xFFDFE6F0),
    surfaceContainerLow = Color(0xFFF8FAFD),
    outline = Color(0xFFC3CCDA),
    outlineVariant = Color(0xFFE1E7F0),
    error = Color(0xFFD92D20),
)

private val Type = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val Shape = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun isDark(): Boolean = when (Store.themeMode) {
    1 -> true
    2 -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun ILockTheme(forceDark: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (forceDark || isDark()) Dark else Light,
        typography = Type,
        shapes = Shape,
        content = content,
    )
}
