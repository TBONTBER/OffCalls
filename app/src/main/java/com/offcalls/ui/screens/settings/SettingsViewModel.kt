package com.offcalls.ui.screens.settings

import com.offcalls.util.OffLog
import com.offcalls.util.Redact
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.offcalls.data.AppData
import com.offcalls.data.PermissionHealth
import com.offcalls.data.SyncError
import com.offcalls.data.SyncPhase
import com.offcalls.data.SyncProgress
import com.offcalls.data.Tier
import com.offcalls.data.TierMeta
import com.offcalls.data.TierState
import com.offcalls.data.sync.SyncOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val health: PermissionHealth,
    val direct: TierState,
    val industry: TierState,
    val lockPrivacy: Boolean = false,   // 锁屏隐私模式 (PRD §5.7.1)
)

/**
 * Settings page state (PRD §5.7): per-tier URL/sync/status + permission health.
 *
 * Thin glue over the unit-tested [AppData]/SyncEngine — the sync orchestration logic lives
 * (and is tested) there; this just drives the button state machine and reloads the view.
 */
class SettingsViewModel(
    private val doSync: suspend (Tier, String, (SyncProgress) -> Unit) -> SyncOutcome = AppData::sync,
    private val doClear: suspend (Tier) -> Unit = AppData::clear,
    private val ensureReady: suspend () -> Unit = AppData::ensureReady,
    private val readMeta: (Tier) -> TierMeta? = AppData::meta,
    private val readUrl: (Tier) -> String? = AppData::url,
    private val readLockPrivacy: () -> Boolean = AppData::isLockPrivacy,
    private val writeLockPrivacy: (Boolean) -> Unit = AppData::setLockPrivacy,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val editedUrls = mutableMapOf<Tier, String>()
    private val syncing = mutableSetOf<Tier>()
    private val progress = mutableMapOf<Tier, SyncProgress>()   // current phase (+ shard n/m) while syncing
    private val notes = mutableMapOf<Tier, String?>()      // transient success/304 note (§5.7.2)
    private val errors = mutableMapOf<Tier, String?>()
    private var health = PermissionHealth(callScreeningGranted = false, notificationsGranted = false)

    var ui by mutableStateOf(build())
        private set

    init {
        // The tier meta is read off the main thread once; re-render when it's in (§1.3: no main-thread DB).
        viewModelScope.launch {
            withContext(io) { ensureReady() }
            ui = build()
        }
    }

    fun refreshHealth(h: PermissionHealth) {
        health = h
        ui = build()
    }

    fun setLockPrivacy(on: Boolean) {
        writeLockPrivacy(on)
        ui = build()
    }

    fun onUrlChange(tier: Tier, value: String) {
        editedUrls[tier] = value
        errors[tier] = null
        ui = build()
    }

    fun sync(tier: Tier) {
        if (tier in syncing) return
        val url = currentUrl(tier).trim()
        val urlError = SettingsValidation.validateUrl(url)
        if (url.isEmpty() || urlError != null) {
            errors[tier] = urlError ?: "请先填写号码簿 URL"
            ui = build()
            return
        }
        syncing += tier
        progress[tier] = SyncProgress(SyncPhase.Fetch)
        errors[tier] = null
        notes[tier] = null
        ui = build()
        viewModelScope.launch {
            // Last line of defense: SyncEngine maps known local-IO failures to Failed(Storage), but a
            // null outcome here means an *unexpected* throw — we still clear 同步中 and show an error so
            // the card never sticks. Cancellation (VM cleared) is rethrown, not swallowed.
            val outcome: SyncOutcome? = try {
                withContext(io) {
                    doSync(tier, SettingsValidation.normalize(url)) { p ->
                        // SyncEngine reports progress on the IO thread → hop to Main to mutate state.
                        viewModelScope.launch(Dispatchers.Main.immediate) {
                            if (tier in syncing) { progress[tier] = p; ui = build() }
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                OffLog.e(TAG, "sync $tier crashed unexpectedly (${Redact.error(t)})")   // no `t`: its message/trace may quote payload
                null
            }
            syncing -= tier
            progress.remove(tier)
            errors[tier] = if (outcome != null) SettingsStatusText.error(outcome) else "同步失败，请重试"
            notes[tier] = outcome?.let { SettingsStatusText.note(it) }
            OffLog.d(TAG, "sync $tier → ${outcome ?: "crashed"}")
            ui = build()
            // Success / 304 note is transient (~5s) then reverts to the steady "已同步" line (§5.7.2).
            if (notes[tier] != null) {
                launch { delay(NOTE_TTL_MS); if (tier !in syncing) { notes[tier] = null; ui = build() } }
            }
        }
    }

    /** Ignored while [tier] syncs (the button is disabled then too); AppData also serializes the two. */
    fun clear(tier: Tier) {
        if (tier in syncing) return
        editedUrls.remove(tier)
        errors[tier] = null
        notes[tier] = null
        // Clearing drops the tier's 号码库 rows (Room) → off the main thread; the card re-renders once done.
        viewModelScope.launch {
            withContext(io) { doClear(tier) }
            ui = build()
        }
    }

    private fun currentUrl(tier: Tier): String =
        editedUrls[tier] ?: readUrl(tier) ?: ""

    private fun build(): SettingsUiState =
        SettingsUiState(
            health = health,
            direct = tierState(Tier.Direct),
            industry = tierState(Tier.Industry),
            lockPrivacy = readLockPrivacy(),
        )

    private fun tierState(tier: Tier): TierState {
        val meta = readMeta(tier)
        val url = currentUrl(tier)
        val errText = errors[tier]
        val p = progress[tier]
        return TierState(
            tier = tier,
            url = url.ifEmpty { null },
            urlError = SettingsValidation.validateUrl(url),
            records = meta?.count ?: 0,                      // the whole 号码库 layer
            added = meta?.added ?: 0,
            removed = meta?.removed ?: 0,
            lastSyncRelative = meta?.lastSyncEpochMs?.let(::relativeTime),
            syncing = if (tier in syncing) (p?.phase ?: SyncPhase.Fetch) else null,
            syncDone = p?.done ?: 0,
            syncTotal = p?.total ?: 0,
            error = errText?.let { SyncError(SyncError.Kind.Network, it) },
            partialWrite = meta?.partial == true,           // persisted: mixed shards until a full sync
            note = notes[tier],
        )
    }

    // Status-text mapping (error / note) lives in the pure, unit-tested [SettingsStatusText].

    companion object {
        private const val TAG = "OffCalls/SettingsVM"
        private const val NOTE_TTL_MS = 5_000L

        private fun relativeTime(epochMs: Long): String {
            val diff = System.currentTimeMillis() - epochMs
            return when {
                diff < 60_000        -> "刚刚"
                diff < 3_600_000     -> "${diff / 60_000} 分钟前"
                diff < 86_400_000    -> "${diff / 3_600_000} 小时前"
                diff < 7 * 86_400_000L -> "${diff / 86_400_000} 天前"
                else                 -> "${diff / 86_400_000} 天前"
            }
        }
    }
}
