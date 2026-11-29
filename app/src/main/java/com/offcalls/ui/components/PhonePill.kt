package com.offcalls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.ui.theme.MonoFamily
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Tappable phone pill — mono digits only (v4 dropped the leading dial icon).
 *
 * v4 form (`design-v4/project/styles.css` `.phone-pill`):
 *   - no icon: the pill shape + mono digits already read as "tap to dial"; the
 *     orange dial glyph created "scattered orange dots" in multi-phone rows (chat3 critique #4)
 *   - 13sp mono, 6dp corner radius, Card2 bg, hover #ECE6D8
 *   - single line; ellipsizes when the parent constrains width (long 分机 numbers)
 *
 * [hPadding] defaults to 8dp (base); result/tree rows pass 6dp to claw back width.
 * Click should fire ACTION_DIAL at the call site (PRD §5.0.6); this composable just renders.
 */
@Composable
fun PhonePill(
    phone: String,
    query: String? = null,
    onClick: () -> Unit = {},
    hPadding: Int = 8,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(OffCallsTokens.Card2)
            .clickable(onClick = onClick)
            .padding(horizontal = hPadding.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        HighlightedText(
            text     = phone,
            query    = query,
            style    = TextStyle(fontFamily = MonoFamily, fontSize = 13.sp),
            color    = OffCallsTokens.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            digitAware = true,
        )
    }
}
