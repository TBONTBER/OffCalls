package com.offcalls.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec for [CallFilter] — PRD §5.4 (skip empty / emergency numbers). */
class CallFilterTest {

    @Test
    fun `emergency short codes are skipped`() {
        for (n in listOf("110", "119", "120", "122", "999")) {
            assertTrue("$n should be emergency", CallFilter.isEmergency(n))
            assertTrue("$n should be skipped", CallFilter.shouldSkip(n))
        }
    }

    @Test
    fun `empty or blank is skipped`() {
        assertTrue(CallFilter.shouldSkip(null))
        assertTrue(CallFilter.shouldSkip(""))
        assertTrue(CallFilter.shouldSkip("   "))
    }

    @Test
    fun `ordinary numbers are not skipped`() {
        assertFalse(CallFilter.shouldSkip("138 0000 1111"))
        assertFalse(CallFilter.isEmergency("13800001111"))
        assertFalse(CallFilter.isEmergency("010 1234 5678"))
    }
}
