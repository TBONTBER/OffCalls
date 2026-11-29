package com.offcalls.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.data.Contact
import com.offcalls.data.PhoneNormalizer
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Mirrors `design-v4/project/search.jsx` `ResultRow` + `.result-row` CSS.
 *
 * v4 layout (chat3 critique #2 + chat4 "号码竖排"):
 *   - `meta` column on the LEFT: 姓名 (line 1) + 组织 (line 2), both left-aligned, muted org
 *   - `phones` column on the RIGHT: **always a vertical, right-aligned stack** of mono pills.
 *     The row is already two lines tall (name + org), so 1–2 phones stack "for free" and
 *     form a 2×2 grid (phone-1 ↔ name, phone-2 ↔ org). Only one pill's width is reserved,
 *     so the org never gets clipped by phantom wrap-width.
 *   - `toggle` anchored top-right (bare chevron, no `+N` count) — collapse/expand never
 *     moves it (stability principle).
 *
 * Multi-phone visibility:
 *   - ≤ 2 phones → all shown
 *   - 3+ phones, a token matched some phone → matched phones (＋1 filler to reach 2 rows);
 *     search completeness keeps matched numbers in the default set
 *   - 3+ phones, no phone matched → first 2; chevron reveals the rest
 *
 * No tier tag (PRD §5.0.6: organization field already conveys tier membership).
 * Click on a phone pill fires ACTION_DIAL via [onDial] at the call site.
 */
@Composable
fun ResultRow(
    contact: Contact,
    query: String?,
    onDial: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val phones = contact.phones
    // Which phones actually match the query — uses the SAME per-phone digit forms (national +
    // E.164) as SearchEngine, so a country-coded query ("8613800001111") still flags the phone
    // stored as "138 0000 1111" and keeps it in the 3+ default-visible set (PRD §5.0.5).
    val matched = remember(phones, query) { phoneMatchFlags(phones, query) }
    val defaultVisible = remember(phones, matched) { computeDefaultVisible(phones.size, matched) }
    val hiddenCount = phones.size - defaultVisible.size
    val expandable = hiddenCount > 0

    var open by remember(contact.id) { mutableStateOf(false) }
    val showAll = open || !expandable
    val visibleIdx = if (showAll) phones.indices.toList() else defaultVisible

    Row(
        modifier = modifier
            .fillMaxWidth()
            // Uniform row height: reserve the height of two collapsed phone pills so a single-phone
            // row matches a 2-phone row (fixes the ~8dp drift seen when searching "138"). heightIn —
            // not a fixed height — so a 3+ phone row can still grow taller when expanded.
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        // Center meta + phone group so a single phone pill sits midway between 姓名 and 组织
        // ("整组竖直居中"). The toggle is pinned top-right separately (below) for expand stability.
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // meta column — absorbs slack, pushes phones right; min 72dp keeps name room
        Column(
            modifier = Modifier.weight(1f).widthIn(min = 72.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            HighlightedText(
                text  = contact.name,
                query = query,
                style = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp),
                color = OffCallsTokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HighlightedText(
                text  = contact.organization,
                query = query,
                style = TextStyle(fontSize = 12.sp),
                color = OffCallsTokens.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // phones column — vertical, right-aligned (wrap-content width)
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            visibleIdx.forEach { i ->
                PhonePill(phone = phones[i], query = query, onClick = { onDial(phones[i]) }, hPadding = 6)
            }
        }
        // toggle — pinned top-right (stable position on expand), not centered with meta/phones
        if (expandable) {
            PhoneToggle(open = showAll, onClick = { open = !open }, modifier = Modifier.align(Alignment.Top))
        }
    }
    HorizontalDivider(color = OffCallsTokens.Line2)
}

/**
 * Per-phone match flags for [query] — mirrors `SearchEngine`'s phone matching so the UI and the
 * search agree on which numbers matched. A phone matches a token when the token text is a substring
 * of the raw phone, OR the token's digits are a substring of any of the phone's digit forms
 * (national digits AND E.164 digits, exactly like `IndexedContact.from`). Pure → unit-tested.
 */
internal fun phoneMatchFlags(phones: List<String>, query: String?): List<Boolean> {
    val tokens = query?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }
        ?.map { it.lowercase() to PhoneNormalizer.digitsOnly(it) }
        ?: emptyList()
    if (tokens.isEmpty()) return List(phones.size) { false }
    return phones.map { p ->
        val pl = p.lowercase()
        val n = PhoneNormalizer.normalize(p)
        val digitForms = listOfNotNull(
            n.digits.ifEmpty { null },
            n.e164?.let(PhoneNormalizer::digitsOnly),
        )
        tokens.any { (text, digits) ->
            pl.contains(text) || (digits.isNotEmpty() && digitForms.any { it.contains(digits) })
        }
    }
}

/**
 * Default-visible phone indices given match flags. Mirrors v4 `defaultVisible` logic.
 *  - ≤2 → all
 *  - 3+ with any match → matched (＋first unmatched to reach 2 rows), sorted
 *  - 3+ none match → [0, 1]
 */
internal fun computeDefaultVisible(size: Int, matched: List<Boolean>): List<Int> {
    if (size <= 2) return (0 until size).toList()
    val anyMatch = matched.any { it }
    if (!anyMatch) return listOf(0, 1)
    val result = (0 until size).filter { matched[it] }.toMutableList()
    if (result.size < 2) {
        for (i in 0 until size) {
            if (i !in result) { result.add(i); break }
        }
        result.sort()
    }
    return result
}

/**
 * Bare expand/collapse chevron (v4 `.toggle-btn` — no `+N` count, transparent bg,
 * muted → accent on hover/open). 24dp tall, anchored to the row's top-right.
 *
 * Shared with the org-tree contact rows (`OrgTree.kt`) so both pages toggle identically.
 */
@Composable
internal fun PhoneToggle(open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = if (open) "收起号码" else "展开更多号码",
            tint = if (open) OffCallsTokens.Accent else OffCallsTokens.Muted,
            modifier = Modifier.size(16.dp),
        )
    }
}
