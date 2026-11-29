package com.offcalls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TDD spec for [PhoneNormalizer] — PRD §5.2.1 (region = CN, E.164 + 末 7 位 indexes).
 */
class PhoneNormalizerTest {

    @Test
    fun `mobile number normalizes to E164 and last7`() {
        val n = PhoneNormalizer.normalize("138 0000 1111")
        assertEquals("+8613800001111", n.e164)
        assertEquals("0001111", n.last7)
        assertEquals("13800001111", n.digits)
    }

    @Test
    fun `equivalent forms produce the same E164 key`() {
        val a = PhoneNormalizer.normalize("138 0000 1111")
        val b = PhoneNormalizer.normalize("+86 138-0000-1111")
        val c = PhoneNormalizer.normalize("8613800001111")
        assertEquals(a.e164, b.e164)
        assertEquals(a.e164, c.e164)
        assertEquals(a.last7, b.last7)
    }

    @Test
    fun `landline normalizes with area code`() {
        val n = PhoneNormalizer.normalize("010-1234-5678")
        assertEquals("+861012345678", n.e164)
        assertEquals("2345678", n.last7)   // last 7 of national 1012345678
    }

    @Test
    fun `chinese extension is ignored for the main-number keys`() {
        val n = PhoneNormalizer.normalize("138 0000 1111 转 8888")
        assertEquals("+8613800001111", n.e164)
        assertEquals("0001111", n.last7)
    }

    @Test
    fun `dash extension after a complete number is stripped`() {
        val n = PhoneNormalizer.normalize("010-12345678-123")   // 010-12345678 valid landline, 123 = 分机
        assertEquals("+861012345678", n.e164)
        assertEquals("2345678", n.last7)        // 末7位 of the main number, extension excluded
        assertEquals("01012345678", n.digits)   // extension digits not in the key
    }

    @Test
    fun `mobile dash grouping is not mistaken for an extension`() {
        val n = PhoneNormalizer.normalize("138-0000-1111")      // trailing -1111 is formatting, not 分机
        assertEquals("+8613800001111", n.e164)
        assertEquals("0001111", n.last7)
        assertEquals("13800001111", n.digits)
    }

    @Test
    fun `unparseable input yields null e164 but keeps digits`() {
        val n = PhoneNormalizer.normalize("abc-xyz")
        assertNull(n.e164)
        assertEquals("", n.digits)
        assertNull(n.last7)
    }

    @Test
    fun `too-short numeric input has no last7`() {
        val n = PhoneNormalizer.normalize("12345")
        assertEquals("12345", n.digits)
        assertNull(n.last7)
    }

    @Test
    fun `last7 falls back to raw digits when unparseable but long enough`() {
        // Not a valid CN number, but 8 digits —末7位 still usable for fuzzy fallback.
        val n = PhoneNormalizer.normalize("99 8877 66")
        assertEquals("9887766", n.last7)   // last 7 of "99887766" (drops leading 9)
    }

    @Test
    fun `digitsOnly strips all non-digits`() {
        assertEquals("13800001111", PhoneNormalizer.digitsOnly("138-0000 1111"))
        assertEquals("8613800001111", PhoneNormalizer.digitsOnly("+86 138-0000 1111"))
        assertTrue(PhoneNormalizer.digitsOnly("（无）").isEmpty())
    }
}
