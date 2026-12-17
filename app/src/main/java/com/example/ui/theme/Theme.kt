package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AppPreferences
import com.example.model.CornerStyle
import com.example.model.TaskDisplayStyle
import com.example.model.ThemeMode
import com.example.model.UiDensity

@Immutable
data class TaskFlowStyle(
  val isDark: Boolean = false,
  val itemSpacing: Dp = 10.dp,
  val cardPadding: Dp = 14.dp,
  val smallCorner: Dp = 10.dp,
  val mediumCorner: Dp = 16.dp,
  val largeCorner: Dp = 22.dp,
  val animationsEnabled: Boolean = true,
  val taskDisplayStyle: TaskDisplayStyle = TaskDisplayStyle.CARDS,
  val accentColor: Color = Color(0xFF4F46E5),
  val secondaryAccentColor: Color = Color(0xFF0EA5E9),
  val successColor: Color = SuccessGreen,
  val warningColor: Color = WarningAmber,
  val dangerColor: Color = DangerRed,
)

val LocalTaskFlowStyle = staticCompositionLocalOf { TaskFlowStyle() }

private fun buildLightColorScheme(primary: Color, secondary: Color, tertiary: Color): ColorScheme {
  val onPrimary = if (primary.luminance() > 0.52f) Color(0xFF0F172A) else Color.White
  val onSecondary = if (secondary.luminance() > 0.52f) Color(0xFF0F172A) else Color.White
  val primaryContainer = lerp(primary, Color.White, 0.86f)
  val onPrimaryContainer = lerp(primary, Color.Black, 0.45f)
  val secondaryContainer = lerp(secondary, Color.White, 0.85f)
  val onSecondaryContainer = lerp(secondary, Color.Black, 0.45f)
  val tertiaryContainer = lerp(tertiary, Color.White, 0.85f)
  val onTertiaryContainer = lerp(tertiary, Color.Black, 0.45f)

  return lightColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = onSecondary,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = Color.White,
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = onTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFDCE3F0),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = DangerRed,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
  )
}

private fun buildDarkColorScheme(primary: Color, secondary: Color, tertiary: Color): ColorScheme {
  val vibrantPrimary = lerp(primary, Color.White, 0.24f)
  val vibrantSecondary = lerp(secondary, Color.White, 0.22f)
  val vibrantTertiary = lerp(tertiary, Color.White, 0.22f)
  val onPrimary = if (vibrantPrimary.luminance() > 0.55f) Color(0xFF0A0E17) else Color.White
  val onSecondary = if (vibrantSecondary.luminance() > 0.55f) Color(0xFF0A0E17) else Color.White
  val primaryContainer = lerp(primary, DarkSurface, 0.68f)
  val onPrimaryContainer = lerp(primary, Color.White, 0.80f)
  val secondaryContainer = lerp(secondary, DarkSurface, 0.70f)
  val onSecondaryContainer = lerp(secondary, Color.White, 0.80f)
  val tertiaryContainer = lerp(tertiary, DarkSurface, 0.70f)
  val onTertiaryContainer = lerp(tertiary, Color.White, 0.80f)

  return darkColorScheme(
    primary = vibrantPrimary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = vibrantSecondary,
    onSecondary = onSecondary,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = vibrantTertiary,
    onTertiary = Color(0xFF0A0E17),
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = onTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF070A12),
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF28344D),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
  )
}

@Composable
fun TaskFlowTheme(
  preferences: AppPreferences = AppPreferences(),
  content: @Composable () -> Unit,
) {
  val isDark =
    when (preferences.themeMode) {
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }

  val primary = Color(preferences.effectivePrimaryHex)
  val secondary = Color(preferences.effectiveSecondaryHex)
  val tertiary = Color(preferences.effectiveTertiaryHex)

  val colorScheme =
    if (isDark) buildDarkColorScheme(primary, secondary, tertiary)
    else buildLightColorScheme(primary, secondary, tertiary)

  val density = preferences.uiDensity
  val corners = preferences.cornerStyle
  val shapes =
    Shapes(
      small = RoundedCornerShape(corners.smallDp.dp),
      medium = RoundedCornerShape(corners.mediumDp.dp),
      large = RoundedCornerShape(corners.largeDp.dp),
    )

  val typography = buildTaskFlowTypography(preferences.fontFamily, preferences.textScale)

  val customStyle =
    TaskFlowStyle(
      isDark = isDark,
      itemSpacing = density.itemSpacingDp.dp,
      cardPadding = density.cardPaddingDp.dp,
      smallCorner = corners.smallDp.dp,
      mediumCorner = corners.mediumDp.dp,
      largeCorner = corners.largeDp.dp,
      animationsEnabled = preferences.animationsEnabled,
      taskDisplayStyle = preferences.taskDisplayStyle,
      accentColor = colorScheme.primary,
      secondaryAccentColor = colorScheme.secondary,
    )

  CompositionLocalProvider(LocalTaskFlowStyle provides customStyle) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = typography,
      shapes = shapes,
      content = content,
    )
  }
}
