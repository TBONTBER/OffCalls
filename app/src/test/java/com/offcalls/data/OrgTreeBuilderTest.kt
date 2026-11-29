package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * TDD spec for [OrgTreeBuilder] — PRD §5.0.10 (variable-depth idle-state organization tree):
 * tier root → each distinct seg1 → arbitrarily nested sub-orgs → contacts; per-level (未指定子组织);
 * count-desc sort.
 */
class OrgTreeBuilderTest {

    private fun c(id: String, name: String, org: String) =
        IndexedContact.from(Contact(id, name, org, listOf("138 0000 0000")))

    private fun OrgNode.childNames() = children.map { it.name }
    private fun OrgNode.child(name: String) = children.first { it.name == name }

    @Test
    fun `a real org named like the auto bucket stays a normal node, apart from the bucket`() {
        val tree = OrgTreeBuilder.build(listOf(
            c("1", "张三", "技术中台"),
            c("2", "李四", OrgTreeBuilder.UNSPECIFIED),      // a real org that happens to use the label
            c("3", "王五", ""),                              // no org → the root's auto bucket
        ))!!
        val same = tree.root.children.filter { it.name == OrgTreeBuilder.UNSPECIFIED }
        assertEquals(listOf(false, true), same.map { it.unspecified })   // real one sorts by count/name, bucket last
        assertEquals(true, tree.root.children.last().unspecified)
        assertEquals(listOf("王五"), tree.root.children.last().contacts.map { it.contact.name })
    }

    @Test
    fun `every distinct first segment is a child of the tier root`() {
        // 直属层: organization omits the unit's own name and starts at the 一级部门
        val tree = OrgTreeBuilder.build(
            listOf(
                c("1", "张三", "技术中台 / 后端组"),
                c("2", "李四", "技术中台 / 后端组"),
                c("3", "王五", "党委办公室"),
                c("4", "陈六", ""),                   // no organization → root's (未指定子组织)
            ),
        )!!
        assertEquals(4, tree.total)
        // count desc, (未指定子组织) forced last — the biggest department is NOT promoted to root
        assertEquals(listOf("技术中台", "党委办公室", OrgTreeBuilder.UNSPECIFIED), tree.root.childNames())
        assertEquals(listOf(2, 1, 1), tree.root.children.map { it.subtreeCount })
        assertEquals(listOf("王五"), tree.root.child("党委办公室").contacts.map { it.contact.name })
    }

    @Test
    fun `industry units are siblings under the tier root`() {
        // 行业层: organization starts with each unit's name
        val tree = OrgTreeBuilder.build(
            listOf(
                c("1", "甲", "甲公司 / 办公室"),
                c("2", "乙", "甲公司 / 办公室"),
                c("3", "丙", "乙协会 / 专家委员会"),
            ),
        )!!
        assertEquals(3, tree.total)
        assertEquals(listOf("甲公司", "乙协会"), tree.root.childNames())
        assertEquals(listOf("丙"), tree.root.child("乙协会").child("专家委员会").contacts.map { it.contact.name })
    }

    @Test
    fun `contacts within a leaf sub-org are sorted by name`() {
        val tree = OrgTreeBuilder.build(
            listOf(
                c("1", "李四", "技术中台"),
                c("2", "张三", "技术中台"),
            ),
        )!!
        val tech = tree.root.child("技术中台")
        assertEquals(listOf("李四", "张三"), tech.contacts.map { it.contact.name })  // 拼音 lǐ < zhāng (Collator)
    }

    @Test
    fun `handles middle-dot and dash separators`() {
        val tree = OrgTreeBuilder.build(
            listOf(
                c("1", "甲", "示例科技 · 市场"),
                c("2", "乙", "示例科技 - 法务"),
            ),
        )!!
        assertEquals(listOf("示例科技"), tree.root.childNames())
        assertEquals(setOf("市场", "法务"), tree.root.child("示例科技").childNames().toSet())
    }

    @Test
    fun `nests arbitrarily deep and mounts contacts at the leaf`() {
        val tree = OrgTreeBuilder.build(
            listOf(
                c("1", "张三", "技术中台 / 后端组 / 平台"),
                c("2", "李四", "技术中台 / 后端组 / 平台"),
                c("3", "王五", "技术中台 / 前端组"),
            ),
        )!!
        val tech = tree.root.child("技术中台")
        assertEquals(3, tech.subtreeCount)
        assertEquals(setOf("后端组", "前端组"), tech.childNames().toSet())
        val platform = tech.child("后端组").child("平台")
        assertEquals(listOf("李四", "张三"), platform.contacts.map { it.contact.name })   // 拼音序 (Collator)
        assertEquals(listOf("王五"), tech.child("前端组").contacts.map { it.contact.name })
    }

    @Test
    fun `contact terminating at an intermediate node goes to that node's unspecified bucket`() {
        val tree = OrgTreeBuilder.build(
            listOf(
                c("1", "张三", "技术中台 / 后端组"),
                c("2", "李四", "技术中台"),   // terminates at 技术中台, which has a deeper child
            ),
        )!!
        val tech = tree.root.child("技术中台")
        assertEquals(setOf("后端组", OrgTreeBuilder.UNSPECIFIED), tech.childNames().toSet())
        assertEquals(listOf("李四"), tech.child(OrgTreeBuilder.UNSPECIFIED).contacts.map { it.contact.name })
        assertEquals(listOf("张三"), tech.child("后端组").contacts.map { it.contact.name })
    }

    @Test
    fun `contacts without any organization make the root a leaf`() {
        val tree = OrgTreeBuilder.build(
            listOf(
                c("1", "张三", ""),
                c("2", "李四", "  "),
            ),
        )!!
        assertEquals(2, tree.total)
        assertEquals(emptyList<String>(), tree.root.childNames())   // pure leaf
        assertEquals(listOf("李四", "张三"), tree.root.contacts.map { it.contact.name })   // 拼音序 (Collator)
    }

    @Test
    fun `empty input yields null`() {
        assertNull(OrgTreeBuilder.build(emptyList()))
    }
}
