package com.offcalls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.ui.theme.MonoFamily
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Mirrors `design-v4/project/search.jsx` `OrgBrowse` + `OrgTreeNode`.
 *
 * PRD §5.0.10 (idle-state organization tree):
 *   - **Variable depth**: tier root (直属层/行业层) → each 第 1 段 → 0..N nested sub-orgs → contact. Each node is
 *     rendered the same way and drills down one level on tap; depth follows the data.
 *   - Default state: every node (root + each sub-org) collapsed
 *   - Each contact row shows up to 2 phones (right-aligned); 3+ collapses behind a bare
 *     chevron (v4 — dropped the old "+N" count for a calmer, narrower toggle)
 *
 * The contact row's chevron is the **only** clickable affordance for expand/collapse.
 * Pills fire ACTION_DIAL; the name is inert — no mis-tap.
 *
 * Emitted as lazy items — the header, then one item per visible [OrgRow] ([OrgTreeRows.flatten]) —
 * so a large expanded department only composes what's on screen (§5.0.8). Expansion state is the
 * caller's (keyed by [OrgRow.Node.path]); it must outlive the items scrolling away.
 */
fun LazyListScope.orgBrowseItems(
    rows: List<OrgRow>,
    onToggle: (path: String) -> Unit,
    onDial: (String) -> Unit,
) {
    item(key = "org-head") {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text  = "按组织浏览",
                color = OffCallsTokens.Muted,
                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
            )
            HorizontalDivider(color = OffCallsTokens.Line2)
        }
    }
    items(rows, key = { it.key }, contentType = { it::class }) { row ->
        when (row) {
            is OrgRow.Node -> OrgTreeNodeRow(
                label    = row.label,
                count    = row.count,
                depth    = row.depth,
                isRoot   = row.isRoot,
                expanded = row.expanded,
                onToggle = { onToggle(row.path) },
            )
            is OrgRow.Person -> OrgTreeContactRow(
                depth  = row.depth,
                name   = row.contact.contact.name,
                phones = row.contact.contact.phones,
                onDial = onDial,
            )
        }
    }
}

@Composable
private fun OrgTreeNodeRow(
    label: String,
    count: Int,
    depth: Int,
    isRoot: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    OrgTreeRowBase(depth = depth, expanded = expanded, onClick = onToggle, showCaret = true) {
        Text(
            text  = label,
            style = if (isRoot) TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    else TextStyle(fontSize = 14.sp),
            color = OffCallsTokens.Ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        CountText(count)
    }
    HorizontalDivider(color = OffCallsTokens.Line2)
}

@Composable
private fun OrgTreeRowBase(
    depth: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    showCaret: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = (16 + depth * 18).dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showCaret) {
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = OffCallsTokens.Muted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        content()
    }
}

@Composable
private fun CountText(count: Int) {
    Text(
        text  = "${"%,d".format(count)} 人",
        style = TextStyle(fontFamily = MonoFamily, fontSize = 12.sp),
        color = OffCallsTokens.Muted,
    )
}

/**
 * Contact row in the org tree (third level) — v4 layout, unified with `ResultRow`.
 *
 *   `[姓名]  …  [号码 FlowRow · 右对齐]  [⌄]`
 *
 *   - name on the left (wrap-content), phones fill the remaining width right-aligned and
 *     wrap (continuation style: already-shown numbers stay put, extras flow below)
 *   - ≤ 2 phones → both shown, no toggle (zero-interaction; covers the realistic majority)
 *   - 3+ phones → first 2 shown + bare chevron (no `+N` count) reveals the rest
 *   - the chevron ([PhoneToggle], shared with ResultRow) is the **only** expand affordance;
 *     pills fire ACTION_DIAL, name is inert — no mis-tap
 *   - row tint deepens to #ECE6D8 while expanded
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrgTreeContactRow(
    depth: Int,
    name: String,
    phones: List<String>,
    onDial: (String) -> Unit,
) {
    val collapsedCount = minOf(2, phones.size)
    val expandable = phones.size > collapsedCount
    var open by remember { mutableStateOf(false) }
    val showAll = open || !expandable
    val visibleIdx = if (showAll) phones.indices.toList() else (0 until collapsedCount).toList()

    val bg = if (open && expandable) Color(0xFFECE6D8) else OffCallsTokens.Card2
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(start = (16 + depth * 18).dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text  = name,
            style = TextStyle(fontSize = 14.sp),
            color = OffCallsTokens.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
        // phones — fill remaining width, right-aligned, wrap (continuation style)
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
            verticalArrangement   = Arrangement.spacedBy(5.dp),
        ) {
            visibleIdx.forEach { i ->
                PhonePill(phone = phones[i], onClick = { onDial(phones[i]) }, hPadding = 6)
            }
        }
        if (expandable) {
            PhoneToggle(open = showAll, onClick = { open = !open })
        }
    }
    HorizontalDivider(color = if (open && expandable) OffCallsTokens.Line else OffCallsTokens.Line2)
}
