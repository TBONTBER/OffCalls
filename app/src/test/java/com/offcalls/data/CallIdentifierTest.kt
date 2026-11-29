package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Spec for [CallIdentifier] — the call path's only data access (PRD §5.2 / §5.8.3): gated by a
 * cheap "has a phonebook" flag, straight to the 号码库, and never throwing into the service.
 */
class CallIdentifierTest {

    private val zhang = Contact("d1", "张三", "示例科技", listOf("138 0000 1111"))

    @Test
    fun `no phonebook — skips without touching the DB`() {
        var opened = 0
        val id = CallIdentifier(hasPhonebook = { false }) { opened++; error("DB must not be opened") }
        assertEquals(CallMatch.None, id.identify("138 0000 1111"))
        assertEquals(0, opened)
    }

    @Test
    fun `with a phonebook — matches straight against the 号码库`() {
        val db = InMemoryPhoneDb().seed(Tier.Direct, zhang)
        val m = CallIdentifier(hasPhonebook = { true }) { DbMatchSource(db) }.identify("138 0000 1111")
        assertEquals("张三", (m as CallMatch.Hit).callers.single().name)
    }

    @Test
    fun `a stale flag over an empty 号码库 is harmless`() {
        val m = CallIdentifier(hasPhonebook = { true }) { DbMatchSource(InMemoryPhoneDb()) }.identify("138 0000 1111")
        assertEquals(CallMatch.None, m)
    }

    @Test
    fun `a DB error during lookup yields no match instead of crashing`() {
        val broken = object : MatchSource {
            override fun byE164(tier: Tier, e164: String): List<Contact> = throw IllegalStateException("disk I/O error")
            override fun byLast7(tier: Tier, last7: String): List<Contact> = throw IllegalStateException("disk I/O error")
        }
        assertEquals(CallMatch.None, CallIdentifier(hasPhonebook = { true }) { broken }.identify("138 0000 1111"))
    }

    @Test
    fun `a DB that fails to open yields no match instead of crashing`() {
        val id = CallIdentifier(hasPhonebook = { true }) { throw IllegalStateException("cannot open") }
        assertEquals(CallMatch.None, id.identify("138 0000 1111"))
    }
}
