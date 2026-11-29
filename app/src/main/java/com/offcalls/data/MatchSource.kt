package com.offcalls.data

/**
 * What [CallMatcher] queries at each rung of the §5.2 ladder. In production that is the 号码库
 * ([DbMatchSource]) only — the call path never loads the 浏览集 into memory, so its cost doesn't
 * grow with the phonebook (§5.8.3). [IndexedMatchSource] serves the all-in-memory demo repository.
 */
interface MatchSource {
    /** Contacts in [tier] with a phone whose E.164 equals [e164] (§5.2 step 1/2). */
    fun byE164(tier: Tier, e164: String): List<Contact>

    /** Contacts in [tier] with a phone whose 末7位 equals [last7] (§5.2 step 3/4). */
    fun byLast7(tier: Tier, last7: String): List<Contact>
}

/** Scans precomputed in-memory indexes (libphonenumber already ran at ingest). */
class IndexedMatchSource(
    private val direct: List<IndexedContact>,
    private val industry: List<IndexedContact>,
) : MatchSource {
    override fun byE164(tier: Tier, e164: String): List<Contact> =
        pool(tier).filter { c -> c.phones.any { it.e164 == e164 } }.map { it.contact }

    override fun byLast7(tier: Tier, last7: String): List<Contact> =
        pool(tier).filter { c -> c.phones.any { it.last7 == last7 } }.map { it.contact }

    private fun pool(tier: Tier) = if (tier == Tier.Direct) direct else industry
}

/** 号码库: indexed point-lookups into the DB; never materializes the tier (§5.8.1). */
class DbMatchSource(private val db: PhoneDb) : MatchSource {
    override fun byE164(tier: Tier, e164: String): List<Contact> = db.byE164(tier, e164).map { it.contact }
    override fun byLast7(tier: Tier, last7: String): List<Contact> = db.byLast7(tier, last7).map { it.contact }
}
