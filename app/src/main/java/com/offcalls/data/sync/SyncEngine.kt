package com.offcalls.data.sync

import com.offcalls.util.OffLog
import com.offcalls.util.Redact
import com.offcalls.data.DbContact
import com.offcalls.data.NameOrder
import com.offcalls.data.PhoneDb
import com.offcalls.data.SyncPhase
import com.offcalls.data.SyncProgress
import com.offcalls.data.SyncStats
import com.offcalls.data.Tier
import com.offcalls.data.TierMeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.DigestInputStream
import kotlin.coroutines.coroutineContext

/** Result of one HTTP fetch (PRD §7.3 / §7.4); [Ok.value] is whatever the caller's consumer built. */
sealed interface FetchResult<out T> {
    data class Ok<T>(val value: T, val etag: String?, val lastModified: String? = null) : FetchResult<T>
    data object NotModified : FetchResult<Nothing>                       // 304
    data class HttpError(val code: Int) : FetchResult<Nothing>           // 4xx / 5xx
    data class NetworkError(val message: String) : FetchResult<Nothing>  // connect/timeout/IO
    data class TooLarge(val limit: Long) : FetchResult<Nothing>          // body over its byte budget
}

/** Pluggable HTTP layer so [SyncEngine] is testable with a fake (real impl = HttpUrlFetcher). */
interface HttpFetcher {
    /**
     * Conditional GET (§7.3). On 2xx the body — decompressed and capped at [maxBytes] — is streamed
     * into [consume]; exceeding the cap yields [FetchResult.TooLarge].
     */
    fun <T> fetch(
        url: String,
        etag: String?,
        lastModified: String?,
        maxBytes: Long,
        consume: (InputStream) -> T,
    ): FetchResult<T>
}

/** Outcome of a sync attempt, surfaced to the settings UI (PRD §5.1.3 button states). */
sealed interface SyncOutcome {
    /** [demoted] = browsable contacts over the 浏览集 cap, kept as lookup-only. */
    data class Success(
        val records: Int,
        val skipped: Int,
        val added: Int = 0,
        val removed: Int = 0,
        val demoted: Int = 0,
    ) : SyncOutcome
    data object UpToDate : SyncOutcome
    data class VersionTooOld(val got: Int) : SyncOutcome
    /** [partial] = a 分片同步 stopped after changing some shards (all rows intact; resync resumes). */
    data class Failed(val reason: String, val kind: Kind, val partial: Boolean = false) : SyncOutcome {
        enum class Kind {
            Network, Http4xx, Http5xx, Schema,
            Storage,     // local write failed / not enough free space
            TooLarge,    // a body exceeded its byte budget (wrong URL, gzip bomb, oversized shard)
            Integrity,   // a shard's sha256 didn't match the manifest (truncated / stale CDN copy)
        }
    }
}

/**
 * The sync proved [url] is where this tier's stored rows come from — fully (success / 304) or in
 * part (a 分片同步 that already wrote shards). Only then is the URL remembered: a typo'd URL that
 * 404s must not replace a working one.
 */
val SyncOutcome.confirmsUrl: Boolean
    get() = this is SyncOutcome.Success || this == SyncOutcome.UpToDate || (this is SyncOutcome.Failed && partial)

/**
 * Orchestrates one tier's sync (PRD §5.1.4 / §7). The root URL serves either
 *  - **v1** a single file → 整层替换 in one DB transaction (≤ [Payload.ROOT_MAX_BYTES]); or
 *  - **v2** a manifest of shards → only shards whose sha256 changed are fetched, each swapped in its
 *    own transaction ([PhoneDb.replaceShard]). Peak memory ≈ one shard regardless of the layer size;
 *    traffic / CPU scale with what changed; an interrupted sync resumes where it stopped (the done
 *    shards' sha are already stored, and the manifest validators are not trusted while partial).
 *
 * Kill-safety: [TierMeta.partial] is persisted *before* the first row write and cleared by the final
 * meta save, so a process killed in between restarts knowing its cached counts are stale
 * ([com.offcalls.data.currentMeta]) and refetches without validators. Validators are bound to the
 * URL they came from ([TierMeta.source]): a different URL is always fetched in full.
 *
 * 304 → up-to-date (bump lastSync only); version unsupported → reject; malformed → fail;
 * 5xx / network → retry once (1s backoff) then fail; 4xx → fail (no retry). A failure before any
 * write keeps the old phonebook fully intact.
 *
 * Pure orchestration over injected [HttpFetcher] + [PhoneDb] → unit-tested with fakes.
 * [sync] suspends: the backoff is a cancellable [delay] and cancellation is checked between shards,
 * so a cleared ViewModel stops the sync promptly (安卓开发规范 §3.4).
 */
