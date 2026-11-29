package com.offcalls.data.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec for [confirmsUrl] — when a sync proves the URL is the source of the stored data. */
class SyncOutcomeTest {

    @Test
    fun `success, up-to-date and a partial write confirm the URL`() {
        assertTrue(SyncOutcome.Success(1, 0).confirmsUrl)
        assertTrue(SyncOutcome.UpToDate.confirmsUrl)
        assertTrue(SyncOutcome.Failed("x", SyncOutcome.Failed.Kind.Network, partial = true).confirmsUrl)   // rows from it already landed
    }

    @Test
    fun `a failure before any write or a rejected payload does not`() {
        assertFalse(SyncOutcome.Failed("HTTP 404", SyncOutcome.Failed.Kind.Http4xx).confirmsUrl)   // typo'd URL must not replace a good one
        assertFalse(SyncOutcome.Failed("x", SyncOutcome.Failed.Kind.Schema).confirmsUrl)
        assertFalse(SyncOutcome.VersionTooOld(3).confirmsUrl)
    }
}
