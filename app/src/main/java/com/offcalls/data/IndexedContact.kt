package com.offcalls.data

/**
 * A [Contact] with search/matching indexes precomputed once at ingest (PRD §5.2.1).
 * Building this is the only place that touches libphonenumber per phone, so query-time
 * matching stays allocation-light.
 *
 * @property nameLower / orgLower  lower-cased fields for case-insensitive substring search
 * @property phones                normalized phone keys (E.164 + last7 + digits)
 * @property phoneDigits           every digit string to scan for number substring search
 *                                 (raw national digits + E.164 digits), deduped
 */
data class IndexedContact(
    val contact: Contact,
    val tier: Tier,
    val nameLower: String,
    val orgLower: String,
    val phones: List<NormalizedPhone>,
    val phoneDigits: List<String>,
) {
    companion object {
        fun from(contact: Contact, tier: Tier = Tier.Direct): IndexedContact =
            from(contact, tier, contact.phones.map { PhoneNormalizer.normalize(it) })

        /** From a 号码库 row: its keys were normalized at sync time, so no libphonenumber here. */
        fun from(row: DbContact, tier: Tier): IndexedContact = from(row.contact, tier, row.phones)

        private fun from(contact: Contact, tier: Tier, normalized: List<NormalizedPhone>): IndexedContact {
            val digits = normalized
                .flatMap { listOfNotNull(it.digits.ifEmpty { null }, it.e164?.let(PhoneNormalizer::digitsOnly)) }
                .distinct()
            return IndexedContact(
                contact   = contact,
                tier      = tier,
                nameLower = contact.name.lowercase(),
                orgLower  = contact.organization.lowercase(),
                phones    = normalized,
                phoneDigits = digits,
            )
        }
    }
}
