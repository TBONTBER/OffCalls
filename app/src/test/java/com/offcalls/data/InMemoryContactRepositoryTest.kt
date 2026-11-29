package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TDD spec for [InMemoryContactRepository] — wiring over SearchEngine + OrgTreeBuilder. */
class InMemoryContactRepositoryTest {

    private val repo = InMemoryContactRepository(
        direct = listOf(
            Contact("d1", "张三", "示例科技 / 技术中台", listOf("138 0000 1111")),
            Contact("d2", "李四", "示例科技 / 财务", listOf("138 0000 2222")),
        ),
        industry = listOf(
            Contact("i1", "张雨欣", "金融业 / 市场部", listOf("139 8888 0000")),
        ),
    )

    @Test
    fun `ready when any tier has data`() {
        assertTrue(repo.isReady())
    }

    @Test
    fun `empty repository is not ready`() {
        assertFalse(InMemoryContactRepository(emptyList(), emptyList()).isReady())
    }

    @Test
    fun `search delegates across both tiers`() {
        val r = repo.search("张")
        assertEquals(1, r.direct.total)
        assertEquals(1, r.industry.total)
    }

    @Test
    fun `org tree per tier`() {
        assertEquals(listOf("示例科技"), repo.orgTree(Tier.Direct)?.root?.children?.map { it.name })
        assertEquals(listOf("金融业"), repo.orgTree(Tier.Industry)?.root?.children?.map { it.name })
    }

    @Test
    fun `counts reflect tier sizes`() {
        assertEquals(2, repo.count(Tier.Direct))
        assertEquals(1, repo.count(Tier.Industry))
    }
}
