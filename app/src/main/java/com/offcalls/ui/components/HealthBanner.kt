package com.offcalls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Single-line ERR banner shown atop the Find screen when call-screening / notification
 * permissions are missing. PRD §5.0.1 + §4.6.
 *
 * Two visual states map to CSS classes `.health-banner` / `.health-banner.warn`.
 */
enum class BannerKind { Err, Warn }

@Composable
fun HealthBanner(
    text: String,
    kind: BannerKind = BannerKind.Err,
    onOpenSettings: () -> Unit = {},
) {
    val (fg, bg, border) = when (kind) {
        BannerKind.Err  -> Triple(OffCallsTokens.Err,  Color(0x14B83A2F), Color(0x38B83A2F))
        BannerKind.Warn -> Triple(OffCallsTokens.Warn, Color(0x14B0791F), Color(0x38B0791F))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenSettings)   // whole banner → 设置 (PRD §4.6)
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Close, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = fg, style = TextStyle(fontSize = 13.sp), modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text("前往设置", color = fg, style = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = fg)
    }
}
