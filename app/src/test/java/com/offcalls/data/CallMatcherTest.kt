package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TDD spec for [CallMatcher] — PRD §5.2.2 query order + §5.2.4 多人命中.
 *   direct E.164 → industry E.164 → direct last7 → industry last7, hit-stop.
 *   Records sharing a name are one [Caller] (同名即同一人); ≥2 callers = "one of these".
 */
class CallMatcherTest {

    private fun c(id: String, name: String, org: String, vararg phones: String, tier: Tier) =
        IndexedContact.from(Contact(id, name, org, phones.toList()), tier)

    @Test
    fun `direct E164 exact match returns one caller`() {
        val direct = listOf(c("d1", "张三", "示例科技 / 技术中台", "138 0000 1111", tier = Tier.Direct))
        val m = CallMatcher.match("138 0000 1111", direct, emptyList())
        assertTrue(m is CallMatch.Hit)
        m as CallMatch.Hit
        assertEquals(listOf(Caller("张三", listOf("示例科技 / 技术中台"))), m.callers)
        assertEquals(Tier.Direct, m.tier)
    }

    @Test
    fun `industry E164 match when direct misses`() {
        val industry = listOf(c("i1", "陈六", "金融业 / 友商", "139 5555 0000", tier = Tier.Industry))
        val m = CallMatcher.match("139 5555 0000", emptyList(), industry)
        assertTrue(m is CallMatch.Hit)
        assertEquals(Tier.Industry, (m as CallMatch.Hit).tier)
    }

    @Test
    fun `cross-tier same number shows the direct tier only (hit-stop)`() {
        val direct = listOf(c("d1", "张三", "示例科技 / 技术中台", "138 0000 1111", tier = Tier.Direct))
        val industry = listOf(c("i1", "影子", "金融业 / 某", "138 0000 1111", tier = Tier.Industry))
        val m = CallMatcher.match("138 0000 1111", direct, industry)
        assertEquals("张三", (m as CallMatch.Hit).callers.single().name)
        assertEquals(Tier.Direct, m.tier)
    }

    @Test
    fun `last7 unique match via a number without a valid E164`() {
        val direct = listOf(c("d1", "张三", "示例科技 / 技术中台", "138 0000 1111", tier = Tier.Direct))
        // "0001111" has no valid E.164 → forces the last-7 path
        val m = CallMatcher.match("0001111", direct, emptyList())
        assertEquals("张三", (m as CallMatch.Hit).callers.single().name)
    }

    @Test
    fun `two last7 matches of different names give two callers sorted by name`() {
        val direct = listOf(
            c("d1", "王五", "示例科技 / 财务", "010 6000 1111", tier = Tier.Direct),   // last7 0001111
            c("d2", "张三", "示例科技 / 技术中台", "159 0000 1111", tier = Tier.Direct), // last7 0001111
        )
        // incoming +86 138 0000 1111: no exact E.164 hit, but last7 0001111 matches both
        val m = CallMatcher.match("138 0000 1111", direct, emptyList())
        m as CallMatch.Hit
        assertEquals(listOf("王五", "张三"), m.callers.map { it.name })   // 拼音 wáng < zhāng (Collator)
        assertEquals(Tier.Direct, m.tier)
    }

    @Test
    fun `unmatched number returns None`() {
        val direct = listOf(c("d1", "张三", "示例科技 / 技术中台", "138 0000 1111", tier = Tier.Direct))
        assertEquals(CallMatch.None, CallMatcher.match("159 9999 8888", direct, emptyList()))
    }

    @Test
    fun `blank or junk number returns None`() {
        assertEquals(CallMatch.None, CallMatcher.match("", emptyList(), emptyList()))
        assertEquals(CallMatch.None, CallMatcher.match("(unknown)", emptyList(), emptyList()))
    }

    // ---- 同名即同一人 (§5.2.4) ----

    @Test
    fun `same person in two organizations is one caller with both organizations`() {
        val direct = listOf(
            c("d1", "张三", "技术中台/后端组", "138 0000 1111", tier = Tier.Direct),
            c("d2", "张三", "党委办公室", "138 0000 1111", tier = Tier.Direct),
        )
        val m = CallMatcher.match("138 0000 1111", direct, emptyList()) as CallMatch.Hit
        assertEquals(listOf(Caller("张三", listOf("技术中台/后端组", "党委办公室"))), m.callers)
    }

