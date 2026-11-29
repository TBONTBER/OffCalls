package com.offcalls.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Custom empty-state glyph for "尚未同步号码簿".
 *
 * Mirrors `design-v3/project/search.jsx` `PhonebookEmptyGlyph`:
 *   - back card (solid line) + front card (dashed line) stacked
 *   - faint avatar dot + name/lines on the front card
 *   - accent-orange circle with a download arrow in the lower-right corner
 *
 * Drawn with Compose `Canvas` because there's no equivalent in Material icons and
 * shipping an SVG would be overkill for one screen.
 */
@Composable
fun PhonebookEmptyGlyph(size: Dp = 72.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val s = this.size.minDimension / 72f  // scale factor: source viewBox is 72×72
        val line   = OffCallsTokens.Line
        val muted  = OffCallsTokens.Muted
        val card   = OffCallsTokens.Card
        val card2  = OffCallsTokens.Card2
        val accent = OffCallsTokens.Accent

        // Back card: solid 1.4px line, filled with card-2
        drawRoundRectOutlined(
            x = 18f * s, y = 14f * s, w = 38f * s, h = 28f * s, r = 5f * s,
            fillColor = card2, strokeColor = line, strokeWidth = 1.4f * s,
        )

        // Front card: dashed 1.4px line, filled with card
        drawRoundRectOutlined(
            x = 12f * s, y = 22f * s, w = 38f * s, h = 28f * s, r = 5f * s,
            fillColor = card, strokeColor = muted, strokeWidth = 1.4f * s,
            dashPattern = floatArrayOf(3f * s, 3f * s),
        )

        // Avatar dot inside front card
        drawCircle(
            color  = muted.copy(alpha = 0.55f),
            radius = 2.5f * s,
            center = Offset(20f * s, 32f * s),
        )

        // Name + line decorations
        drawRoundRectFilled(26f * s, 30.5f * s, 16f * s, 3f * s, 1.5f * s, muted.copy(alpha = 0.45f))
        drawRoundRectFilled(16f * s, 40f * s,   30f * s, 2f * s, 1f * s,   muted.copy(alpha = 0.30f))
        drawRoundRectFilled(16f * s, 45f * s,   22f * s, 2f * s, 1f * s,   muted.copy(alpha = 0.25f))

        // Accent download badge in lower-right (circle + arrow)
        drawCircle(color = accent, radius = 12f * s, center = Offset(54f * s, 54f * s))

        val arrow = Path().apply {
            // Vertical shaft: (54, 48) → (54, 58)
            moveTo(54f * s, 48f * s); lineTo(54f * s, 58f * s)
            // Chevron: (49,53) → (54,58) → (59,53)
            moveTo(49f * s, 53f * s); lineTo(54f * s, 58f * s); lineTo(59f * s, 53f * s)
        }
        drawPath(
            path  = arrow,
            color = Color.White,
            style = Stroke(
                width = 1.9f * s,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

// ── helpers ────────────────────────────────────────────────────────────────

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRoundRectFilled(
    x: Float, y: Float, w: Float, h: Float, r: Float, color: Color,
) {
    drawRoundRect(
        color        = color,
        topLeft      = Offset(x, y),
        size         = Size(w, h),
        cornerRadius = CornerRadius(r, r),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRoundRectOutlined(
    x: Float, y: Float, w: Float, h: Float, r: Float,
    fillColor: Color, strokeColor: Color, strokeWidth: Float,
    dashPattern: FloatArray? = null,
) {
    val rect = Rect(Offset(x, y), Size(w, h))
    drawRoundRect(
        color        = fillColor,
        topLeft      = rect.topLeft,
        size         = rect.size,
        cornerRadius = CornerRadius(r, r),
    )
    drawRoundRect(
        color        = strokeColor,
        topLeft      = rect.topLeft,
        size         = rect.size,
        cornerRadius = CornerRadius(r, r),
        style        = Stroke(
            width      = strokeWidth,
            pathEffect = dashPattern?.let { PathEffect.dashPathEffect(it, 0f) },
        ),
    )
}
