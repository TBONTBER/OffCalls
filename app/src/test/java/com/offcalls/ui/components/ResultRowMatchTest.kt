package com.offcalls.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Spec for [phoneMatchFlags] (PRD §5.0.5 "命中 query 的号码始终在默认集"). The UI must agree with
 * SearchEngine on which phones matched — including country-code queries resolved via E.164 digits.
 */
class ResultRowMatchTest {

    @Test
    fun `country-code query flags the national-form phone`() {
        val phones = listOf("138 0000 1111", "010 1234 5678", "021 5566 7788")
        // SearchEngine matches this contact via the 1st phone's E.164 digits; the UI must too.
        assertEquals(listOf(true, false, false), phoneMatchFlags(phones, "8613800001111"))
    }

    @Test
    fun `national substring query flags every matching phone`() {
        val phones = listOf("138 0000 1111", "138 0000 2222", "010 1234 5678")
        assertEquals(listOf(true, true, false), phoneMatchFlags(phones, "138"))
    }

    @Test
    fun `blank or null query flags nothing`() {
        assertEquals(listOf(false, false), phoneMatchFlags(listOf("138 0000 1111", "010 1234 5678"), ""))
        assertEquals(listOf(false), phoneMatchFlags(listOf("138 0000 1111"), null))
    }

    @Test
    fun `country-code matched number stays in the default-visible set for 3+ phones`() {
        // Regression for the audit: only the 3rd phone matches (via E.164) — it must remain visible.
        val phones = listOf("010 1234 5678", "021 5566 7788", "138 0000 1111")
        val flags = phoneMatchFlags(phones, "8613800001111")
        assertEquals(listOf(false, false, true), flags)
        assertTrue("matched index 2 must be default-visible", computeDefaultVisible(phones.size, flags).contains(2))
    }
}
