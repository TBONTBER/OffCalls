package com.offcalls.data

import com.offcalls.util.OffLog

/**
 * A node in the idle-state organization tree (PRD §5.0.10). The tree has **variable depth** —
 * a node is either an internal sub-org (has [children]) or a leaf holding [contacts]; never both
 * (terminal contacts under an internal node are moved into an [UNSPECIFIED] child, see below).
 *
 * @property name         this segment's label (empty for the tier root — the UI labels it by tier)
 * @property subtreeCount total contacts anywhere in this node's subtree (drives count + sort)
 * @property children     deeper sub-orgs, pre-sorted (count desc, [UNSPECIFIED] last, then name)
 * @property contacts     contacts that mount directly here (non-empty only for a pure leaf), by name
 * @property unspecified  this is the auto-made [OrgTreeBuilder.UNSPECIFIED] bucket. Its identity —
 *                        sort position, list key, expansion path — comes from this flag, never from
 *                        [name]: a real org may carry the very same label
 */
data class OrgNode(
    val name: String,
    val subtreeCount: Int,
    val children: List<OrgNode>,
    val contacts: List<IndexedContact>,
    val unspecified: Boolean = false,
)

/** One tier's organization tree: [root] is the tier itself; its children are the distinct first segments. */
data class OrgTree(val root: OrgNode) {
    val total: Int get() = root.subtreeCount
}

/**
 * Builds the idle-state org tree for one tier (PRD §5.0.10), supporting **arbitrary depth**:
 *   - root = the tier itself (直属层 / 行业层); every distinct first segment is one of its children.
 *     直属层 organizations start at the 一级部门 (no unit name), 行业层 ones at each unit's name —
 *     either way no segment is singled out as "the" root
 *   - each path segment nests one level deeper; segments merge by name within a level
 *   - a contact mounts at its path's terminal node; if that node also has deeper sub-org children
 *     (contact terminated at an intermediate level), the contact moves into the node's
 *     [UNSPECIFIED] bucket — this rule holds at **every** level, including the root
 *   - a contact without any organization mounts at the root (→ root's [UNSPECIFIED] if it has children)
 *   - children sorted by subtree count desc; [UNSPECIFIED] forced last; ties by name; leaf
 *     contacts by name
 *
 * Pure + deterministic → unit-tested. Caller pre-aggregates once per sync (≤30ms target, §5.0.8).
 */
object OrgTreeBuilder {

    private const val TAG = "OffCalls/OrgTree"
    const val UNSPECIFIED = "(未指定子组织)"

    /** Split an organization path on `/`, `·`, or ` - `. */
    private val SEP = Regex("""\s*/\s*|\s*·\s*|\s+-\s+""")

    fun segments(org: String): List<String> =
        org.split(SEP).map { it.trim() }.filter { it.isNotEmpty() }

    /** Mutable trie node used during construction. */
    private class Mut(val name: String) {
        val children = LinkedHashMap<String, Mut>()
        val terminal = mutableListOf<IndexedContact>()
    }

    fun build(contacts: List<IndexedContact>): OrgTree? {
        if (contacts.isEmpty()) return null

        val root = Mut("")
        for (c in contacts) {
            var node = root
            for (seg in segments(c.contact.organization)) node = node.children.getOrPut(seg) { Mut(seg) }
            node.terminal.add(c)
        }

        val tree = OrgTree(finalize(root))
        OffLog.d(TAG, "build total=${tree.total} topGroups=${tree.root.children.size}")
        return tree
    }

    private val BY_NAME = NameOrder.byIndexed   // §5.0.10: 叶子 contact 按 name 升序（中文 Collator）

    private val CHILD_ORDER: Comparator<OrgNode> =
        compareBy<OrgNode> { if (it.unspecified) 1 else 0 }
            .thenByDescending { it.subtreeCount }
            .thenComparing({ it.name }, NameOrder.byString)   // tie → sub-org 名拼音序

    private fun finalize(m: Mut): OrgNode {
        val childNodes = m.children.values.map { finalize(it) }
        val children: List<OrgNode>
        val ownContacts: List<IndexedContact>
        when {
            // Internal node with terminal contacts → push them into an (未指定子组织) leaf child.
            childNodes.isNotEmpty() && m.terminal.isNotEmpty() -> {
                val unspecified = OrgNode(UNSPECIFIED, m.terminal.size, emptyList(), m.terminal.sortedWith(BY_NAME), unspecified = true)
                children = childNodes + unspecified
                ownContacts = emptyList()
            }
            // Pure leaf → contacts listed directly.
            childNodes.isEmpty() -> {
                children = emptyList()
                ownContacts = m.terminal.sortedWith(BY_NAME)
            }
            // Internal node, no terminal contacts.
            else -> {
                children = childNodes
                ownContacts = emptyList()
            }
        }
        val sortedChildren = children.sortedWith(CHILD_ORDER)
        val subtreeCount = ownContacts.size + sortedChildren.sumOf { it.subtreeCount }
        return OrgNode(m.name, subtreeCount, sortedChildren, ownContacts)
    }
}
