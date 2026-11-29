package com.offcalls.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.offcalls.data.InMemoryContactRepository
import com.offcalls.data.PermissionHealth
import com.offcalls.data.SearchResults
import com.offcalls.data.Tier
import com.offcalls.permission.Permissions
import com.offcalls.ui.components.*
import com.offcalls.ui.theme.OffCallsTheme
import com.offcalls.ui.theme.OffCallsTokens
import com.offcalls.ui.theme.SansFamily

/**
 * 查找页 (PRD §5.0) — state-driven (P1).
 *
 * [SearchRoute] is the stateful entry point used by the nav graph; [SearchScreenContent] is a
 * stateless renderer driven by [SearchUiState], kept separate so `@Preview` can feed it real
 * states built from the in-memory sample repository.
 */
@Composable
fun SearchRoute(
    onOpenSettings: () -> Unit,
    onDial: (String) -> Unit,
    vm: SearchViewModel = viewModel(),
) {
    val context = LocalContext.current
    // Re-read permissions on every resume: the user may have changed them in system settings (PRD §4.6).
    LifecycleResumeEffect(Unit) {
        vm.refreshHealth(Permissions.health(context))
        onPauseOrDispose {}
    }
    val query by vm.query.collectAsState()
    val uiState by vm.uiState.collectAsState()
    val banner by vm.banner.collectAsState()
    // The bar is disabled while nothing is synced: drop a query left over from before 清空本层.
    val notSynced = uiState is SearchUiState.NotSynced
    LaunchedEffect(notSynced) { if (notSynced) vm.clear() }
    SearchScreenContent(
        query = query,
        uiState = uiState,
        onQueryChange = vm::onQueryChange,
        onClear = vm::clear,
        onOpenSettings = onOpenSettings,
        onDial = onDial,
        banner = banner,
    )
}

