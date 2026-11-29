package com.offcalls.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Spec for [highlightRanges]: what gets the hit background. Phones are stored formatted
 * ("138 0000 1111") but searched by digits and E.164 digits (SearchEngine / [phoneMatchFlags]),
 * so a digit query must highlight across the separators — P4: "8613800001111" matched the row
 * but nothing was highlighted.
 */
class HighlightRangesTest {

    @Test
    fun `text token highlights its substring`() {
        assertEquals(listOf(0..0), highlightRanges("张三", "张"))
    }

    @Test
    fun `digit query spans the separators of a formatted phone`() {
        assertEquals(listOf(0..12), highlightRanges("138 0000 1111", "13800001111", digitAware = true))
        assertEquals(listOf(2..7), highlightRanges("138 0000 1111", "80000", digitAware = true))
    }

    @Test
    fun `country-code query highlights the national form`() {
        assertEquals(listOf(0..12), highlightRanges("138 0000 1111", "8613800001111", digitAware = true))
        assertEquals(listOf(0..12), highlightRanges("138 0000 1111", "+86 138 0000 1111", digitAware = true))
        // Landline: the trunk 0 isn't part of E.164, so only "10 1234 5678" lights up.
        assertEquals(listOf(1..12), highlightRanges("010 1234 5678", "861012345678", digitAware = true))
    }

    @Test
    fun `several tokens highlight separately`() {
        assertEquals(listOf(0..2, 9..12), highlightRanges("138 0000 1111", "138 1111", digitAware = true))
    }

    @Test
    fun `no match or blank query highlights nothing`() {
        assertEquals(emptyList<IntRange>(), highlightRanges("138 0000 1111", "999", digitAware = true))
        assertEquals(emptyList<IntRange>(), highlightRanges("138 0000 1111", " ", digitAware = true))
    }
}
