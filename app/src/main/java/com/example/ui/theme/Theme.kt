package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.model.AccentPalette
import com.example.core.model.FontChoice
import com.example.core.model.ThemeMode

val MonolithShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MonolithTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPalette: AccentPalette = AccentPalette.JADE,
    fontChoice: FontChoice = FontChoice.SPACE_GROTESK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val primary = Color(accentPalette.primaryHex)
    val secondary = Color(accentPalette.secondaryHex)
    val isDark = themeMode != ThemeMode.LIGHT

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        themeMode == ThemeMode.AMOLED -> darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF06130E),
            primaryContainer = primary.copy(alpha = 0.16f),
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = Color(0xFF061018),
            secondaryContainer = secondary.copy(alpha = 0.16f),
            onSecondaryContainer = secondary,
            tertiary = StatusWarning,
            background = AmoledBg,
            onBackground = TextPrimaryDark,
            surface = AmoledSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = AmoledSurfaceHigh,
            onSurfaceVariant = TextSecondaryDark,
            surfaceContainerLowest = AmoledBg,
            surfaceContainerLow = AmoledSurface,
            surfaceContainer = AmoledSurface,
            surfaceContainerHigh = AmoledSurfaceHigh,
            surfaceContainerHighest = Color(0xFF1E242D),
            outline = AmoledBorder,
            outlineVariant = Color(0xFF1A1F26),
            error = StatusError,
            onError = Color.White
        )
        themeMode == ThemeMode.DARK -> darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF06130E),
            primaryContainer = primary.copy(alpha = 0.16f),
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = Color(0xFF061018),
            secondaryContainer = secondary.copy(alpha = 0.16f),
            onSecondaryContainer = secondary,
            tertiary = StatusWarning,
            background = ObsidianBg,
            onBackground = TextPrimaryDark,
            surface = ObsidianSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = ObsidianSurfaceHigh,
            onSurfaceVariant = TextSecondaryDark,
            surfaceContainerLowest = ObsidianBg,
            surfaceContainerLow = ObsidianSurface,
            surfaceContainer = ObsidianSurface,
            surfaceContainerHigh = ObsidianSurfaceHigh,
            surfaceContainerHighest = ObsidianSurfaceTop,
            outline = ObsidianBorder,
            outlineVariant = Color(0xFF202730),
            error = StatusError,
            onError = Color.White
        )
        else -> lightColorScheme(
            primary = primary.copy(red = (primary.red * 0.65f), green = (primary.green * 0.65f), blue = (primary.blue * 0.65f)),
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.22f),
            onPrimaryContainer = Color(0xFF0A261B),
            secondary = secondary,
            onSecondary = Color(0xFF061018),
            secondaryContainer = secondary.copy(alpha = 0.2f),
            onSecondaryContainer = TextPrimaryLight,
            tertiary = StatusWarning,
            background = LightBg,
            onBackground = TextPrimaryLight,
            surface = LightSurface,
            onSurface = TextPrimaryLight,
            surfaceVariant = LightSurfaceHigh,
            onSurfaceVariant = TextSecondaryLight,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF8F9FC),
            surfaceContainer = LightSurface,
            surfaceContainerHigh = LightSurfaceHigh,
            surfaceContainerHighest = Color(0xFFDDE3EC),
            outline = LightBorder,
            outlineVariant = Color(0xFFE3E8F0),
            error = Color(0xFFD63B59),
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildMonolithTypography(fontChoice),
        shapes = MonolithShapes,
        content = content
    )
}
