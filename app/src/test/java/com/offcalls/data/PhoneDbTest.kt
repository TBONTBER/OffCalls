package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contract spec for [PhoneDb] (PRD §5.8.2/§5.8.4), exercised through [InMemoryPhoneDb]. The
 * production `RoomPhoneDb` must satisfy the same behavior: exact key point-lookups + name-prefix,
 * shard-granular and full-layer replace, tier isolation. No arbitrary substring / org browse.
 */
class PhoneDbTest {

    private fun db(vararg contacts: Contact) = InMemoryPhoneDb().seed(Tier.Industry, *contacts)

    private val zhang = Contact("z", "张三", "金融业 / 工行", listOf("138 0000 1111"))
    private val li = Contact("l", "李四", "金融业 / 建行", listOf("+86 139 0000 2222"))

    @Test
    fun `byE164 returns the exact-key contact only`() {
        val db = db(zhang, li)
        assertEquals(listOf("张三"), db.byE164(Tier.Industry, "+8613800001111").map { it.contact.name })
        assertTrue(db.byE164(Tier.Industry, "+8613800009999").isEmpty())
    }

    @Test
    fun `byLast7 returns all contacts sharing the tail`() {
        val a = Contact("a", "甲", "金融业", listOf("010-1234567"))
        val b = Contact("b", "乙", "金融业", listOf("+86 21 1234567"))   // same 末7位 1234567
        assertEquals(setOf("甲", "乙"), db(a, b).byLast7(Tier.Industry, "1234567").map { it.contact.name }.toSet())
    }

    @Test
    fun `byNamePrefix is a case-insensitive prefix capped at limit`() {
        val db = db(
            Contact("1", "Anna", "金融业", listOf("138 0000 0001")),
            Contact("2", "andrew", "金融业", listOf("138 0000 0002")),
            Contact("3", "Bob", "金融业", listOf("138 0000 0003")),
        )
        assertEquals(listOf("andrew", "Anna"), db.byNamePrefix(Tier.Industry, "an", 10).map { it.contact.name })
        assertEquals(1, db.byNamePrefix(Tier.Industry, "an", 1).size)
        assertTrue(db.byNamePrefix(Tier.Industry, "z", 10).isEmpty())
    }

    @Test
    fun `rows carry their normalized keys`() {
        val row = db(zhang).byE164(Tier.Industry, "+8613800001111").single()
        assertEquals(listOf("0001111"), row.last7Keys)
        assertEquals("13800001111", row.phones.single().digits)
    }

    @Test
    fun `replaceAll is a full-layer swap stored as the v1 pseudo-shard`() {
        val db = db(zhang, li)
        db.replaceAll(Tier.Industry, listOf(DbContact.of(zhang, Tier.Industry)))
        assertEquals(1, db.count(Tier.Industry))
        assertTrue(db.byE164(Tier.Industry, "+8613900002222").isEmpty())
        assertEquals(setOf(PhoneDb.V1_SHARD), db.shardShas(Tier.Industry).keys)
    }

    @Test
    fun `replaceShard swaps one shard and leaves the others`() {
        val db = InMemoryPhoneDb()
        db.replaceShard(Tier.Industry, 0, "a".repeat(64), listOf(DbContact.of(zhang, Tier.Industry)))
        db.replaceShard(Tier.Industry, 1, "b".repeat(64), listOf(DbContact.of(li, Tier.Industry)))
        db.replaceShard(Tier.Industry, 0, "c".repeat(64), emptyList())
        assertEquals(1, db.count(Tier.Industry))
        assertTrue(db.byE164(Tier.Industry, "+8613800001111").isEmpty())                 // shard 0 emptied
        assertEquals(listOf("李四"), db.byE164(Tier.Industry, "+8613900002222").map { it.contact.name })   // shard 1 kept
        assertEquals(mapOf(0 to "c".repeat(64), 1 to "b".repeat(64)), db.shardShas(Tier.Industry))
        assertEquals(setOf("l"), db.idsInShard(Tier.Industry, 1))
    }

    @Test
    fun `loadBrowsable returns only browsable rows`() {
        val db = InMemoryPhoneDb().seed(Tier.Industry, zhang.copy(browsable = true), li)   // li → 行业层 default false
        assertEquals(listOf("张三"), db.loadBrowsable(Tier.Industry).map { it.contact.name })
        assertEquals(1, db.browsableCount(Tier.Industry))
    }

    @Test
    fun `clear empties a tier and its meta`() {
        val db = db(zhang, li)
        db.saveMeta(Tier.Industry, TierMeta(etag = "e"))
        db.clear(Tier.Industry)
        assertEquals(0, db.count(Tier.Industry))
        assertEquals(null, db.meta(Tier.Industry))
    }

    @Test
    fun `tiers are isolated`() {
        val db = db(zhang)
        assertEquals(0, db.count(Tier.Direct))
        assertTrue(db.byE164(Tier.Direct, "+8613800001111").isEmpty())
    }
}
