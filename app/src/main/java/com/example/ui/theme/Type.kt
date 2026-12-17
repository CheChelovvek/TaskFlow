package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppFontFamily

val PlusJakartaSansFamily = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
val InterFontFamily = FontFamily(Font(R.font.inter, FontWeight.Normal))
val OutfitFontFamily = FontFamily(Font(R.font.outfit, FontWeight.Normal))
val JetBrainsMonoFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))
val PlayfairDisplayFamily = FontFamily(Font(R.font.playfair_display, FontWeight.Normal))

fun AppFontFamily.toComposeFontFamily(): FontFamily =
  when (this) {
    AppFontFamily.PLUS_JAKARTA -> PlusJakartaSansFamily
    AppFontFamily.INTER -> InterFontFamily
    AppFontFamily.OUTFIT -> OutfitFontFamily
    AppFontFamily.JETBRAINS_MONO -> JetBrainsMonoFamily
    AppFontFamily.PLAYFAIR -> PlayfairDisplayFamily
    AppFontFamily.SYSTEM -> FontFamily.Default
  }

fun buildTaskFlowTypography(
  fontSelection: AppFontFamily,
  scale: Float,
): Typography {
  val bodyFamily = fontSelection.toComposeFontFamily()
  val displayFamily =
    if (fontSelection == AppFontFamily.INTER) OutfitFontFamily else bodyFamily
  val s = scale.coerceIn(0.85f, 1.3f)

  return Typography(
    displaySmall = TextStyle(
      fontFamily = displayFamily,
      fontWeight = FontWeight.Bold,
      fontSize = (32 * s).sp,
      lineHeight = (38 * s).sp,
      letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
      fontFamily = displayFamily,
      fontWeight = FontWeight.Bold,
      fontSize = (24 * s).sp,
      lineHeight = (30 * s).sp,
      letterSpacing = (-0.25).sp,
    ),
    headlineSmall = TextStyle(
      fontFamily = displayFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (20 * s).sp,
      lineHeight = (26 * s).sp,
    ),
    titleLarge = TextStyle(
      fontFamily = displayFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (18 * s).sp,
      lineHeight = (24 * s).sp,
    ),
    titleMedium = TextStyle(
      fontFamily = bodyFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (15.5f * s).sp,
      lineHeight = (22 * s).sp,
    ),
    titleSmall = TextStyle(
      fontFamily = bodyFamily,
      fontWeight = FontWeight.Medium,
      fontSize = (14 * s).sp,
      lineHeight = (20 * s).sp,
    ),
    bodyLarge = TextStyle(
      fontFamily = bodyFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (15.5f * s).sp,
      lineHeight = (22 * s).sp,
    ),
    bodyMedium = TextStyle(
      fontFamily = bodyFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (14 * s).sp,
      lineHeight = (20 * s).sp,
    ),
    bodySmall = TextStyle(
      fontFamily = bodyFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (12.5f * s).sp,
      lineHeight = (18 * s).sp,
    ),
    labelLarge = TextStyle(
      fontFamily = bodyFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (13.5f * s).sp,
      lineHeight = (18 * s).sp,
    ),
    labelMedium = TextStyle(
      fontFamily = bodyFamily,
      fontWeight = FontWeight.Medium,
      fontSize = (12 * s).sp,
      lineHeight = (16 * s).sp,
    ),
    labelSmall = TextStyle(
      fontFamily = bodyFamily,
      fontWeight = FontWeight.Medium,
      fontSize = (11 * s).sp,
      lineHeight = (14 * s).sp,
    ),
  )
}
