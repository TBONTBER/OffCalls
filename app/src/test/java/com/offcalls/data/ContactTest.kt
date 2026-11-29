package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** §5.8.2 浏览集 default rule: explicit `browsable` wins; else 直属→true, 行业→false. */
class ContactTest {

    private fun contact(browsable: Boolean?) = Contact("x", "n", "o", listOf("138 0000 1111"), browsable = browsable)

    @Test
    fun `null browsable defaults by tier`() {
        assertTrue(contact(null).resolvedBrowsable(Tier.Direct))     // 直属层默认进浏览集
        assertFalse(contact(null).resolvedBrowsable(Tier.Industry))  // 行业层默认仅号码库
    }

    @Test
    fun `explicit browsable overrides the tier default`() {
        assertFalse(contact(false).resolvedBrowsable(Tier.Direct))   // 直属冷僻人 → 仅号码库
        assertTrue(contact(true).resolvedBrowsable(Tier.Industry))   // 行业 VIP → 浏览集
    }

    @Test
    fun `DbContact of normalizes once and resolves browsable`() {
        val row = DbContact.of(contact(null), Tier.Industry)
        assertEquals(listOf("+8613800001111"), row.e164Keys)
        assertFalse(row.browsable)
    }
}
