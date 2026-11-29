package com.offcalls.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Design tokens from `design/project/styles.css`.
 * Hex values mirror the prototype exactly; do not change without re-baselining the design.
 */
object OffCallsTokens {
    // Light surface (PRD §1.2 暖白 / 卡片 / 墨 / 弱字)
    val Bg     = Color(0xFFF1EFEA)
    val Card   = Color(0xFFFAF8F4)
    val Card2  = Color(0xFFF4F1EA)
    val Ink    = Color(0xFF1A1816)
    val Ink2   = Color(0xFF4A463F)
    val Muted  = Color(0xFF827E76)
    val Line   = Color(0xFFE4DFD3)
    val Line2  = Color(0xFFECE7DA)

    // Accent + semantic
    val Accent  = Color(0xFFC45A2E)
    val Accent2 = Color(0xFFF4E7DE)
    val Ok      = Color(0xFF2F7A4C)
    val Err     = Color(0xFFB83A2F)
    val Warn    = Color(0xFFB0791F)

    // Dark surface (heads-up / lock screen, PRD §1.2)
    val DarkBg    = Color(0xFF0E0F10)
    val DarkCard  = Color(0xFF1B1D1F)
    val DarkCard2 = Color(0xFF25282B)
    val DarkInk   = Color(0xFFF2EFE9)
    val DarkInk2  = Color(0xFFC7C3BB)
    val DarkMuted = Color(0xFF8A8780)
}
