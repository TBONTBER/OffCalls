package com.offcalls.data

import com.offcalls.util.OffLog

/**
 * In-memory phonebook (PRD §5.0.9 "内存即数据库" for V1 scale < 20k).
 *
 * Both tiers are indexed once at construction (libphonenumber runs here, not per query);
 * org trees are aggregated lazily and cached. Used by P1/P2 driven from [MockDirectory];
 * P3 will introduce a Room-backed sibling implementing the same [ContactRepository].
 */
class InMemoryContactRepository(
    direct: List<Contact>,
    industry: List<Contact>,
) : ContactRepository {

    private val directIdx: List<IndexedContact> = direct.map { IndexedContact.from(it, Tier.Direct) }
    private val industryIdx: List<IndexedContact> = industry.map { IndexedContact.from(it, Tier.Industry) }

    private val directTree: OrgTree? by lazy { OrgTreeBuilder.build(directIdx) }
    private val industryTree: OrgTree? by lazy { OrgTreeBuilder.build(industryIdx) }

    init {
        OffLog.i(TAG, "loaded: direct=${directIdx.size}, industry=${industryIdx.size}")
    }

    override fun isReady(): Boolean = directIdx.isNotEmpty() || industryIdx.isNotEmpty()

    override fun search(query: String): SearchResults =
        SearchEngine.search(query, directIdx, industryIdx)

    override fun orgTree(tier: Tier): OrgTree? = when (tier) {
        Tier.Direct -> directTree
        Tier.Industry -> industryTree
    }

    override fun count(tier: Tier): Int = when (tier) {
        Tier.Direct -> directIdx.size
        Tier.Industry -> industryIdx.size
    }

    override fun match(number: String): CallMatch =
        CallMatcher.match(number, directIdx, industryIdx)

    /** Exposed for the call-matching path (P2), which scans the same indexed lists. */
    internal fun indexed(tier: Tier): List<IndexedContact> = when (tier) {
        Tier.Direct -> directIdx
        Tier.Industry -> industryIdx
    }

    companion object {
        private const val TAG = "OffCalls/Repo"

        /** Seed from the bundled sample directory until P3 sync/persistence lands. */
        fun fromMock(): InMemoryContactRepository =
            InMemoryContactRepository(MockDirectory.directTier, MockDirectory.industryTier)
    }
}
