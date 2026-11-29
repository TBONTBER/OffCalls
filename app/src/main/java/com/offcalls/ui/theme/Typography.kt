package com.offcalls.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Mirrors the prototype:
 *   --sans : PingFang SC / Helvetica Neue stack → falls back to system default on Android
 *   --mono : JetBrains Mono fallback (system mono) for numbers / URLs
 */
val SansFamily: FontFamily = FontFamily.Default
val MonoFamily: FontFamily = FontFamily.Monospace

val OffCallsTypography = Typography(
    displayLarge   = TextStyle(fontFamily = SansFamily, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = SansFamily, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp),
    titleLarge     = TextStyle(fontFamily = SansFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    titleMedium    = TextStyle(fontFamily = SansFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    bodyLarge      = TextStyle(fontFamily = SansFamily, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium     = TextStyle(fontFamily = SansFamily, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall      = TextStyle(fontFamily = SansFamily, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge     = TextStyle(fontFamily = SansFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium    = TextStyle(fontFamily = SansFamily, fontSize = 12.sp),
    labelSmall     = TextStyle(fontFamily = SansFamily, fontSize = 11.sp),
)

val MonoStyle  = TextStyle(fontFamily = MonoFamily, fontSize = 13.sp)
val MonoStyleM = TextStyle(fontFamily = MonoFamily, fontSize = 14.sp)
