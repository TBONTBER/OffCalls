package com.offcalls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.ui.theme.MonoFamily
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Mirrors `design-v4/project/search.jsx` `TierSectionHead` + `.tier-section-head` CSS.
 *
 * Section divider above each tier's results. PRD §5.0.6:
 *   - "{tier} · {N} 人"（[atLeast]：号码库还有更多 → "{N}+ 人"）
 *   - 若 [truncated]：" · 显示前 {shown} · 请细化搜索词"；[atLeast] 时为 " · 显示 {shown} 条"——
 *     号码库按库内顺序取行，展示的不一定是拼音序的前 N 条（§5.0.4 例外）
 *
 * v4 (chat3 critique #1 — the head was too weak to anchor long lists):
 *   - 3dp × 14dp accent vertical bar on the left (the `::before` rule)
 *   - label bumped 13sp → 14sp / 600
 *
 * Sticky behaviour is the caller's responsibility (e.g. `LazyColumn { stickyHeader { … } }`);
 * this composable is just the styled row.
 */
@Composable
fun TierSectionHead(
    tier: String,
    totalCount: Int,
    shownCount: Int,
    truncated: Boolean,
    modifier: Modifier = Modifier,
    atLeast: Boolean = false,
) {
    val numStyle = SpanStyle(
        color      = OffCallsTokens.Ink2,
        fontFamily = MonoFamily,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(OffCallsTokens.Bg)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // accent vertical bar (::before)
        Box(
            Modifier
                .size(width = 3.dp, height = 14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(OffCallsTokens.Accent),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text  = tier,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = OffCallsTokens.Ink,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = buildAnnotatedString {
                append("· ")
                withStyle(numStyle) { append(formatThousands(totalCount) + if (atLeast) "+" else "") }
                append(" 人")
                if (truncated) {
                    append(if (atLeast) " · 显示 " else " · 显示前 ")
                    withStyle(numStyle) { append(shownCount.toString()) }
                    append(if (atLeast) " 条 · 请细化搜索词" else " · 请细化搜索词")
                }
            },
            style = TextStyle(fontSize = 12.sp),
            color = OffCallsTokens.Muted,
        )
    }
    HorizontalDivider(color = OffCallsTokens.Line)
}

private fun formatThousands(n: Int): String =
    "%,d".format(n)
