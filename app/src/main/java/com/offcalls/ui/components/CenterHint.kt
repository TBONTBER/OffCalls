package com.offcalls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Glyph variant for [CenterHint].
 *
 *  - [Search] (default): muted square + 🔍, used for "no result" hints
 *  - [EmptyBook]:        stacked phonebook cards + accent download corner
 *                        (used for "尚未同步号码簿" empty state, v3)
 */
enum class CenterGlyph { Search, EmptyBook }

/**
 * Center-of-screen empty / hint block. Mirrors `design-v3/project/search.jsx CenterHint`.
 *
 * Optional [action] renders an accent button-style row.
 */
@Composable
fun CenterHint(
    title: String,
    sub: String? = null,
    action: String? = null,
    glyph: CenterGlyph = CenterGlyph.Search,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (glyph) {
            CenterGlyph.EmptyBook -> PhonebookEmptyGlyph()
            CenterGlyph.Search    -> Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(OffCallsTokens.Card2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = OffCallsTokens.Muted)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(title, color = OffCallsTokens.Ink2, style = TextStyle(fontSize = 14.sp, textAlign = TextAlign.Center))
        sub?.let { Text(it, color = OffCallsTokens.Muted, style = TextStyle(fontSize = 12.sp, textAlign = TextAlign.Center)) }
        if (action != null) {
            Row(
                modifier = Modifier.padding(top = 10.dp).clickable(onClick = onAction),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(action, color = OffCallsTokens.Accent, style = TextStyle(fontSize = 13.sp))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = OffCallsTokens.Accent)
            }
        }
    }
}
