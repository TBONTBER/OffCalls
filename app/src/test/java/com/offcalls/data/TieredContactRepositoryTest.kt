package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TDD spec for [TieredContactRepository] over the 号码库 (PRD §5.8). 浏览集 rows = full fuzzy;
 * lookup-only rows = number reverse-lookup + name-prefix; matching runs on the DB only and its
 * priority is unchanged (§5.8.3); org browse covers the 浏览集 only.
 */
class TieredContactRepositoryTest {

    /** 张三 browsable in 直属层; 陈六 / 张雨欣 lookup-only in 行业层. */
    private fun db() = InMemoryPhoneDb()
        .seed(Tier.Direct, Contact("d1", "张三", "示例科技 / 技术中台", listOf("138 0000 1111")))
        .seed(
            Tier.Industry,
            Contact("i1", "陈六", "金融业 / 友商集团", listOf("139 5555 0000")),
            Contact("i2", "张雨欣", "金融业 / 市场部", listOf("139 8888 0000")),
        )

    private fun repo() = TieredContactRepository(db())

    @Test
    fun `browsable rows support full fuzzy incl org substring (DoD 5_8-2)`() {
        val r = repo().search("技术中台")
        assertEquals(1, r.direct.total)
        assertEquals("张三", r.direct.shown[0].contact.name)
        assertEquals(0, r.industry.total)
    }

    @Test
    fun `lookup-only rows are found by exact number — search and match (DoD 5_8-3)`() {
        val repo = repo()
        val r = repo.search("139 5555 0000")
        assertEquals(1, r.industry.total)
        assertEquals("陈六", r.industry.shown[0].contact.name)

        val m = repo.match("139 5555 0000")
        assertEquals("陈六", (m as CallMatch.Hit).callers.single().name)
        assertEquals(Tier.Industry, m.tier)
    }

    @Test
    fun `lookup-only rows are found by name prefix`() {
        val r = repo().search("张雨")
        assertEquals(1, r.industry.total)
        assertEquals("张雨欣", r.industry.shown[0].contact.name)
    }

    @Test
    fun `a name prefix with more 号码库 rows than the cap is flagged as cut, not passed off as complete`() {
        val many = (0..SearchEngine.CAP).map { Contact("z$it", "张%03d".format(it), "金融业", listOf("139 7000 %04d".format(it))) }
        val r = TieredContactRepository(InMemoryPhoneDb().seed(Tier.Industry, *many.toTypedArray())).search("张")
        assertEquals(SearchEngine.CAP, r.industry.shown.size)
        assertTrue(r.industry.atLeast)
        assertTrue(r.industry.truncated)
    }

    @Test
    fun `exactly cap name-prefix rows is complete`() {
        val many = (1..SearchEngine.CAP).map { Contact("z$it", "张%03d".format(it), "金融业", listOf("139 7000 %04d".format(it))) }
        val r = TieredContactRepository(InMemoryPhoneDb().seed(Tier.Industry, *many.toTypedArray())).search("张")
        assertEquals(SearchEngine.CAP, r.industry.total)
        assertFalse(r.industry.truncated)
    }

    @Test
    fun `lookup-only rows ignore arbitrary substring and org queries (DoD 5_8-4)`() {
        val repo = repo()
        assertTrue("org substring must not hit lookup-only rows", repo.search("友商集团").isEmpty)
        assertTrue("mid-name substring is not a prefix", repo.search("雨欣").isEmpty)
    }

    @Test
    fun `count is the whole layer and lookupOnlyCount excludes the 浏览集`() {
        val repo = repo()
        assertEquals(1, repo.count(Tier.Direct))
        assertEquals(2, repo.count(Tier.Industry))
        assertEquals(0, repo.lookupOnlyCount(Tier.Direct))
        assertEquals(2, repo.lookupOnlyCount(Tier.Industry))
    }

    @Test
    fun `ready with only lookup-only data`() {
        val db = InMemoryPhoneDb().seed(Tier.Industry, Contact("i1", "陈六", "金融业", listOf("139 5555 0000")))
        assertTrue(TieredContactRepository(db).isReady())
        assertFalse(TieredContactRepository(InMemoryPhoneDb()).isReady())
    }

    @Test
    fun `org tree covers the 浏览集 only`() {
        val repo = repo()
        assertEquals(listOf("示例科技"), repo.orgTree(Tier.Direct)?.root?.children?.map { it.name })
        assertNull(repo.orgTree(Tier.Industry))
    }

    @Test
    fun `matching never loads the 浏览集 (call path is DB point-lookup only)`() {
        val db = object : PhoneDb by db() {
            var loads = 0
            override fun loadBrowsable(tier: Tier, limit: Int): List<DbContact> { loads++; error("call path must not load 浏览集") }
        }
        val m = TieredContactRepository(db).match("138 0000 1111")
        assertEquals("张三", (m as CallMatch.Hit).callers.single().name)   // a browsable contact, still via the DB
        assertEquals(0, db.loads)
    }

    @Test
    fun `the 浏览集 load is capped, and rows past the cap stay findable by name prefix`() {
        val db = InMemoryPhoneDb().seed(Tier.Industry,
            Contact("a", "甲", "金融业", listOf("139 0000 0001"), browsable = true),
            Contact("b", "乙", "金融业", listOf("139 0000 0002"), browsable = true),
            Contact("c", "丙", "金融业", listOf("139 0000 0003"), browsable = true))
        val repo = TieredContactRepository(db, maxBrowsable = 2)
        assertEquals(2, repo.orgTree(Tier.Industry)!!.total)
        assertEquals(1, repo.lookupOnlyCount(Tier.Industry))
        assertEquals("丙", repo.search("丙").industry.shown.single().contact.name)
    }

    @Test
    fun `the 浏览集 is loaded once, lazily`() {
        val base = db()
        var loads = 0
        val db = object : PhoneDb by base {
            override fun loadBrowsable(tier: Tier, limit: Int): List<DbContact> { loads++; return base.loadBrowsable(tier, limit) }
        }
        val repo = TieredContactRepository(db)
        assertEquals(0, loads)
        repo.search("张"); repo.search("三"); repo.orgTree(Tier.Direct)
        assertEquals(1, loads)    // only 直属层 has browsable rows → one load, cached
    }

    @Test
    fun `cross-tier dedup — direct wins over an industry duplicate`() {
        val db = InMemoryPhoneDb()
            .seed(Tier.Direct, Contact("x", "王五", "示例科技 / 财务", listOf("138 7777 0000")))
            .seed(Tier.Industry, Contact("x", "王五", "金融业 / 友商", listOf("138 7777 0000")))
        val r = TieredContactRepository(db).search("王五")
        assertEquals(1, r.direct.total)
        assertEquals(0, r.industry.total)
    }
}
