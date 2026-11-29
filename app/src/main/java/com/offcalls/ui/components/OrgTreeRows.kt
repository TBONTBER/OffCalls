package com.offcalls.ui.components

import com.offcalls.data.IndexedContact
import com.offcalls.data.OrgNode
import com.offcalls.data.OrgTree

/**
 * One visible row of the idle-state org tree (PRD §5.0.10). The tree is flattened into these so each
 * row is its own `LazyColumn` item: expanding a 几千人 department composes only the rows on screen,
 * not the whole department at once (§5.0.8).
 *
 * [key] is unique across both tiers and stable across expand/collapse (lazy item key).
 */
sealed interface OrgRow {
    val key: String
    val depth: Int

    /** A sub-org (or the tier root). [path] is its expansion key. */
    data class Node(
        override val key: String,
        override val depth: Int,
        val path: String,
        val label: String,
        val count: Int,
        val isRoot: Boolean,
        val expanded: Boolean,
    ) : OrgRow

    data class Person(override val key: String, override val depth: Int, val contact: IndexedContact) : OrgRow
}

/** Pure flattening of the org trees → unit-tested; only expanded nodes are walked. */
object OrgTreeRows {

    /**
     * Path segment of the auto bucket: "/" can't be a real segment ([OrgTreeBuilder.segments] splits
     * on it), so the bucket's key never collides with an org literally named like its label.
     */
    private const val UNSPECIFIED_SEGMENT = "/"

    private fun segment(node: OrgNode): String = if (node.unspecified) UNSPECIFIED_SEGMENT else node.name

    /**
     * Rows for the 直属 tree then the 行业 tree. A node's [OrgRow.Node.path] is in [expanded] ⇒ its
     * children follow it (sub-orgs first, then leaf contacts — a node holds one or the other).
     */
    fun flatten(direct: OrgTree?, industry: OrgTree?, expanded: Set<String>): List<OrgRow> {
        val out = ArrayList<OrgRow>()
        direct?.let { add(out, it.root, depth = 0, path = "直属层", label = "直属层", expanded) }
        industry?.let { add(out, it.root, depth = 0, path = "行业层", label = "行业层", expanded) }
        return out
    }

    private fun add(out: MutableList<OrgRow>, node: OrgNode, depth: Int, path: String, label: String, expanded: Set<String>) {
        val open = path in expanded
        out += OrgRow.Node("n:$path", depth, path, label, node.subtreeCount, isRoot = depth == 0, expanded = open)
        if (!open) return
        for (child in node.children) add(out, child, depth + 1, "$path/${segment(child)}", child.name, expanded)
        for (ic in node.contacts) out += OrgRow.Person("c:$path#${ic.contact.id}", depth + 1, ic)
    }
}
