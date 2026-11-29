package com.offcalls.data

import com.offcalls.util.OffLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide holder of the 查找页 repository. The CallScreeningService does not read it: the call
 * path queries the 号码库 directly via [AppData.calls].
 *
 * Exposed as a [StateFlow] so a successful sync ([replace] from [AppData.reloadRepository]) is
 * *observed* by an already-alive search ViewModel (PRD §5.0 / §5.1 — returning to the find page
 * after syncing must show the new data, not a stale snapshot captured at VM construction).
 * */
object Repositories {

    private const val TAG = "OffCalls/Repos"

    // Empty until AppData.ensureReady → reloadRepository publishes the 号码库 repository. Never seeds
    // mock data here, so a fresh install with seeding disabled starts genuinely "未同步".
    private val _flow = MutableStateFlow<ContactRepository>(InMemoryContactRepository(emptyList(), emptyList()))

    /** Observable handle — collected by [com.offcalls.ui.screens.search.SearchViewModel]. */
    val flow: StateFlow<ContactRepository> = _flow.asStateFlow()

    /** Latest repository (snapshot read). */
    val contacts: ContactRepository get() = _flow.value

    fun replace(repo: ContactRepository) {
        OffLog.i(TAG, "contacts repository replaced (ready=${repo.isReady()})")
        _flow.value = repo
    }
}