    @Test
    fun `same name via last7 is one caller too`() {
        val direct = listOf(
            c("d1", "张三", "技术中台", "010 6000 1111", tier = Tier.Direct),   // last7 0001111
            c("d2", "张三", "工会", "159 0000 1111", tier = Tier.Direct),       // last7 0001111
        )
        val m = CallMatcher.match("138 0000 1111", direct, emptyList()) as CallMatch.Hit
        assertEquals(listOf(Caller("张三", listOf("技术中台", "工会"))), m.callers)
    }

    @Test
    fun `different names sharing a number stay separate callers`() {
        val direct = listOf(
            c("d1", "赵六", "综合办/档案室", "010 8888 1234", tier = Tier.Direct),
            c("d2", "王五", "综合办", "010 8888 1234", tier = Tier.Direct),
        )
        val m = CallMatcher.match("010 8888 1234", direct, emptyList()) as CallMatch.Hit
        assertEquals(
            listOf(Caller("王五", listOf("综合办")), Caller("赵六", listOf("综合办/档案室"))),
            m.callers,
        )
    }

    @Test
    fun `blank and repeated organizations are dropped`() {
        val direct = listOf(
            c("d1", "张三", "工会", "138 0000 1111", tier = Tier.Direct),
            c("d2", "张三", "", "138 0000 1111", tier = Tier.Direct),
            c("d3", "张三", "工会", "138 0000 1111", tier = Tier.Direct),
        )
        val m = CallMatcher.match("138 0000 1111", direct, emptyList()) as CallMatch.Hit
        assertEquals(listOf(Caller("张三", listOf("工会"))), m.callers)
    }

    @Test
    fun `a contact matched by two of its phones counts once`() {
        val direct = listOf(c("d1", "张三", "工会", "138 0000 1111", "+86 138 0000 1111", tier = Tier.Direct))
        val m = CallMatcher.match("138 0000 1111", direct, emptyList()) as CallMatch.Hit
        assertEquals(listOf(Caller("张三", listOf("工会"))), m.callers)
    }

    // ---- 号码库 source (§5.8.3) — browsable or not, matching priority is the same ----

    private fun dbSource(vararg tiers: Pair<Tier, List<Contact>>): MatchSource {
        val db = InMemoryPhoneDb()
        for ((tier, contacts) in tiers) db.seed(tier, *contacts.toTypedArray())
        return DbMatchSource(db)
    }

    @Test
    fun `a lookup-only contact is recognized on a call (DoD 5_8-3)`() {
        val src = dbSource(Tier.Direct to listOf(Contact("d1", "张三", "示例科技", listOf("138 0000 1111"), browsable = false)))
        val m = CallMatcher.match("138 0000 1111", src)
        assertEquals("张三", (m as CallMatch.Hit).callers.single().name)
        assertEquals(Tier.Direct, m.tier)
    }

    @Test
    fun `direct lookup-only beats industry browsable — priority unaffected (DoD 5_8-5)`() {
        val src = dbSource(
            Tier.Industry to listOf(Contact("i1", "影子", "金融业", listOf("138 0000 1111"), browsable = true)),
            Tier.Direct to listOf(Contact("d1", "张三", "示例科技", listOf("138 0000 1111"), browsable = false)),
        )
        val m = CallMatcher.match("138 0000 1111", src)
        assertEquals("张三", (m as CallMatch.Hit).callers.single().name)
        assertEquals(Tier.Direct, m.tier)
    }

    @Test
    fun `industry E164 outranks direct last7`() {
        val src = dbSource(
            Tier.Direct to listOf(Contact("d1", "张三", "示例科技", listOf("159 0000 1111"))),   // last7 0001111 only
            Tier.Industry to listOf(Contact("i1", "陈六", "金融业", listOf("138 0000 1111"))),   // exact E.164
        )
        val m = CallMatcher.match("138 0000 1111", src)
        assertEquals("陈六", (m as CallMatch.Hit).callers.single().name)
        assertEquals(Tier.Industry, m.tier)
    }

    @Test
    fun `browsable and lookup-only last7 candidates merge into one Hit`() {
        val src = dbSource(
            Tier.Direct to listOf(
                Contact("d1", "王五", "示例科技 / 财务", listOf("010 6000 1111"), browsable = true),
                Contact("d2", "张三", "示例科技 / 技术", listOf("159 0000 1111"), browsable = false),
            ),
        )
        val m = CallMatcher.match("138 0000 1111", src)
        m as CallMatch.Hit
        assertEquals(listOf("王五", "张三"), m.callers.map { it.name })
        assertEquals(Tier.Direct, m.tier)
    }
}
