package com.offcalls.data

import com.offcalls.util.OffLog

/** Per-tier slice of a search result (PRD §5.0.5/§5.0.6). */
data class TierResults(
    val tier: Tier,
    val total: Int,                       // matched count BEFORE the cap
    val shown: List<IndexedContact>,      // capped to N, sorted by name
    /** The 号码库 had more name-prefix hits than it returned → [total] is only a lower bound. */
    val atLeast: Boolean = false,
) {
    val truncated: Boolean get() = atLeast || total > shown.size
}

data class SearchResults(
    val direct: TierResults,
    val industry: TierResults,
) {
    val isEmpty: Boolean get() = direct.total == 0 && industry.total == 0
}

/**
 * Unified fuzzy search (PRD §5.0.3–§5.0.6):
 *   - query split on whitespace → tokens; AND semantics (every token must match some field)
 *   - per token, match against name / organization (substring, case-insensitive) OR phone
 *     digits (substring of the digit string, so "138" and "8613800001111" both hit)
 *   - results split by tier, direct first; each tier sorted by name then hard-capped at [CAP]
 *
 * The 浏览集 is matched here by full token-AND fuzzy. The 号码库 (§5.8.4) can only do
 * number-reverse / name-prefix lookups, so its already-matched contacts are passed in via
 * [dbDirect]/[dbIndustry] and merged (union by id) rather than re-filtered — keeping one
 * place for the cross-tier dedup, sort, and cap. Pure + deterministic → unit-tested on the JVM.
 */
object SearchEngine {

    private const val TAG = "OffCalls/Search"
    const val CAP = 100

    fun search(
        query: String,
        direct: List<IndexedContact>,
        industry: List<IndexedContact>,
        cap: Int = CAP,
        dbDirect: List<IndexedContact> = emptyList(),
        dbIndustry: List<IndexedContact> = emptyList(),
        /** Tiers whose 号码库 lookup hit its row limit (more rows exist than [dbDirect]/[dbIndustry] hold). */
        dbOverflow: Set<Tier> = emptySet(),
    ): SearchResults {
        val rawTokens = query.trim().split(WHITESPACE).filter { it.isNotEmpty() }
        if (rawTokens.isEmpty()) {
            return SearchResults(
                TierResults(Tier.Direct, 0, emptyList()),
                TierResults(Tier.Industry, 0, emptyList()),
            )
        }
        val tokens = rawTokens.map { Token(it.lowercase(), PhoneNormalizer.digitsOnly(it)) }

        // 浏览集 = token-AND fuzzy; 号码库 = pre-matched (number / name-prefix). Union by id, 浏览集 first.
        val directMatched = (direct.filter { c -> tokens.all { it.matches(c) } } + dbDirect)
            .distinctBy { it.contact.id }
        // PRD §5.0.4: cross-tier dedup by id — a contact present in both tiers shows once (直属 wins).
        val directIds = directMatched.mapTo(HashSet()) { it.contact.id }
        val industryMatched = (industry.filter { c -> tokens.all { it.matches(c) } } + dbIndustry)
            .filter { it.contact.id !in directIds }
            .distinctBy { it.contact.id }

        val directRes = finalize(Tier.Direct, directMatched, cap, Tier.Direct in dbOverflow)
        val industryRes = finalize(Tier.Industry, industryMatched, cap, Tier.Industry in dbOverflow)

        // §6.5: log shape/counts only, never the raw query (it may be a phone number / name).
        OffLog.d(
            TAG,
            "search (${tokens.size} tokens) → direct ${directRes.shown.size}/${directRes.total}, " +
                "industry ${industryRes.shown.size}/${industryRes.total}",
        )
        return SearchResults(directRes, industryRes)
    }

    private fun finalize(tier: Tier, matched: List<IndexedContact>, cap: Int, atLeast: Boolean): TierResults {
        val sorted = matched.sortedWith(NameOrder.byIndexed)   // §5.0.4: 同层 name 升序（中文 Collator）
        val shown = if (sorted.size > cap) sorted.take(cap) else sorted
        return TierResults(tier, sorted.size, shown, atLeast)
    }

    /** A query token in both its text form (name/org) and digit form (phone). */
    private data class Token(val text: String, val digits: String) {
        fun matches(c: IndexedContact): Boolean {
            if (c.nameLower.contains(text)) return true
            if (c.orgLower.contains(text)) return true
            if (digits.isNotEmpty() && c.phoneDigits.any { it.contains(digits) }) return true
            return false
        }
    }

    private val WHITESPACE = Regex("\\s+")
}
