package com.offcalls.ui.screens.search

import com.offcalls.util.OffLog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.offcalls.data.ContactRepository
import com.offcalls.data.PermissionHealth
import com.offcalls.data.Repositories
import com.offcalls.data.Tier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * Drives the查找页 (PRD §5.0): (query, repository) → [SearchUiState], with a 150ms debounce.
 *
 * Observes [Repositories.flow] (not a captured snapshot) so a post-sync repository swap refreshes
 * the find page even if this ViewModel was constructed before the sync (audit P0). The repository
 * source is injectable so [compute] is unit-testable with a fake/in-memory repo.
 */
@OptIn(FlowPreview::class)
class SearchViewModel(
    private val repoFlow: StateFlow<ContactRepository> = Repositories.flow,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    debounceMs: Long = DEBOUNCE_MS,
) : ViewModel() {

    /** No-arg ctor for `androidx.lifecycle.viewmodel.compose.viewModel()` (reflection). */
    constructor() : this(Repositories.flow)

    /** Test/unit ctor: a fixed repository wrapped in a one-shot flow. */
    constructor(repo: ContactRepository) : this(MutableStateFlow(repo))

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val uiState: StateFlow<SearchUiState> =
        combine(_query.debounce(debounceMs), repoFlow) { q, repo -> compute(q, repo) }
            .flowOn(computeDispatcher)
            // Initial value must be DB-free: this runs on the main thread, and the idle org tree needs the
            // 浏览集 from Room. The first real compute lands on [computeDispatcher] a frame later.
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState.Loading)

    private val _banner = MutableStateFlow<HealthBannerInfo?>(null)
    /** Health banner (PRD §4.6); the route re-reads permissions on every resume — see [refreshHealth]. */
    val banner: StateFlow<HealthBannerInfo?> = _banner.asStateFlow()

    /** Called on each ON_RESUME, so changes made in system settings show on return (P4 A7). */
    fun refreshHealth(h: PermissionHealth) {
        _banner.value = searchHealthBanner(h)
    }

    fun onQueryChange(q: String) {
        _query.value = q
    }

    fun clear() {
        _query.value = ""
    }

    /** Pure mapping from a query (+ the current repository) to render state. Exposed for tests. */
    fun compute(q: String, repo: ContactRepository = repoFlow.value): SearchUiState {
        if (!repo.isReady()) return SearchUiState.NotSynced
        // §5.8.4: contacts outside the 浏览集 only answer number / name-prefix — say so when present.
        val lookupHint = LookupSearchHint.text(repo.lookupOnlyCount(Tier.Direct), repo.lookupOnlyCount(Tier.Industry))
        if (q.isBlank()) {
            // Idle: the 浏览集 gets an org tree; lookup-only contacts show the capability hint
            // instead (they aren't in memory to aggregate) — §5.0.10 + §5.8.4.
            return SearchUiState.Idle(repo.orgTree(Tier.Direct), repo.orgTree(Tier.Industry), lookupHint)
        }
        val results = repo.search(q)
        return if (results.isEmpty) {
            OffLog.d(TAG, "compute: no result (qlen=${q.length})")   // §6.5: no raw query content
            SearchUiState.NoResult(q, lookupHint)
        } else {
            SearchUiState.Results(results, lookupHint)
        }
    }

    companion object {
        private const val TAG = "OffCalls/SearchVM"
        const val DEBOUNCE_MS = 150L
    }
}
