package com.offcalls.data

/**
 * Read side of the phonebook. P1 shipped an in-memory implementation; production uses the
 * 号码库-backed [TieredContactRepository] behind this same interface (the search/match logic above it stays put).
 */
interface ContactRepository {
    /** True once at least one tier holds data (PRD §5.0.7 empty-state gate). */
    fun isReady(): Boolean

    /** Unified fuzzy search across both tiers (PRD §5.0.3–§5.0.6). */
    fun search(query: String): SearchResults

    /** Idle-state organization tree for a tier, or null if that tier is empty (§5.0.10). */
    fun orgTree(tier: Tier): OrgTree?

    /** Number of contacts in a tier (the whole 号码库 layer). */
    fun count(tier: Tier): Int

    /**
     * Contacts in a tier that are NOT in the 浏览集 (§5.8): only number-/name-prefix searchable.
     * 0 for the all-in-memory repository; > 0 drives the find-page capability hint (§5.8.4).
     */
    fun lookupOnlyCount(tier: Tier): Int = 0

    /** Identify an incoming/outgoing number (PRD §5.2.2) — drives the heads-up notification. */
    fun match(number: String): CallMatch
}
