package com.offcalls.data

import com.offcalls.data.sync.SyncEngine
import com.offcalls.util.OffLog

/**
 * Production [ContactRepository] over the 号码库 (PRD §5.8). Construction does **no** I/O and no
 * libphonenumber — it's cheap enough to build on every sync / app start:
 *
 *  - [match]   — §5.2 ladder over [DbMatchSource] only: 2–4 B-tree page reads per rung, whatever
 *                the phonebook size. The 浏览集 is never loaded for a call (§5.8.3).
 *  - [search]  — 浏览集 token-AND fuzzy ∪ 号码库 number/name-prefix, merged into one list (§5.8.4).
 *                The 浏览集 is loaded from the DB on the first search / org tree (lazy), with keys
 *                read back from the DB rather than recomputed.
 *  - [orgTree] — 浏览集 only (a capped subset → the tree stays small enough to browse).
 *  - [count]   — from [counts] (cached in [TierMeta]) so nothing `COUNT(*)`s a 100-万-row table.
 *
 * Threading: [search]/[orgTree]/[match] touch the DB → callers run them off the main thread
 * (search VM on Default, screening service on IO), as before.
 */
class TieredContactRepository(
    private val db: PhoneDb,
    private val counts: Map<Tier, TierCounts>,
    /** §5.8.2 浏览集 cap, enforced here at load time so it holds even over a half-synced layer. */
    private val maxBrowsable: Int = SyncEngine.MAX_BROWSABLE,
) : ContactRepository {

    /** Total rows + 浏览集 rows of one tier. */
    data class TierCounts(val total: Int, val browsable: Int)

    /** Convenience ctor (tests / cheap stores): derive counts straight from [db]. */
    constructor(db: PhoneDb, maxBrowsable: Int = SyncEngine.MAX_BROWSABLE) : this(
        db, Tier.entries.associateWith { TierCounts(db.count(it), db.browsableCount(it)) }, maxBrowsable,
    )

    private val matchSource = DbMatchSource(db)

    private val browsable: Map<Tier, List<IndexedContact>> by lazy {
        Tier.entries.associateWith { tier ->
            if (browsableCount(tier) == 0) emptyList()
            else db.loadBrowsable(tier, maxBrowsable).map { IndexedContact.from(it, tier) }
        }.also { m -> OffLog.i(TAG, "浏览集 loaded: direct=${m[Tier.Direct]?.size}, industry=${m[Tier.Industry]?.size}") }
    }

    private val directTree: OrgTree? by lazy { OrgTreeBuilder.build(browsable.getValue(Tier.Direct)) }
    private val industryTree: OrgTree? by lazy { OrgTreeBuilder.build(browsable.getValue(Tier.Industry)) }

    override fun isReady(): Boolean = count(Tier.Direct) > 0 || count(Tier.Industry) > 0

    override fun search(query: String): SearchResults {
        val direct = dbSearch(Tier.Direct, query)
        val industry = dbSearch(Tier.Industry, query)
        return SearchEngine.search(
            query, browsable.getValue(Tier.Direct), browsable.getValue(Tier.Industry),
            dbDirect = direct.rows,
            dbIndustry = industry.rows,
            dbOverflow = setOfNotNull(Tier.Direct.takeIf { direct.overflow }, Tier.Industry.takeIf { industry.overflow }),
        )
    }

    /** [overflow] = the name-prefix range had more rows than [SearchEngine.CAP]. */
    private class DbHits(val rows: List<IndexedContact>, val overflow: Boolean)

    override fun orgTree(tier: Tier): OrgTree? = when (tier) {
        Tier.Direct -> directTree
        Tier.Industry -> industryTree
    }

    override fun count(tier: Tier): Int = counts[tier]?.total ?: 0

    override fun lookupOnlyCount(tier: Tier): Int = count(tier) - browsableCount(tier)

    override fun match(number: String): CallMatch = CallMatcher.match(number, matchSource)

    /**
     * §5.8.4 号码库 find: number reverse-lookup (E.164 / 末7位) + name-prefix only — never arbitrary
     * substring or org match (DoD-5.8-4). Skipped when the whole tier is browsable (the fuzzy pass
     * already covers it). The whole trimmed query is both the number candidate and the name prefix,
     * so a multi-token / org-substring query yields nothing here.
     *
     * The name-prefix range is read one row past [SearchEngine.CAP]: getting that extra row means the
     * list is cut, so the section says "请细化" instead of passing a partial count off as complete.
     * The DB picks those rows in its own (code-point) order, not the 拼音 order the list is shown in —
     * another reason the cut must be visible.
     */
    private fun dbSearch(tier: Tier, query: String): DbHits {
        if (lookupOnlyCount(tier) <= 0) return DbHits(emptyList(), false)
        val q = query.trim()
        if (q.isEmpty()) return DbHits(emptyList(), false)
        val byId = LinkedHashMap<String, DbContact>()
        val n = PhoneNormalizer.normalize(q)
        if (n.e164 != null) db.byE164(tier, n.e164).forEach { byId.putIfAbsent(it.contact.id, it) }
        if (n.last7 != null) db.byLast7(tier, n.last7).forEach { byId.putIfAbsent(it.contact.id, it) }
        val byName = db.byNamePrefix(tier, q, SearchEngine.CAP + 1)
        byName.forEach { byId.putIfAbsent(it.contact.id, it) }
        return DbHits(byId.values.map { IndexedContact.from(it, tier) }, overflow = byName.size > SearchEngine.CAP)
    }

    /** Rows past the cap aren't loaded → they count as lookup-only (still found by number / prefix). */
    private fun browsableCount(tier: Tier): Int = minOf(counts[tier]?.browsable ?: 0, maxBrowsable)

    companion object {
        private const val TAG = "OffCalls/Repo"
    }
}
