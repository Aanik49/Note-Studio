package com.notestudio.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.notestudio.app.data.prefs.Appearance
import com.notestudio.app.data.prefs.NoteFont
import com.notestudio.app.data.prefs.ThemeMode

data class AppColors(
    val background: Color,
    val card: Color,
    val cardBorder: Color,
    val heading: Color,
    val muted: Color,
    val accent: Color,
    val fab: Color,
    val pinned: Color,
    val pinnedBar: Color,
    val navSelected: Color,
)

val LightColors = AppColors(
    background = Color(0xFFF6F4FE),
    card = Color(0xFFFCFBFE),
    cardBorder = Color(0xFFEDE8FB),
    heading = Color(0xFF120A3A),
    muted = Color(0xFF6E6890),
    accent = Color(0xFF6A3BE1),
    fab = Color(0xFF8B47F8),
    pinned = Color(0xFFEDE3FD),
    pinnedBar = Color(0xFFAA7CFD),
    navSelected = Color(0xFFF0E9FF),
)

private val DarkColors = AppColors(
    background = Color(0xFF14121F),
    card = Color(0xFF1E1B2E),
    cardBorder = Color(0xFF2C2842),
    heading = Color(0xFFF2F0FF),
    muted = Color(0xFFA9A4C4),
    accent = Color(0xFFB199FF),
    fab = Color(0xFF8B47F8),
    pinned = Color(0xFF2B2250),
    pinnedBar = Color(0xFFAA7CFD),
    navSelected = Color(0xFF2E2650),
)

val LocalAppColors = staticCompositionLocalOf { LightColors }

/** The app's own choice, which may differ from the system's. */
val LocalDarkTheme = staticCompositionLocalOf { false }

val LocalAppearance = staticCompositionLocalOf { Appearance() }

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

private fun typography(family: FontFamily): Typography {
    val base = Typography()
    fun TextStyle.withFont() = copy(fontFamily = family)
    return Typography(
        displayLarge = base.displayLarge.withFont(),
        displayMedium = base.displayMedium.withFont(),
        displaySmall = base.displaySmall.withFont(),
        headlineLarge = base.headlineLarge.withFont(),
        headlineMedium = base.headlineMedium.withFont(),
        headlineSmall = base.headlineSmall.withFont(),
        titleLarge = base.titleLarge.withFont(),
        titleMedium = base.titleMedium.withFont(),
        titleSmall = base.titleSmall.withFont(),
        // Material's default letter spacing and line height make text looser than the mocks.
        bodyLarge = TextStyle(fontSize = 16.sp, fontFamily = family),
        bodyMedium = base.bodyMedium.withFont(),
        bodySmall = base.bodySmall.withFont(),
        labelLarge = base.labelLarge.withFont(),
        labelMedium = base.labelMedium.withFont(),
        labelSmall = base.labelSmall.withFont(),
    )
}

@Composable
fun NoteStudioTheme(appearance: Appearance = Appearance(), content: @Composable () -> Unit) {
    val dark = isDark(appearance.theme)
    val family = when (appearance.font) {
        NoteFont.DEFAULT -> FontFamily.Default
        NoteFont.SERIF -> FontFamily.Serif
        NoteFont.MONO -> FontFamily.Monospace
    }
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    // Phones are scaled so the screen is as wide as the mocks (411 dp); tablets keep their own density.
    val system = LocalDensity.current
    val widthPx = LocalWindowInfo.current.containerSize.width
    val isPhone = widthPx > 0 && widthPx / system.density < 600
    val density = Density(
        if (isPhone) widthPx / 411f else system.density,
        system.fontScale * appearance.textScale,
    )
    CompositionLocalProvider(
        LocalAppColors provides colors,
        LocalDensity provides density,
        LocalDarkTheme provides dark,
        LocalAppearance provides appearance,
    ) {
        MaterialTheme(
            colorScheme = scheme.copy(
                primary = colors.accent,
                background = colors.background,
                onBackground = colors.heading,
                surface = colors.card,
                onSurface = colors.heading,
                surfaceContainerLow = colors.card,
            ),
            typography = typography(family),
            content = content,
        )
    }
}
