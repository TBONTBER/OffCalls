package com.offcalls.data.sync

import com.offcalls.data.PhoneDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Spec for [ShardPlanner] — which shards a v2 sync must fetch / drop / keep, and shard URLs. */
class ShardPlannerTest {

    private fun ref(id: Int, sha: Char) = ShardRef(id, "s/$id.json.gz", sha.toString().repeat(64), 10)

    @Test
    fun `first sync fetches every shard`() {
        val p = ShardPlanner.plan(emptyMap(), listOf(ref(1, 'a'), ref(0, 'b')))
        assertEquals(listOf(0, 1), p.toFetch.map { it.id })
        assertEquals(emptyList<Int>(), p.toDrop)
    }

    @Test
    fun `only changed shards are fetched`() {
        val local = mapOf(0 to "a".repeat(64), 1 to "b".repeat(64), 2 to "c".repeat(64))
        val p = ShardPlanner.plan(local, listOf(ref(0, 'a'), ref(1, 'x'), ref(2, 'c')))
        assertEquals(listOf(1), p.toFetch.map { it.id })
        assertEquals(listOf(0, 2), p.unchanged)
    }

    @Test
    fun `shards missing from the manifest are dropped, including a v1 layer`() {
        val local = mapOf(PhoneDb.V1_SHARD to "v1", 0 to "a".repeat(64), 5 to "e".repeat(64))
        val p = ShardPlanner.plan(local, listOf(ref(0, 'a')))
        assertEquals(listOf(PhoneDb.V1_SHARD, 5), p.toDrop)
        assertEquals(emptyList<ShardRef>(), p.toFetch)
    }

    @Test
    fun `empty manifest drops everything`() {
        assertEquals(listOf(0, 1), ShardPlanner.plan(mapOf(0 to "a", 1 to "b"), emptyList()).toDrop)
    }

    @Test
    fun `nothing changed — nothing to do`() {
        val p = ShardPlanner.plan(mapOf(0 to "a".repeat(64)), listOf(ref(0, 'a')))
        assertEquals(emptyList<ShardRef>(), p.toFetch)
        assertEquals(emptyList<Int>(), p.toDrop)
    }

    @Test
    fun `relative shard path resolves against the manifest and inherits its token`() {
        assertEquals(
            "https://h.example/pb/s/001.json.gz?token=a%2Bb",
            ShardPlanner.resolveUrl("https://h.example/pb/manifest.json?token=a%2Bb", "s/001.json.gz"),
        )
    }

    @Test
    fun `a shard path with its own query keeps it`() {
        assertEquals(
            "https://h.example/pb/s/1.gz?sig=1",
            ShardPlanner.resolveUrl("https://h.example/pb/m.json?token=t", "s/1.gz?sig=1"),
        )
    }

    @Test
    fun `non-https shard urls are refused`() {
        assertNull(ShardPlanner.resolveUrl("https://h.example/m.json", "http://evil.example/s.gz"))
    }
}
