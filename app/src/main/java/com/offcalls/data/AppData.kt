package com.offcalls.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.StatFs
import com.offcalls.util.OffLog
import com.offcalls.data.db.RoomPhoneDb
import com.offcalls.data.sync.HttpFetcher
import com.offcalls.data.sync.HttpUrlFetcher
import com.offcalls.data.sync.SyncEngine
import com.offcalls.data.sync.SyncOutcome
import com.offcalls.data.sync.confirmsUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Process-wide data wiring (PRD §5.1 / §6.5): the 号码库 [db], the sync [engine], and the
 * [Repositories] publication read by the search ViewModel and the screening service.
 *
 * Two-step start so the main thread never touches disk (安卓开发规范 §1.3):
 *  - [init] (Application.onCreate, main) only builds objects — Room opens lazily.
 *  - [ensureReady] (suspend, IO, idempotent) does the one-time work: first-run seed, reading
 *    [TierMeta] and publishing the repository. Called by the Activity on start and by sync.
 *    No contact is loaded here — only metadata.
 *
 * The call path does **not** go through [ensureReady]: it uses [calls], which needs only the
 * has-phonebook flag and the 号码库 (no start-up work, no writes, no lock).
 */
object AppData {

    private const val TAG = "OffCalls/AppData"
    private const val PREFS = "offcalls"
    private const val KEY_SEEDED = "seeded_v1"
    private const val KEY_ONBOARDED = "onboarded_v1"
    private const val KEY_LOCK_PRIVACY = "lock_privacy_v1"
    /** Any tier holds rows? Gate for the call path ([CallIdentifier]) — read without touching the DB. */
    private const val KEY_HAS_PHONEBOOK = "has_phonebook_v1"
    /** Per-tier phonebook URL (`url_direct_v1` / `url_industry_v1`) — config, kept out of the 号码库. */
    private fun keyUrl(tier: Tier) = "url_${tier.name.lowercase()}_v1"

    /**
     * Seed the bundled sample phonebook on a fresh install?
     *   - `false` (default): PRD-faithful first run — onboarding → 未同步空态 → 首次配置 (§4.1).
     *   - `true`: no-server demo build — search / 来电识别 work immediately off [MockDirectory].
     * Existing installs keep whatever they already persisted regardless of this flag.
     */
    private const val SEED_SAMPLE_ON_FIRST_RUN = false

    private lateinit var appContext: Context
    lateinit var db: PhoneDb
        private set
    lateinit var engine: SyncEngine
        private set

    private val readyLock = Mutex()
    /**
     * One phonebook writer at a time, across tiers. A clear landing mid-sync would be undone by the
     * shards / URL the sync still writes; and since [KEY_HAS_PHONEBOOK] spans both tiers, clearing
     * one tier while the other's first sync hasn't landed a row yet would re-derive it as false and
     * skip calls until that sync ends. Syncs are user-initiated, so serializing them costs nothing.
     */
    private val writeLock = Mutex()
    @Volatile private var ready = false

    private val _meta = MutableStateFlow<Map<Tier, TierMeta>>(emptyMap())
    /** Cached per-tier sync metadata — memory only, safe to read on the main thread. */
    val meta: StateFlow<Map<Tier, TierMeta>> = _meta.asStateFlow()

    /** Caller identification for the screening service (see [CallIdentifier]). Safe before [ensureReady]. */
    val calls: CallIdentifier by lazy {
        CallIdentifier(::hasPhonebook) { DbMatchSource(db) }
    }

    /** Cheap gate: one prefs boolean, no DB. Safe to call before [init] (→ false). */
    fun hasPhonebook(): Boolean =
        ::appContext.isInitialized && prefs().getBoolean(KEY_HAS_PHONEBOOK, false)

    /**
     * Persist the gate synchronously (`commit`, callers are on IO): a lost async write after a
     * process kill could leave it stale *false*, which would silently skip calls.
     */
    @SuppressLint("ApplySharedPref")   // deliberate commit, see above
    private fun setHasPhonebook(value: Boolean) {
        if (prefs().getBoolean(KEY_HAS_PHONEBOOK, false) != value) {
            prefs().edit().putBoolean(KEY_HAS_PHONEBOOK, value).commit()
        }
    }

    /** [fetcher] is swappable for instrumented tests only (a scripted fake instead of the network). */
    fun init(context: Context, fetcher: HttpFetcher = HttpUrlFetcher()) {
        appContext = context.applicationContext
        db = RoomPhoneDb(appContext)
        engine = SyncEngine(
            fetcher, db,
            freeBytes = { StatFs(appContext.dataDir.path).availableBytes },
        )
    }

    /** One-time IO start-up (see class KDoc). Cheap no-op once done. */
    suspend fun ensureReady() {
        if (ready) return
        readyLock.withLock {
            if (ready) return
            withContext(Dispatchers.IO) {
                if (SEED_SAMPLE_ON_FIRST_RUN) seedOnFirstRunIfNeeded()
                reloadRepository()
            }
            ready = true
        }
    }

    private fun prefs() = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** First-run gate for the onboarding flow (PRD §4.1). Safe to call before [init]. */
    fun isOnboarded(): Boolean =
        ::appContext.isInitialized && prefs().getBoolean(KEY_ONBOARDED, false)

