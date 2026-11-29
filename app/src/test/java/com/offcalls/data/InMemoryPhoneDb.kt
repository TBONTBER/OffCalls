package com.offcalls.data

/**
 * Pure in-memory [PhoneDb] for JVM unit tests — the same contract as the production
 * `data.db.RoomPhoneDb`, minus SQLite. Lets CallMatcher / TieredContactRepository / SyncEngine be
 * tested without an Android/Room runtime.
 *
 * Lookups mirror the DAO: `byE164`/`byLast7` are exact-key point-lookups; `byNamePrefix` is an
 * ASCII-case-insensitive prefix match ordered by name then capped at `limit`. Rows are grouped by
 * (tier, shard) exactly like the `contact.shard` column, so shard swaps behave the same.
 */
class InMemoryPhoneDb : PhoneDb {

    private data class Shard(val sha: String, val rows: List<DbContact>)

    private val shards = HashMap<Tier, MutableMap<Int, Shard>>()
    private val metas = HashMap<Tier, TierMeta>()

    /** Test hook: throw from any write, to exercise storage-failure paths. */
    var failWrites: (() -> Throwable)? = null
    /** Test hook: runs right after each committed row write (shard swap / drop / 整层替换). */
    var afterRowWrite: ((InMemoryPhoneDb) -> Unit)? = null
    /** Test hook: count of [replaceShard] calls (shards actually rewritten). */
    var shardWrites = 0
        private set

    override fun byE164(tier: Tier, e164: String) = rows(tier).filter { e164 in it.e164Keys }
    override fun byLast7(tier: Tier, last7: String) = rows(tier).filter { last7 in it.last7Keys }

    override fun byNamePrefix(tier: Tier, prefix: String, limit: Int): List<DbContact> {
        if (prefix.isBlank() || limit <= 0) return emptyList()
        return rows(tier)
            .filter { it.contact.name.startsWith(prefix, ignoreCase = true) }
            .sortedBy { it.contact.name.lowercase() }
            .take(limit)
    }

    override fun loadBrowsable(tier: Tier, limit: Int) = rows(tier).filter { it.browsable }.take(limit)

    override fun shardShas(tier: Tier) = tierShards(tier).mapValues { it.value.sha }
    override fun shardBrowsableCounts(tier: Tier) = tierShards(tier).mapValues { s -> s.value.rows.count { it.browsable } }
    override fun idsInShard(tier: Tier, shard: Int) = tierShards(tier)[shard]?.rows.orEmpty().mapTo(HashSet()) { it.contact.id }

    override fun replaceShard(tier: Tier, shard: Int, sha256: String, contacts: List<DbContact>) {
        failWrites?.let { throw it() }
        shardWrites++
        tierShards(tier)[shard] = Shard(sha256, contacts.toList())
        afterRowWrite?.invoke(this)
    }

    override fun dropShard(tier: Tier, shard: Int) {
        failWrites?.let { throw it() }
        tierShards(tier).remove(shard)
        afterRowWrite?.invoke(this)
    }

    override fun replaceAll(tier: Tier, contacts: List<DbContact>) {
        failWrites?.let { throw it() }
        shards[tier] = mutableMapOf(PhoneDb.V1_SHARD to Shard("v1", contacts.toList()))
        afterRowWrite?.invoke(this)
    }

    override fun count(tier: Tier) = rows(tier).size
    override fun browsableCount(tier: Tier) = rows(tier).count { it.browsable }

    override fun meta(tier: Tier) = metas[tier]
    override fun saveMeta(tier: Tier, meta: TierMeta) {
        failWrites?.let { throw it() }
        metas[tier] = meta
    }

    override fun clear(tier: Tier) {
        shards.remove(tier)
        metas.remove(tier)
    }

    /** What a process killed right now leaves on disk: a copy of every committed row and meta. */
    fun snapshot(): InMemoryPhoneDb = InMemoryPhoneDb().also { c ->
        shards.forEach { (t, m) -> c.shards[t] = m.toMutableMap() }
        c.metas.putAll(metas)
    }

    /** Convenience seed: store [contacts] as a v1 layer with browsable resolved by tier. */
    fun seed(tier: Tier, vararg contacts: Contact): InMemoryPhoneDb = apply {
        replaceAll(tier, contacts.map { DbContact.of(it, tier) })
    }

    private fun tierShards(tier: Tier) = shards.getOrPut(tier) { mutableMapOf() }
    private fun rows(tier: Tier): List<DbContact> = shards[tier].orEmpty().toSortedMap().values.flatMap { it.rows }
}
