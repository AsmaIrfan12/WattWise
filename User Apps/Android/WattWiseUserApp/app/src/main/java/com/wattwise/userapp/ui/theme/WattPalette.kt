package com.wattwise.userapp.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Colours of the screens that are drawn by hand (splash, sign in, sign up, the About
 * banner) instead of from the Material colour scheme. There is one set for the dark
 * screen and one for the bright screen, so those screens follow the user's choice too.
 */
@Immutable
data class WattPalette(
    val isLight: Boolean,
    // Sign-in / sign-up backdrop (top to bottom)
    val screenTop: Color,
    val screenBottom: Color,
    val screenBottomBlue: Color,
    // Splash and the About banner
    val heroTop: Color,
    val heroBottom: Color,
    val onHero: Color,
    val onHeroSoft: Color,
    val onHeroFaint: Color,
    val heroChip: Color,
    // Card and text on the sign-in / sign-up screens
    val card: Color,
    val title: Color,
    val subtitle: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val accentButton: Color,
    val blueButton: Color,
    val infoBox: Color,
    // Text fields
    val fieldContainer: Color,
    val fieldBorder: Color,
    val fieldText: Color,
    val fieldTextIdle: Color,
    val fieldLabel: Color,
    // Status wording ("connected", "could not connect") written as text
    val success: Color,
    val danger: Color,
)

val DarkWattPalette = WattPalette(
    isLight = false,
    screenTop = Color(0xFF0F172A),
    screenBottom = Color(0xFF1E293B),
    screenBottomBlue = Color(0xFF1E3A5F),
    heroTop = Color(0xFF0F172A),
    heroBottom = Color(0xFF15803D),
    onHero = Color.White,
    onHeroSoft = Color.White.copy(alpha = 0.75f),
    onHeroFaint = Color.White.copy(alpha = 0.5f),
    heroChip = Color(0xFF16A34A).copy(alpha = 0.25f),
    card = Color(0xFF1E293B),
    title = Color.White,
    subtitle = Color.White.copy(alpha = 0.65f),
    muted = Color(0xFF94A3B8),
    faint = Color.White.copy(alpha = 0.3f),
    accent = Color(0xFF10B981),
    accentButton = Color(0xFF10B981),
    blueButton = Color(0xFF0EA5E9),
    infoBox = Color(0xFF0F3460).copy(alpha = 0.6f),
    fieldContainer = Color(0xFF0F172A),
    fieldBorder = Color(0xFF334155),
    fieldText = Color.White,
    fieldTextIdle = Color(0xFFCBD5E1),
    fieldLabel = Color(0xFF64748B),
    success = WattSuccess,
    danger = WattDanger,
)

// Every text colour here is at least 4.5:1 against the surface it is drawn on, so a
// screenshot stays readable when printed.
val LightWattPalette = WattPalette(
    isLight = true,
    screenTop = Color(0xFFF8FAFC),
    screenBottom = Color(0xFFE8EEF5),
    screenBottomBlue = Color(0xFFE0F2FE),
    heroTop = Color.White,
    heroBottom = Color(0xFFDCFCE7),
    onHero = Color(0xFF0F172A),
    onHeroSoft = Color(0xFF334155),
    onHeroFaint = Color(0xFF475569),
    heroChip = Color(0xFF15803D).copy(alpha = 0.14f),
    card = Color.White,
    title = Color(0xFF0F172A),
    subtitle = Color(0xFF334155),
    muted = Color(0xFF475569),
    faint = Color(0xFF475569),
    accent = Color(0xFF15803D),
    accentButton = Color(0xFF15803D),
    blueButton = Color(0xFF0369A1),
    infoBox = Color(0xFFE0F2FE),
    fieldContainer = Color(0xFFF8FAFC),
    fieldBorder = Color(0xFF94A3B8),
    fieldText = Color(0xFF0F172A),
    fieldTextIdle = Color(0xFF1E293B),
    fieldLabel = Color(0xFF475569),
    success = Color(0xFF15803D),
    danger = Color(0xFFB91C1C),
)

val LocalWattPalette = staticCompositionLocalOf { DarkWattPalette }

/** Switches the app between the bright and the dark screen; the choice is remembered. */
val LocalSetLightTheme = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

/**
 * For a screen that has no green top bar (splash, sign in, sign up): on the bright screen
 * the status bar takes the page colour and its clock and icons turn dark, otherwise they
 * would be white on white. The usual green bar with white icons comes back on leaving.
 */
@Composable
fun PlainStatusBar(background: Color) {
    val palette = LocalWattPalette.current
    val view = LocalView.current
    if (view.isInEditMode || !palette.isLight) return
    val barColor = MaterialTheme.colorScheme.primary
    DisposableEffect(background) {
        val window = (view.context as Activity).window
        val controller = WindowCompat.getInsetsController(window, view)
        @Suppress("DEPRECATION")
        window.statusBarColor = background.toArgb()
        controller.isAppearanceLightStatusBars = true
        onDispose {
            @Suppress("DEPRECATION")
            window.statusBarColor = barColor.toArgb()
            controller.isAppearanceLightStatusBars = false
        }
    }
}