    /** Called when the user finishes (or skips through) onboarding. */
    fun setOnboarded() {
        prefs().edit().putBoolean(KEY_ONBOARDED, true).apply()
        OffLog.i(TAG, "onboarding marked complete")
    }

    /**
     * 锁屏隐私模式 (PRD §5.3.2 / §5.7.1): redact call notifications while locked. Default off —
     * PRD-original VISIBILITY_PUBLIC behaviour. Safe to call before [init].
     */
    fun isLockPrivacy(): Boolean =
        ::appContext.isInitialized && prefs().getBoolean(KEY_LOCK_PRIVACY, false)

    fun setLockPrivacy(on: Boolean) {
        prefs().edit().putBoolean(KEY_LOCK_PRIVACY, on).apply()
        OffLog.i(TAG, "lock privacy → $on")
    }

    /**
     * Re-read [TierMeta] (a handful of rows, no contacts) and publish a fresh repository. IO thread.
     * The repository loads its 浏览集 lazily on the first search, never here. Returns the total row count.
     */
    fun reloadRepository(): Int {
        val metas = Tier.entries.mapNotNull { t -> db.currentMeta(t)?.let { t to it } }.toMap()
        _meta.value = metas
        val total = metas.values.sumOf { it.count }
        setHasPhonebook(total > 0)
        Repositories.replace(
            TieredContactRepository(
                db,
                Tier.entries.associateWith { t ->
                    TieredContactRepository.TierCounts(metas[t]?.count ?: 0, metas[t]?.browsableCount ?: 0)
                },
            ),
        )
        OffLog.i(TAG, "repository reloaded: " + Tier.entries.joinToString { t ->
            "$t=${metas[t]?.count ?: 0} (浏览集 ${metas[t]?.browsableCount ?: 0})"
        })
        return total
    }

    /** Sync one tier, then refresh the repository (also after a partial sync — data did change). */
    suspend fun sync(tier: Tier, url: String, onProgress: (SyncProgress) -> Unit = {}): SyncOutcome {
        ensureReady()
        return writeLock.withLock { syncLocked(tier, url, onProgress) }
    }

    private suspend fun syncLocked(tier: Tier, url: String, onProgress: (SyncProgress) -> Unit): SyncOutcome {
        // Raise the call gate *before* rows can land: if the process dies mid-sync, the flag errs
        // on true (harmless) rather than false (calls silently skipped). Re-derived in finally.
        setHasPhonebook(true)
        var outcome: SyncOutcome? = null
        try {
            // Rows from [url] are about to land → it is now where this tier resumes from, even if
            // the sync is then cancelled or the process killed (no finally runs then).
            outcome = engine.sync(tier, url, onWriteStart = { rememberUrl(tier, url) }, onProgress = onProgress)
            return outcome
        } finally {
            reloadRepository()
            if (outcome?.confirmsUrl == true) rememberUrl(tier, url)   // also covers a 304 (no write)
        }
    }

    @SuppressLint("ApplySharedPref")   // IO thread; must be durable before the first row write
    private fun rememberUrl(tier: Tier, url: String) {
        if (url(tier) != url) prefs().edit().putString(keyUrl(tier), url).commit()
    }

    /** User-initiated "清空本层" (PRD §5.1.6) — rows, shards and meta. Waits out a running sync. */
    @SuppressLint("ApplySharedPref")   // IO thread; the forgotten URL must not come back after a kill
    suspend fun clear(tier: Tier) {
        ensureReady()
        writeLock.withLock {
            withContext(Dispatchers.IO) {
                db.clear(tier)
                prefs().edit().remove(keyUrl(tier)).commit()   // 清空本层 forgets its URL too, as before
                reloadRepository()
            }
        }
    }

    /**
     * The tier's configured URL (may carry a token — never log it unredacted). Lives in prefs, not the
     * 号码库, so a lost / rebuilt DB still knows where to resync from. Main-thread safe.
     */
    fun url(tier: Tier): String? =
        if (!::appContext.isInitialized) null else prefs().getString(keyUrl(tier), null)

    /** Cached meta for the settings card (main-thread safe). */
    fun meta(tier: Tier): TierMeta? = _meta.value[tier]

    /**
     * First launch only: seed the bundled sample so the trial build is usable before a real
     * 号码簿 URL is configured. Gated by a prefs flag so a later "清空本层" actually sticks.
     */
    private fun seedOnFirstRunIfNeeded() {
        val prefs = prefs()
        if (prefs.getBoolean(KEY_SEEDED, false)) return
        val now = System.currentTimeMillis()
        for ((tier, contacts) in listOf(Tier.Direct to MockDirectory.directTier, Tier.Industry to MockDirectory.industryTier)) {
            // The sample is small → all of it is browsable (fuzzy search + org tree), as before.
            val rows = contacts.map { DbContact.of(it.copy(browsable = it.browsable ?: true), tier) }
            db.replaceAll(tier, rows)
            db.saveMeta(tier, TierMeta(
                lastSyncEpochMs = now, count = rows.size, browsableCount = rows.count { it.browsable },
            ))
        }
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
        OffLog.i(TAG, "first run: seeded sample phonebook (direct=${MockDirectory.directTier.size}, industry=${MockDirectory.industryTier.size})")
    }
}
