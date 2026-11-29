package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TDD spec for [SearchEngine] — PRD §5.0.3–§5.0.6
 * (unified fuzzy, multi-token AND, direct-first, per-tier hard cap N=100).
 */
class SearchEngineTest {

    private fun c(id: String, name: String, org: String, vararg phones: String) =
        IndexedContact.from(Contact(id, name, org, phones.toList()))

    // 直属层 sample
    private val direct = listOf(
        c("d1", "张三", "示例科技 / 技术中台", "138 0000 1111", "010 1234 5678"),
        c("d2", "李四", "示例科技 / 技术中台", "138 0000 2222"),
        c("d3", "王五", "示例科技 / 财务", "139 0000 3333"),
    )
    // 行业层 sample
    private val industry = listOf(
        c("i1", "张雨欣", "金融业 / 友商集团 / 市场部", "139 8888 0000"),
        c("i2", "陈六", "金融业 / 友商集团 / 示例科技子公司", "139 5555 0000"),
    )

    @Test
    fun `single name token matches across tiers, kept separate`() {
        val r = SearchEngine.search("张", direct, industry)
        assertEquals(listOf("张三"), r.direct.shown.map { it.contact.name })
        assertEquals(listOf("张雨欣"), r.industry.shown.map { it.contact.name })
        assertFalse(r.isEmpty)
    }

    @Test
    fun `AND semantics requires every token to match some field`() {
        val r = SearchEngine.search("示例科技 张三", direct, industry)
        // 张三: 示例科技∈org, 张三∈name → match. 李四/王五: 张三 not matched → excluded.
        assertEquals(listOf("张三"), r.direct.shown.map { it.contact.name })
        assertEquals(0, r.industry.total)   // 陈六 has 示例科技 but not 张三
    }

    @Test
    fun `token that matches nothing excludes the contact`() {
        val r = SearchEngine.search("张三 火星", direct, industry)
        assertTrue(r.isEmpty)
    }

    @Test
    fun `number substring matches via digits`() {
        val r = SearchEngine.search("138", direct, industry)
        assertEquals(setOf("张三", "李四"), r.direct.shown.map { it.contact.name }.toSet())
    }

    @Test
    fun `full number with country code matches stored national form via E164 digits`() {
        // query 8613800001111 should match contact stored as "138 0000 1111"
        val r = SearchEngine.search("8613800001111", direct, industry)
        assertEquals(listOf("张三"), r.direct.shown.map { it.contact.name })
    }

    @Test
    fun `case-insensitive latin match on organization`() {
        val list = listOf(c("x", "Tom", "ABC公司 / 研发"))
        val r = SearchEngine.search("abc", list, emptyList())
        assertEquals(listOf("Tom"), r.direct.shown.map { it.contact.name })
    }

    @Test
    fun `blank query yields empty results`() {
        val r = SearchEngine.search("   ", direct, industry)
        assertTrue(r.isEmpty)
    }

    @Test
    fun `per-tier hard cap truncates to 100 and reports total`() {
        val many = (1..150).map { c("m$it", "赵$it", "示例科技 / 大部门", "138 0000 ${1000 + it}") }
        val r = SearchEngine.search("赵", many, emptyList(), cap = 100)
        assertEquals(150, r.direct.total)
        assertEquals(100, r.direct.shown.size)
        assertTrue(r.direct.truncated)
    }

    @Test
    fun `non-truncated tier is not flagged`() {
        val r = SearchEngine.search("张", direct, industry)
        assertFalse(r.direct.truncated)
        assertEquals(1, r.direct.total)
    }

    @Test
    fun `same id in both tiers is deduped, direct wins (§5_0_4)`() {
        val inDirect = c("dup", "钱七", "示例科技 / 法务", "138 0000 9999")
        val inIndustry = c("dup", "钱七", "金融业 / 法务", "138 0000 9999")
        val r = SearchEngine.search("钱七", listOf(inDirect), listOf(inIndustry))
        assertEquals(listOf("钱七"), r.direct.shown.map { it.contact.name })
        assertEquals(0, r.industry.total)   // deduped out of the industry section
    }
}
