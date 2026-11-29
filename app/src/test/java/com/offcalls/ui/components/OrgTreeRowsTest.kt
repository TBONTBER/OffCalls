package com.offcalls.ui.components

import com.offcalls.data.Contact
import com.offcalls.data.IndexedContact
import com.offcalls.data.OrgTreeBuilder
import com.offcalls.data.Tier
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * TDD spec for [OrgTreeRows.flatten] — the org tree as one lazy row per visible node / contact
 * (PRD §5.0.8 / §5.0.10): collapsed nodes hide their subtree; keys are unique and stable.
 */
class OrgTreeRowsTest {

    private fun c(id: String, name: String, org: String, tier: Tier = Tier.Direct) =
        IndexedContact.from(Contact(id, name, org, listOf("138 0000 0000")), tier)

    private val direct = OrgTreeBuilder.build(listOf(
        c("1", "张三", "技术中台"),
        c("2", "李四", "技术中台"),
        c("3", "王五", "财务"),
    ))
    private val industry = OrgTreeBuilder.build(listOf(c("9", "陈六", "技术中台", Tier.Industry)))

    private fun labels(rows: List<OrgRow>) = rows.map {
        when (it) {
            is OrgRow.Node -> "${"  ".repeat(it.depth)}${it.label}"
            is OrgRow.Person -> "${"  ".repeat(it.depth)}@${it.contact.contact.name}"
        }
    }

    @Test
    fun `all collapsed shows only the two tier roots`() {
        assertEquals(
            listOf("直属层", "行业层"),
            labels(OrgTreeRows.flatten(direct, industry, emptySet())),
        )
    }

    @Test
    fun `expanding walks only the opened path`() {
        val rows = OrgTreeRows.flatten(direct, industry, setOf("直属层", "直属层/技术中台"))
        assertEquals(
            listOf("直属层", "  技术中台", "    @李四", "    @张三", "  财务", "行业层"),
            labels(rows),
        )
        assertEquals(listOf(true, true, false, false), rows.filterIsInstance<OrgRow.Node>().map { it.expanded })
    }

    @Test
    fun `a child path open under a collapsed parent stays hidden`() {
        assertEquals(1, OrgTreeRows.flatten(direct, null, setOf("直属层/技术中台")).size)
    }

    @Test
    fun `keys are unique across tiers even for same-named sub-orgs`() {
        val rows = OrgTreeRows.flatten(direct, industry, setOf("直属层", "行业层", "直属层/技术中台", "行业层/技术中台"))
        assertEquals(rows.size, rows.map { it.key }.toSet().size)
    }

    @Test
    fun `the auto bucket and a real org with the same label get distinct keys and expansion paths`() {
        val tree = OrgTreeBuilder.build(listOf(
            c("1", "张三", "技术中台"),
            c("2", "李四", OrgTreeBuilder.UNSPECIFIED),
            c("3", "王五", ""),
        ))
        val open = OrgTreeRows.flatten(tree, null, setOf("直属层")).filterIsInstance<OrgRow.Node>().map { it.path }.toSet()
        val rows = OrgTreeRows.flatten(tree, null, open)
        assertEquals(rows.size, rows.map { it.key }.toSet().size)
        val sameLabel = rows.filterIsInstance<OrgRow.Node>().filter { it.label == OrgTreeBuilder.UNSPECIFIED }
        assertEquals(2, sameLabel.size)
        assertEquals(2, sameLabel.map { it.path }.toSet().size)
        assertEquals(listOf("李四", "王五"), rows.filterIsInstance<OrgRow.Person>().map { it.contact.contact.name }.filter { it != "张三" })
    }
}
