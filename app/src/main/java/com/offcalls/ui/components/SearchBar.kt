package com.offcalls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
 * Matches `design/project/search.jsx` `SearchBar`:
 *   - 48dp tall pill, white card or muted card (disabled)
 *   - leading search icon, trailing × clear (only when value non-empty)
 *
 * PRD §5.0.2: not auto-focused.
 */
@Composable
fun SearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    placeholder: String = "搜索姓名、组织或号码",
    onClear: () -> Unit = { onValueChange("") },
) {
    val (bg, border) = if (enabled) Color.White to OffCallsTokens.Line
                       else OffCallsTokens.Card2 to OffCallsTokens.Line2

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp)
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
                Text(placeholder, color = OffCallsTokens.Muted, style = LocalTextStyle.current.copy(fontSize = 15.sp))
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
                    .background(OffCallsTokens.Card2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Clear", tint = OffCallsTokens.Muted, modifier = Modifier.size(14.dp))
            }
        }
    }
}
