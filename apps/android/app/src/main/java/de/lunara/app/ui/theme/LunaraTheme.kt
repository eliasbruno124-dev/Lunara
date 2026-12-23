package de.lunara.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

private val LocalLunaraColors = staticCompositionLocalOf { LightColors }

object LunaraTheme {
    val colors: LunaraColors
        @Composable @ReadOnlyComposable
        get() = LocalLunaraColors.current
}

/** Corners of controls. Marks in the calendar use smaller ones. */
internal val ControlShape = RoundedCornerShape(10.dp)
internal val DialogShape = RoundedCornerShape(20.dp)

@Composable
fun LunaraTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkColors else LightColors
    CompositionLocalProvider(LocalLunaraColors provides colors) {
        MaterialTheme(
            colorScheme = materialColors(colors, darkTheme),
            shapes = Shapes(small = ControlShape, medium = ControlShape, large = DialogShape, extraLarge = DialogShape),
            typography = materialTypography,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides colors.ink,
                LocalTextStyle provides LunaraType.body,
                content = content,
            )
        }
    }
}

/** Material controls such as switches and the clock take their colors from here. */
private fun materialColors(colors: LunaraColors, dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = colors.ink,
        onPrimary = colors.onInk,
        primaryContainer = colors.well,
        onPrimaryContainer = colors.ink,
        secondary = colors.ink,
        onSecondary = colors.onInk,
        secondaryContainer = colors.well,
        onSecondaryContainer = colors.ink,
        tertiary = colors.ink,
        onTertiary = colors.onInk,
        tertiaryContainer = colors.well,
        onTertiaryContainer = colors.ink,
        background = colors.paper,
        onBackground = colors.ink,
        surface = colors.paper,
        onSurface = colors.ink,
        surfaceVariant = colors.well,
        onSurfaceVariant = colors.inkSoft,
        surfaceTint = colors.paper,
        inverseSurface = colors.ink,
        inverseOnSurface = colors.onInk,
        error = colors.alert,
        onError = colors.paper,
        errorContainer = colors.alertWell,
        onErrorContainer = colors.alert,
        outline = colors.edge,
        outlineVariant = colors.line,
        surfaceContainerLowest = colors.paper,
        surfaceContainerLow = colors.raised,
        surfaceContainer = colors.raised,
        surfaceContainerHigh = colors.raised,
        surfaceContainerHighest = colors.well,
    )
}

private val materialTypography = Typography(
    displayLarge = LunaraType.title,
    displayMedium = LunaraType.title,
    displaySmall = LunaraType.title,
    headlineLarge = LunaraType.value,
    headlineMedium = LunaraType.value,
    headlineSmall = LunaraType.value,
    titleLarge = LunaraType.value,
    titleMedium = LunaraType.valueSmall,
    titleSmall = LunaraType.strong,
    bodyLarge = LunaraType.body,
    bodyMedium = LunaraType.body,
    bodySmall = LunaraType.small,
    labelLarge = LunaraType.strong,
    labelMedium = LunaraType.small,
    labelSmall = LunaraType.small,
)