class SyncEngine(
    private val fetcher: HttpFetcher,
    private val db: PhoneDb,
    private val clock: () -> Long = System::currentTimeMillis,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val retryBackoffMs: Long = 1_000L,
    /** Free bytes where the 号码库 lives (StatFs in production) — checked before a v2 write. */
    private val freeBytes: () -> Long = { Long.MAX_VALUE },
    private val maxBrowsable: Int = MAX_BROWSABLE,
    private val v1DiffMaxOld: Int = V1_DIFF_MAX_OLD,
) {
    /**
     * @param onWriteStart called once, when [url]'s data has passed validation (parse / sha256 /
     *   free space) and persisting begins — before the partial marker and the first row write; never
     *   on 304 or a failure before that point. The caller makes [url] the tier's retry source there
     *   and then, and keeps it even if the local write that follows fails: the source was proven
     *   good, only local storage wasn't (PRD §5.8.5).
     */
    suspend fun sync(
        tier: Tier,
        url: String,
        onWriteStart: () -> Unit = {},
        onProgress: (SyncProgress) -> Unit = {},
    ): SyncOutcome {
        val existing = try { db.meta(tier) } catch (t: Throwable) { return storageFailure(tier, "read meta", t) }
        val source = sourceOf(url)
        // A partial sync left mixed rows, or the validators belong to another URL → a 304 would be a lie.
        val trust = existing?.partial != true && existing?.source == source
        onProgress(SyncProgress(SyncPhase.Fetch))
        val root = fetchWithRetry(
            tier, url,
            etag = existing?.etag.takeIf { trust },
            lastModified = existing?.lastModified.takeIf { trust },
            maxBytes = Payload.ROOT_MAX_BYTES,
        ) { ContactJsonParser.parseRoot(it, tier) }

        return when (root) {
            is FetchResult.Ok -> when (val parsed = root.value) {
                is ContactJsonParser.RootResult.VersionMismatch -> {
                    OffLog.w(TAG, "sync $tier: schema_version=${parsed.got} → reject (keep old data)")
                    SyncOutcome.VersionTooOld(parsed.got)
                }
                is ContactJsonParser.RootResult.Malformed -> {
                    OffLog.w(TAG, "sync $tier: malformed (${parsed.reason}) → fail (keep old data)")
                    SyncOutcome.Failed(parsed.reason, SyncOutcome.Failed.Kind.Schema)
                }
                is ContactJsonParser.RootResult.V1Layer -> applyV1(tier, source, existing, root, parsed, onProgress, onWriteStart)
                is ContactJsonParser.RootResult.V2Manifest -> applyV2(tier, url, source, existing, root, parsed.shards, onProgress, onWriteStart)
            }
            FetchResult.NotModified -> {
                // Nothing changed this sync → 新增/删除 = 0.
                try {
                    db.saveMeta(tier, (existing ?: TierMeta()).copy(lastSyncEpochMs = clock(), added = 0, removed = 0))
                    OffLog.i(TAG, "sync $tier: 304 up-to-date")
                    SyncOutcome.UpToDate
                } catch (t: Throwable) {
                    storageFailure(tier, "304 save", t)
                }
            }
            else -> failureOf(tier, root)
        }
    }

    // ---- v1: single file, 整层替换 in one transaction ----

    private fun applyV1(
        tier: Tier,
        source: String,
        existing: TierMeta?,
        ok: FetchResult.Ok<*>,
        parsed: ContactJsonParser.RootResult.V1Layer,
        onProgress: (SyncProgress) -> Unit,
        onWriteStart: () -> Unit,
    ): SyncOutcome {
        onProgress(SyncProgress(SyncPhase.Write))
        var written = false
        return try {
            val capped = capBrowsable(parsed.contacts, maxBrowsable)
            // §5.7.2 diff over the full old layer. A v1 layer is small (≤ 8 MB), so its old id set is
            // too — unless the old layer was a huge v2 one, where we report the swap coarsely instead
            // of materializing 100 万 ids. The live count (a sum over the shard table — cheap), never
            // the cached one: after a kill mid-v2-sync the meta still says 0 while 几十万 rows landed.
            val oldCount = db.count(tier)
            val newIds = capped.rows.mapTo(HashSet()) { it.contact.id }
            val (added, removed) = if (oldCount <= v1DiffMaxOld) {
                val oldIds = db.shardShas(tier).keys.flatMapTo(HashSet()) { db.idsInShard(tier, it) }
                SyncStats.added(oldIds, newIds) to SyncStats.removed(oldIds, newIds)
            } else {
                newIds.size to oldCount
            }
            onWriteStart()
            markWriting(tier, existing)
            db.replaceAll(tier, capped.rows)
            written = true
            val meta = TierMeta(
                // This response's validators only: an old ETag kept past a header-less 200 would earn
                // a 304 for content we never saw.
                etag = ok.etag,
                lastModified = ok.lastModified,
                source = source,
                lastSyncEpochMs = clock(),
                added = added,
                removed = removed,
                count = capped.rows.size,
                browsableCount = capped.browsable,
            )
            db.saveMeta(tier, meta)
            OffLog.i(TAG, "sync $tier: v1 applied ${meta.count} (browsable ${meta.browsableCount}, demoted ${capped.demoted}, skipped ${parsed.skipped}, +$added/-$removed)")
            SyncOutcome.Success(meta.count, parsed.skipped, added, removed, capped.demoted)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            // replaceAll is one transaction → it either fully landed or rolled back. Landed but the
            // meta write failed → stay partial (fresh counts, next sync refetches); rolled back → the
            // old rows are intact, so put their meta back as it was.
            if (written) markPartial(tier, existing)
            else runCatching { db.saveMeta(tier, existing ?: TierMeta()) }
            storageFailure(tier, "v1 persist", t)
        }
    }

    // ---- v2: manifest + shards, incremental and resumable ----

    private suspend fun applyV2(
        tier: Tier,
        url: String,
        source: String,
        existing: TierMeta?,
        ok: FetchResult.Ok<*>,
        manifest: List<ShardRef>,
        onProgress: (SyncProgress) -> Unit,
        onWriteStart: () -> Unit,
    ): SyncOutcome {
        var touched = false   // a shard write/drop began → a failure from here on is partial
        try {
            val plan = ShardPlanner.plan(db.shardShas(tier), manifest)
            val total = plan.toFetch.size
            OffLog.i(TAG, "sync $tier: v2 plan fetch=$total drop=${plan.toDrop.size} unchanged=${plan.unchanged.size}")

            val needed = plan.toFetch.sumOf { it.count.toLong() } * BYTES_PER_CONTACT
            if (freeBytes() < needed) {
                OffLog.w(TAG, "sync $tier: not enough free space (need ~${needed / 1_048_576} MB) → fail before writing")
                return SyncOutcome.Failed("存储空间不足", SyncOutcome.Failed.Kind.Storage)
            }

            // 浏览集 cap across the layer: unchanged shards keep their browsable rows; changed shards
            // share what's left, in shard order (deterministic). This holds for the *committed* layer;
            // mid-sync, old shards not yet swapped may still carry browsable rows the new ones have
            // taken over, so the DB can briefly exceed the cap — the load-time limit in
            // TieredContactRepository is what bounds memory then.
            val keptBrowsable = db.shardBrowsableCounts(tier).filterKeys { it in plan.unchanged }.values.sum()
            var budget = (maxBrowsable - keptBrowsable).coerceAtLeast(0)
            var added = 0; var removed = 0; var skipped = 0; var demoted = 0

            plan.toFetch.forEachIndexed { done, ref ->
                coroutineContext.ensureActive()
                onProgress(SyncProgress(SyncPhase.Fetch, done, total))
                val shardUrl = ShardPlanner.resolveUrl(url, ref.path)
                    ?: return partial(tier, existing, touched, SyncOutcome.Failed("分片地址无效", SyncOutcome.Failed.Kind.Schema))

                val r = fetchWithRetry(tier, shardUrl, null, null, Payload.SHARD_MAX_BYTES) { body ->
                    val digest = DigestInputStream(body, Payload.sha256())
                    val res = ContactJsonParser.parseShard(digest, tier)
                    Payload.drain(digest)
                    res to Payload.hex(digest.messageDigest.digest())
                }
                if (r !is FetchResult.Ok) return partial(tier, existing, touched, failureOf(tier, r))
                val (res, sha) = r.value
                if (sha != ref.sha256) {
                    OffLog.w(TAG, "sync $tier: shard ${ref.id} sha mismatch → reject")
                    return partial(tier, existing, touched, SyncOutcome.Failed("分片 ${ref.id} 校验失败", SyncOutcome.Failed.Kind.Integrity))
                }
                if (res !is ContactJsonParser.ShardResult.Success) {
                    val reason = (res as ContactJsonParser.ShardResult.Malformed).reason
                    return partial(tier, existing, touched, SyncOutcome.Failed(reason, SyncOutcome.Failed.Kind.Schema))
                }

                onProgress(SyncProgress(SyncPhase.Write, done, total))
                val capped = capBrowsable(res.contacts, budget)
                budget -= capped.browsable
                val oldIds = db.idsInShard(tier, ref.id)
                val newIds = capped.rows.mapTo(HashSet()) { it.contact.id }
                added += SyncStats.added(oldIds, newIds)
                removed += SyncStats.removed(oldIds, newIds)
                skipped += res.skipped
                demoted += capped.demoted
                if (!touched) { onWriteStart(); markWriting(tier, existing); touched = true }
                db.replaceShard(tier, ref.id, ref.sha256, capped.rows)   // one transaction per shard
            }
            for (id in plan.toDrop) {
                removed += db.idsInShard(tier, id).size
                if (!touched) { onWriteStart(); markWriting(tier, existing); touched = true }
                db.dropShard(tier, id)
            }

            val meta = TierMeta(
                etag = ok.etag,
                lastModified = ok.lastModified,
                source = source,
                lastSyncEpochMs = clock(),
                added = added,
                removed = removed,
                count = db.count(tier),
                browsableCount = db.browsableCount(tier),
            )
            db.saveMeta(tier, meta)   // commit point: validators trusted again from here
            onProgress(SyncProgress(SyncPhase.Write, total, total))
            OffLog.i(TAG, "sync $tier: v2 applied $total shards, total ${meta.count} (browsable ${meta.browsableCount}, demoted $demoted, skipped $skipped, +$added/-$removed)")
            return SyncOutcome.Success(meta.count, skipped, added, removed, demoted)
        } catch (c: CancellationException) {
            if (touched) withContext(NonCancellable) { markPartial(tier, existing) }
            throw c
        } catch (t: Throwable) {
            if (touched) markPartial(tier, existing)
            return storageFailure(tier, "v2 persist", t, partial = touched)
        }
    }

    /** Fail a v2 sync; if shards were already changed, persist the partial state first. */
    private fun partial(tier: Tier, existing: TierMeta?, touched: Boolean, f: SyncOutcome.Failed): SyncOutcome.Failed {
        if (touched) markPartial(tier, existing)
        return f.copy(partial = touched)
    }

    /**
     * Persist "a write is starting" before the first row changes — the only record a hard kill leaves
     * (no catch / finally runs then). Counts stay the old ones until [markPartial] or the final save.
     */
    private fun markWriting(tier: Tier, existing: TierMeta?) =
        db.saveMeta(tier, (existing ?: TierMeta()).copy(partial = true))

    /** Best effort: record "mixed shards" + fresh counts so the card is honest and the next sync resumes. */
    private fun markPartial(tier: Tier, existing: TierMeta?) {
        runCatching {
            db.saveMeta(tier, (existing ?: TierMeta()).copy(
                partial = true, count = db.count(tier), browsableCount = db.browsableCount(tier),
            ))
        }.onFailure { OffLog.e(TAG, "sync $tier: could not record partial state (${Redact.error(it)})") }
    }

    // ---- helpers ----

    private data class Capped(val rows: List<DbContact>, val browsable: Int, val demoted: Int)

    /** Keep at most [budget] browsable rows (by name order); the rest stay lookup-only (§5.8.2). */
    private fun capBrowsable(rows: List<DbContact>, budget: Int): Capped {
        val browsable = rows.filter { it.browsable }
        if (browsable.size <= budget) return Capped(rows, browsable.size, 0)
        val keep = browsable.map { it.contact }.sortedWith(NameOrder.byContact).take(budget).mapTo(HashSet()) { it.id }
        val out = rows.map { if (it.browsable && it.contact.id !in keep) it.copy(browsable = false) else it }
        return Capped(out, keep.size, browsable.size - keep.size)
    }

    /** One GET with the §7.4 retry policy: 5xx / network → retry once after a cancellable backoff. */
    private suspend fun <T> fetchWithRetry(
        tier: Tier,
        url: String,
        etag: String?,
        lastModified: String?,
        maxBytes: Long,
        consume: (InputStream) -> T,
    ): FetchResult<T> {
        var attempt = 0
        while (true) {
            val r = fetcher.fetch(url, etag, lastModified, maxBytes, consume)
            val retryable = (r is FetchResult.HttpError && r.code in 500..599) || r is FetchResult.NetworkError
            if (!retryable || attempt > 0) return r
            attempt++
            OffLog.w(TAG, "sync $tier: ${describe(r)} → retry")
            sleeper(retryBackoffMs)
        }
    }

    private fun failureOf(tier: Tier, r: FetchResult<*>): SyncOutcome.Failed {
        OffLog.w(TAG, "sync $tier: ${describe(r)} → fail")
        return when (r) {
            is FetchResult.HttpError ->
                SyncOutcome.Failed("HTTP ${r.code}", if (r.code in 400..499) SyncOutcome.Failed.Kind.Http4xx else SyncOutcome.Failed.Kind.Http5xx)
            is FetchResult.NetworkError -> SyncOutcome.Failed(r.message, SyncOutcome.Failed.Kind.Network)
            is FetchResult.TooLarge -> SyncOutcome.Failed("数据超过 ${r.limit / 1_048_576} MB 上限", SyncOutcome.Failed.Kind.TooLarge)
            // A shard request carries no validators, so a 304 there is a server bug.
            FetchResult.NotModified -> SyncOutcome.Failed("unexpected 304", SyncOutcome.Failed.Kind.Schema)
            is FetchResult.Ok -> error("not a failure")
        }
    }

    private fun describe(r: FetchResult<*>): String = when (r) {
        is FetchResult.HttpError -> "HTTP ${r.code}"
        is FetchResult.NetworkError -> "network '${r.message}'"
        is FetchResult.TooLarge -> "body > ${r.limit} bytes"
        FetchResult.NotModified -> "304"
        is FetchResult.Ok -> "200"
    }

    /**
     * Any local read/write failure (disk full, DB error) → surface as Storage (§5.8.5). Type only
     * ([Redact.error]): the message's content isn't ours to vouch for (安卓开发规范 §8), and the
     * SQLite subclasses (SQLiteFullException, SQLiteDiskIOException…) already name the cause.
     */
    private fun storageFailure(tier: Tier, where: String, t: Throwable, partial: Boolean = false): SyncOutcome {
        OffLog.e(TAG, "sync $tier: local $where failed → keep ${if (partial) "partial (mixed shards)" else "old"} data (${Redact.error(t)})")
        return SyncOutcome.Failed("本地写入失败：${Redact.error(t)}", SyncOutcome.Failed.Kind.Storage, partial)
    }

    companion object {
        private const val TAG = "OffCalls/Sync"
        /** §5.8.2 浏览集 cap per tier: keeps the in-memory fuzzy scan (~5–20 ms/keystroke) and org tree smooth. */
        const val MAX_BROWSABLE = 20_000
        /** Free-space estimate per incoming contact: ~300 B on disk (rows + indexes) × 2 for WAL/journal. */
        const val BYTES_PER_CONTACT = 600L
        /** Above this many old rows, a v1 sync reports 新增/删除 coarsely instead of loading all old ids. */
        const val V1_DIFF_MAX_OLD = 200_000

        /** [TierMeta.source] of [url]: a digest, so the token a URL may carry isn't copied into the 号码库. */
        fun sourceOf(url: String): String = Payload.hex(Payload.sha256().digest(url.toByteArray()))
    }
}
