package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Spec for [SyncStats] — PRD §5.7.2 新增/删除 diff. */
class SyncStatsTest {

    @Test
    fun `added and removed are computed by id`() {
        val old = setOf("a", "b")
        val new = setOf("a", "c")
        assertEquals(1, SyncStats.added(old, new))    // c is new
        assertEquals(1, SyncStats.removed(old, new))  // b is gone
    }

    @Test
    fun `fresh sync counts everything as added`() {
        assertEquals(2, SyncStats.added(emptySet(), setOf("a", "b")))
        assertEquals(0, SyncStats.removed(emptySet(), setOf("a", "b")))
    }
}
