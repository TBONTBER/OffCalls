package com.offcalls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Mirrors `design-v3/project/search.jsx` `FindTopBar`:
 * a single row with the search input on the left and a 44×44 gear icon on the right.
 *
 * Replaces the legacy brand-glyph + wordmark app bar. PRD §5.0.1 — "首行只要搜索+齿轮"
 * (user feedback, v3 chat). No version tag, no brand text — the search field placeholder
 * already communicates what the field does ("搜索姓名 · 组织 · 号码").
 */
@Composable
fun FindTopBar(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    placeholder: String = "搜索姓名 · 组织 · 号码",
    onClear: () -> Unit = { onValueChange("") },
    onOpenSettings: () -> Unit = {},
) {
    val (bg, border) = if (enabled) Color.White to OffCallsTokens.Line
                       else OffCallsTokens.Card2 to OffCallsTokens.Line2

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Search field — takes remaining width
        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = OffCallsTokens.Muted)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        color = OffCallsTokens.Muted,
                        style = LocalTextStyle.current.copy(fontSize = 15.sp),
                    )
                }
                BasicTextField(
                    value         = value,
                    onValueChange = onValueChange,
                    enabled       = enabled,
                    singleLine    = true,
                    textStyle     = TextStyle(color = OffCallsTokens.Ink, fontSize = 15.sp),
                    modifier      = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(OffCallsTokens.Card2)
                        .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Clear",
                        tint = OffCallsTokens.Muted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(4.dp))

        // Gear — 44×44 ghost button (matches `find-top` spec)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenSettings),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = OffCallsTokens.Ink2)
        }
    }
}