@Composable
fun SearchScreenContent(
    query: String,
    uiState: SearchUiState,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit,
    onDial: (String) -> Unit,
    banner: HealthBannerInfo? = null,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(OffCallsTokens.Bg)
            // Edge-to-edge (MainActivity.enableEdgeToEdge): Bg still fills the status-bar area, but
            // the top bar / content are pushed into the safe area so they don't overlap the系统状态栏.
            .statusBarsPadding(),
    ) {
        // Top bar + banner stay fixed; only the content area scrolls.
        FindTopBar(
            value          = query,
            onValueChange  = onQueryChange,
            enabled        = uiState !is SearchUiState.NotSynced,
            onClear        = onClear,
            onOpenSettings = onOpenSettings,
        )

        banner?.let {
            HealthBanner(
                text           = it.text,
                kind           = it.kind,
                onOpenSettings = onOpenSettings,
            )
        }

        // Org-tree expansion lives here, not in the rows: a row scrolled off screen is disposed.
        // Keyed by the trees, so a resync (new trees) starts collapsed again (§5.0.10).
        val idle = uiState as? SearchUiState.Idle
        val orgExpanded = remember(idle?.direct, idle?.industry) { mutableStateMapOf<String, Boolean>() }
        val orgRows by remember(idle?.direct, idle?.industry) {
            derivedStateOf { OrgTreeRows.flatten(idle?.direct, idle?.industry, orgExpanded.filterValues { it }.keys) }
        }

        // §5.0.8: results render in a LazyColumn (60fps over 100 rows). Every result row and every
        // visible org-tree row is its own lazy item, so only on-screen rows are composed.
        // navigationBarsPadding keeps the last row clear of the system navigation bar (edge-to-edge).
        LazyColumn(Modifier.fillMaxWidth().weight(1f).navigationBarsPadding()) {
            when (uiState) {
                SearchUiState.Loading -> {}   // one frame until the first background compute lands
                SearchUiState.NotSynced -> item {
                    CenterHint(
                        glyph    = CenterGlyph.EmptyBook,
                        title    = "尚未同步号码簿",
                        sub      = "前往设置添加号码簿源",
                        action   = "前往设置",
                        onAction = onOpenSettings,
                    )
                }
                is SearchUiState.Idle -> {
                    if (uiState.direct != null || uiState.industry != null) {
                        // At least one tier has a 浏览集; show the tree(s) + (if lookup-only rows are
                        // also present) the §5.8.4 capability hint below them.
                        orgBrowseItems(orgRows, onToggle = { p -> orgExpanded[p] = orgExpanded[p] != true }, onDial = onDial)
                        uiState.lookupHint?.let { hint -> item(key = "idle-lookup-hint") { LookupHintRow(hint) } }
                    } else {
                        // Synced but nothing to browse (lookup-only / empty 浏览集): a bare "按组织浏览"
                        // header would look broken — explain the state and invite a search instead.
                        item {
                            CenterHint(
                                title = "号码簿已同步",
                                sub = uiState.lookupHint ?: "输入姓名、组织或号码开始查找",
                            )
                        }
                    }
                }
                is SearchUiState.Results -> {
                    // §5.8.4 capability hint sits above the list when lookup-only rows are in play.
                    uiState.lookupHint?.let { hint -> item(key = "lookup-hint") { LookupHintRow(hint) } }
                    resultItems(uiState.results, query, onDial)
                }
                is SearchUiState.NoResult -> item {
                    // When lookup-only rows are in play, the hint is a more accurate sub than "试组织名".
                    CenterHint(
                        title = "未在号码簿中找到「${uiState.query}」",
                        sub = uiState.lookupHint ?: "可尝试组织名或号码片段",
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** Emits the per-tier section heads + each contact row as individual lazy items (PRD §5.0.8). */
private fun LazyListScope.resultItems(results: SearchResults, query: String, onDial: (String) -> Unit) {
    listOf(results.direct, results.industry).forEach { tier ->
        if (tier.total > 0) {
            item(key = "head-${tier.tier}") {
                TierSectionHead(
                    tier       = tierLabel(tier.tier),
                    totalCount = tier.total,
                    atLeast    = tier.atLeast,
                    shownCount = tier.shown.size,
                    truncated  = tier.truncated,
                )
            }
            items(tier.shown, key = { "${tier.tier}-${it.contact.id}" }) { ic ->
                ResultRow(contact = ic.contact, query = query, onDial = onDial)
            }
        }
    }
}

private fun tierLabel(tier: Tier): String = when (tier) {
    Tier.Direct -> "直属层"
    Tier.Industry -> "行业层"
}

/** §5.8.4 soft capability hint — muted single line above the results. */
@Composable
private fun LookupHintRow(text: String) {
    Text(
        text = "· $text",
        color = OffCallsTokens.Muted,
        style = TextStyle(fontFamily = SansFamily, fontSize = 12.sp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

// ── Previews — real states from the in-memory sample repository ──────────────
private fun previewState(query: String, synced: Boolean = true): SearchUiState {
    val repo = if (synced) InMemoryContactRepository.fromMock()
               else InMemoryContactRepository(emptyList(), emptyList())
    return when {
        !repo.isReady()  -> SearchUiState.NotSynced
        query.isBlank()  -> SearchUiState.Idle(repo.orgTree(Tier.Direct), repo.orgTree(Tier.Industry))
        else             -> repo.search(query).let {
            if (it.isEmpty) SearchUiState.NoResult(query) else SearchUiState.Results(it)
        }
    }
}

@Composable
private fun PreviewContent(query: String, synced: Boolean = true, health: PermissionHealth? = null) =
    OffCallsTheme {
        SearchScreenContent(
            query = query,
            uiState = previewState(query, synced),
            onQueryChange = {}, onClear = {}, onOpenSettings = {}, onDial = {},
            banner = health?.let(::searchHealthBanner),
        )
    }

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "A · 未同步")
@Composable private fun PreviewEmpty()      = PreviewContent("", synced = false)

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "B · idle 组织树")
@Composable private fun PreviewIdle()       = PreviewContent("")

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "C · 姓名搜索 张")
@Composable private fun PreviewName()       = PreviewContent("张")

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "D · 号码搜索 138")
@Composable private fun PreviewNumber()     = PreviewContent("138")

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "E · 组织子串 技术中台")
@Composable private fun PreviewOrg()        = PreviewContent("技术中台")

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "F · 无结果")
@Composable private fun PreviewNoResult()   = PreviewContent("周八")

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "G · 来电筛查未授权")
@Composable private fun PreviewRoleMissing() =
    PreviewContent("", health = PermissionHealth(callScreeningGranted = false, notificationsGranted = true))

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "H · 仅通知关闭")
@Composable private fun PreviewNotifMissing() =
    PreviewContent("", health = PermissionHealth(callScreeningGranted = true, notificationsGranted = false))
