package com.offcalls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.ui.theme.MonoFamily
import com.offcalls.ui.theme.OffCallsTokens

/** OffCalls "O" mark — rounded square, mono glyph. */
@Composable
fun Glyph(size: Dp = 26.dp, inverted: Boolean = false) {
    val bg: Color = if (inverted) OffCallsTokens.Card else OffCallsTokens.Ink
    val fg: Color = if (inverted) OffCallsTokens.Ink else OffCallsTokens.Card
    Box(
        Modifier
            .size(size)
            // Corner radius & glyph size are kept proportional to [size] (27% / 50%) so the mark
            // scales cleanly at any size — matches the prototype's fixed 26dp proportions.
            .clip(RoundedCornerShape((size.value * 0.27f).dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text  = "O",
            color = fg,
            style = TextStyle(
                fontFamily = MonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize   = (size.value * 0.5f).sp,
            ),
        )
    }
}
