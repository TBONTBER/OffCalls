package com.offcalls.data

/**
 * A 号码库 row: the contact plus its phones' matching keys, normalized **once** at parse time
 * (PRD §5.2.1) and persisted alongside it. Nothing downstream (DB write, 浏览集 load, search) ever
 * runs libphonenumber on a stored phone again.
 *
 * @property phones     one [NormalizedPhone] per usable phone, same order as [Contact.phones]
 * @property browsable  resolved 浏览集 membership (§5.8.2) — already capped by the sync engine
 */
data class DbContact(
    val contact: Contact,
    val phones: List<NormalizedPhone>,
    val browsable: Boolean,
) {
    val e164Keys: List<String> get() = phones.mapNotNull { it.e164 }.distinct()
    val last7Keys: List<String> get() = phones.mapNotNull { it.last7 }.distinct()

    companion object {
        /** Normalize [contact]'s phones (the one libphonenumber pass) — seed data / tests. */
        fun of(contact: Contact, tier: Tier): DbContact =
            DbContact(contact, contact.phones.map { PhoneNormalizer.normalize(it) }, contact.resolvedBrowsable(tier))
    }
}

/**
 * Per-tier sync metadata (PRD §5.7.2 / §7.3), persisted in the 号码库 next to the rows it describes.
 * The tier's URL is *configuration*, not data, so it lives in prefs ([AppData.url]) and survives the
 * 号码库 being lost. [count]/[browsableCount] are cached here so the settings card and the repository
 * never `COUNT(*)` a 100-万-row table to render.
 *
 * @property source   [com.offcalls.data.sync.SyncEngine.sourceOf] the URL the rows + validators came
 *                    from. Validators are only sent back to that same source: another URL never gets
 *                    a 304 against this layer's ETag / Last-Modified.
 * @property partial  a sync began writing rows but didn't commit: a v2 分片同步 stopped midway (some
 *                    shards new, the rest old — every row intact), or the process died between a write
 *                    and the final meta save. Set *before* the first row write, so it survives a kill.
 *                    While set, the validators are NOT trusted for a 304 and [count]/[browsableCount]
 *                    may be stale — read through [currentMeta].
 */
data class TierMeta(
    val etag: String? = null,
    val lastModified: String? = null,
    val lastSyncEpochMs: Long? = null,
    val added: Int = 0,
    val removed: Int = 0,
    val count: Int = 0,
    val browsableCount: Int = 0,
    val partial: Boolean = false,
    val source: String? = null,
)

/**
 * [PhoneDb.meta] with live counts while [TierMeta.partial]: after a kill mid-sync the cached counts
 * predate the rows that did land (a first sync would read 0 and switch 来电识别 off). The counts are
 * sums over the per-shard table (a few rows), so this stays cheap at 100 万 contacts.
 */
fun PhoneDb.currentMeta(tier: Tier): TierMeta? = meta(tier)?.let { m ->
    if (m.partial) m.copy(count = count(tier), browsableCount = browsableCount(tier)) else m
}

/**
 * The 号码库 (PRD §5.8): the single durable, indexed store holding **every** contact of a tier.
 * It is never loaded whole — the call path is pure point-lookup (E.164 / 末7位, 2–4 B-tree pages),
 * and only the capped 浏览集 subset is ever materialized, on demand, for the find page.
 *
 * Writes are shard-granular (v2 清单+分片): [replaceShard] swaps one shard in one transaction and
 * records its sha256, which is what makes an interrupted sync resumable. v1 single-file payloads
 * use [replaceAll], stored as the pseudo-shard [V1_SHARD].
 *
 * Production impl = `data.db.RoomPhoneDb`; tests use `InMemoryPhoneDb`.
 */
interface PhoneDb {
    // ---- lookups (call path + find page) ----
    fun byE164(tier: Tier, e164: String): List<DbContact>
    fun byLast7(tier: Tier, last7: String): List<DbContact>
    /** Name starts with [prefix] (ASCII case-insensitive), ordered by name, capped at [limit]. */
    fun byNamePrefix(tier: Tier, prefix: String, limit: Int): List<DbContact>
    /**
     * The 浏览集 rows of [tier], keys included (no libphonenumber needed to index them) — at most
     * [limit], in storage order. The limit is what bounds memory: mid-sync the DB may briefly hold
     * more browsable rows than the cap (see [com.offcalls.data.sync.SyncEngine]).
     */
    fun loadBrowsable(tier: Tier, limit: Int = Int.MAX_VALUE): List<DbContact>

    // ---- sync ----
    /** shardId → sha256 of every shard currently stored for [tier]. */
    fun shardShas(tier: Tier): Map<Int, String>
    /** shardId → number of browsable rows in that shard (for the 浏览集 cap budget). */
    fun shardBrowsableCounts(tier: Tier): Map<Int, Int>
    fun idsInShard(tier: Tier, shard: Int): Set<String>
    /** Atomically swap one shard's rows and record its [sha256]. */
    fun replaceShard(tier: Tier, shard: Int, sha256: String, contacts: List<DbContact>)
    fun dropShard(tier: Tier, shard: Int)
    /** v1 整层替换: drop every shard of [tier], store [contacts] as [V1_SHARD] — one transaction. */
    fun replaceAll(tier: Tier, contacts: List<DbContact>)
    /** Rows / 浏览集 rows stored for [tier] — summed per shard, committed with each shard swap. */
    fun count(tier: Tier): Int
    fun browsableCount(tier: Tier): Int

    // ---- meta ----
    fun meta(tier: Tier): TierMeta?
    fun saveMeta(tier: Tier, meta: TierMeta)

    /** "清空本层" (§5.1.6): rows, shards and meta. */
    fun clear(tier: Tier)

    companion object {
        /** Pseudo-shard id holding a v1 single-file layer (real v2 shard ids are ≥ 0). */
        const val V1_SHARD = -1
    }
}

/** An empty 号码库 — the default before [AppData] is ready, and for tests that need no data. */
object EmptyPhoneDb : PhoneDb {
    override fun byE164(tier: Tier, e164: String) = emptyList<DbContact>()
    override fun byLast7(tier: Tier, last7: String) = emptyList<DbContact>()
    override fun byNamePrefix(tier: Tier, prefix: String, limit: Int) = emptyList<DbContact>()
    override fun loadBrowsable(tier: Tier, limit: Int) = emptyList<DbContact>()
    override fun shardShas(tier: Tier) = emptyMap<Int, String>()
    override fun shardBrowsableCounts(tier: Tier) = emptyMap<Int, Int>()
    override fun idsInShard(tier: Tier, shard: Int) = emptySet<String>()
    override fun replaceShard(tier: Tier, shard: Int, sha256: String, contacts: List<DbContact>) {}
    override fun dropShard(tier: Tier, shard: Int) {}
    override fun replaceAll(tier: Tier, contacts: List<DbContact>) {}
    override fun count(tier: Tier) = 0
    override fun browsableCount(tier: Tier) = 0
    override fun meta(tier: Tier): TierMeta? = null
    override fun saveMeta(tier: Tier, meta: TierMeta) {}
    override fun clear(tier: Tier) {}
}
