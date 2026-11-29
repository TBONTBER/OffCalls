package com.offcalls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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

enum class TagStyle { Neutral, Ok, Err, Warn }

/** Small status pill — matches `.tag` and `.tag.ok/.err/.warn` from the prototype CSS. */
@Composable
fun Tag(
    text: String,
    style: TagStyle = TagStyle.Neutral,
    modifier: Modifier = Modifier,
    fontSize: Int = 12,
) {
    // Semantic variants reuse the base color at two alphas: 0x1A (~10%) fill, 0x38 (~22%) border —
    // the same translucent-tint recipe as the prototype's `.tag.ok/.err/.warn` rules.
    val (fg, bg, border) = when (style) {
        TagStyle.Neutral -> Triple(OffCallsTokens.Ink2,   OffCallsTokens.Card2, OffCallsTokens.Line)
        TagStyle.Ok      -> Triple(OffCallsTokens.Ok,     Color(0x1A2F7A4C),    Color(0x382F7A4C))
        TagStyle.Err     -> Triple(OffCallsTokens.Err,    Color(0x1AB83A2F),    Color(0x38B83A2F))
        TagStyle.Warn    -> Triple(OffCallsTokens.Warn,   Color(0x1AB0791F),    Color(0x38B0791F))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, style = TextStyle(fontWeight = FontWeight.Medium, fontSize = fontSize.sp))
    }
}
