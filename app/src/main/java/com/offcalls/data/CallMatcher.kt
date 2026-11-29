package com.offcalls.data

import com.offcalls.util.OffLog
import com.offcalls.util.Redact

/**
 * One person a number resolves to (PRD §5.2.4 同名即同一人): the phonebook keeps one record per
 * organization, so a person in two organizations is two records sharing a name — merged here, with
 * [organizations] in record order, blank and repeated ones dropped.
 */
data class Caller(val name: String, val organizations: List<String>)

/** Result of matching an incoming/outgoing number against the phonebook (PRD §5.2). */
sealed interface CallMatch {
    data object None : CallMatch
    /** ≥ 1 [callers], sorted by name: one = identified, several = "one of these" (§5.2.4). */
    data class Hit(val callers: List<Caller>, val tier: Tier) : CallMatch
}

/**
 * Inbound/outbound caller identification (PRD §5.2.2), distinct from the find-page search:
 *
 *   1. 直属层 E.164 exact   → hit ⇒ return
 *   2. 行业层 E.164 exact   → hit ⇒ return
 *   3. 直属层 末7位          → hit ⇒ return
 *   4. 行业层 末7位          → hit ⇒ return
 *   5. none                 → [CallMatch.None]
 *
 * Hit-stop: the first tier+method that matches wins, so a cross-tier number collision shows
 * only the 直属层 identity. Each rung is queried through a [MatchSource] — in production the 号码库
 * ([DbMatchSource]), which holds browsable and lookup-only contacts alike, so 浏览集 membership never
 * changes a call result (§5.8.3 / DoD-5.8-5). Pure + deterministic → unit-tested.
 */
object CallMatcher {

    private const val TAG = "OffCalls/CallMatch"

    fun match(numberRaw: String, source: MatchSource): CallMatch {
        val n = PhoneNormalizer.normalize(numberRaw)

        if (n.e164 != null) {
            resolve(source.byE164(Tier.Direct, n.e164), Tier.Direct)?.let { return it.logged(numberRaw, "direct.e164") }
            resolve(source.byE164(Tier.Industry, n.e164), Tier.Industry)?.let { return it.logged(numberRaw, "industry.e164") }
        }
        if (n.last7 != null) {
            resolve(source.byLast7(Tier.Direct, n.last7), Tier.Direct)?.let { return it.logged(numberRaw, "direct.last7") }
            resolve(source.byLast7(Tier.Industry, n.last7), Tier.Industry)?.let { return it.logged(numberRaw, "industry.last7") }
        }
        // Phonebook-external: log no number / e164 / last7 (PRD §4.5).
        OffLog.d(TAG, "match → None")
        return CallMatch.None
    }

    /** In-memory convenience (used by [InMemoryContactRepository] + tests). */
    fun match(numberRaw: String, direct: List<IndexedContact>, industry: List<IndexedContact>): CallMatch =
        match(numberRaw, IndexedMatchSource(direct, industry))

    private fun resolve(hits: List<Contact>, tier: Tier): CallMatch? {
        if (hits.isEmpty()) return null
        // §5.8.3: a contact matched by two of its phones counts once; §5.2.4: records sharing a
        // name are one person. Callers 按 name 升序（中文 Collator）; 第0位 leads the title.
        val callers = hits.distinctBy { it.id }
            .groupBy { it.name }
            .map { (name, records) -> Caller(name, records.map { it.organization }.filter { it.isNotBlank() }.distinct()) }
            .sortedWith(compareBy(NameOrder.byString) { it.name })
        return CallMatch.Hit(callers, tier)
    }

    private fun CallMatch.logged(number: String, via: String): CallMatch {
        // Matched ⇒ in-phonebook; mask the number tail (PRD §6.5); log count/tier, never the name (安卓开发规范 §8).
        if (this is CallMatch.Hit) OffLog.d(TAG, "match ${Redact.phone(number)} via $via → Hit(${callers.size}人, $tier)")
        return this
    }
}
