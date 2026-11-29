package com.offcalls.ui.screens.search

import com.offcalls.data.OrgTree
import com.offcalls.data.SearchResults

/**
 * Render state for the查找页, derived from query + repository (PRD §5.0).
 *
 *  - [Loading]    first state, before the first compute (on a background dispatcher) lands —
 *                building it must not touch the 号码库: the VM is constructed on the main thread
 *  - [NotSynced]  号码簿为空 → empty-book hint
 *  - [Idle]       query 空、已同步 → 组织树浏览
 *  - [Results]    有命中 → 分层列表
 *  - [NoResult]   有 query 但无命中 → 空态文案
 *
 * [Results]/[NoResult] carry the §5.8.4 [lookupHint] (null when the whole phonebook is browsable) so the find page can warn
 * that lookup-only contacts (outside the 浏览集) only answer number / name-prefix queries.
 */
sealed interface SearchUiState {
    data object Loading : SearchUiState
    data object NotSynced : SearchUiState
    data class Idle(val direct: OrgTree?, val industry: OrgTree?, val lookupHint: String? = null) : SearchUiState
    data class Results(val results: SearchResults, val lookupHint: String? = null) : SearchUiState
    data class NoResult(val query: String, val lookupHint: String? = null) : SearchUiState
}
