package com.offcalls.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** TDD spec for [SettingsValidation.validateUrl] — PRD §5.1.1 URL rules. */
class SettingsValidationTest {

    @Test
    fun `blank url is not an error (just unconfigured)`() {
        assertNull(SettingsValidation.validateUrl(""))
        assertNull(SettingsValidation.validateUrl("   "))
        assertNull(SettingsValidation.validateUrl(null))
    }

    @Test
    fun `non-https is rejected`() {
        assertEquals("URL 必须以 https:// 开头", SettingsValidation.validateUrl("http://x.cn/a"))
        assertEquals("URL 必须以 https:// 开头", SettingsValidation.validateUrl("ftp://x"))
    }

    @Test
    fun `https url passes`() {
        assertNull(SettingsValidation.validateUrl("https://contacts.example.cn/v1"))
    }

    @Test
    fun `surrounding whitespace is tolerated before the scheme check`() {
        assertNull(SettingsValidation.validateUrl("  https://x.cn/a  "))
    }

    @Test
    fun `over-long url is rejected`() {
        val long = "https://x.cn/" + "a".repeat(2100)
        assertEquals("URL 过长", SettingsValidation.validateUrl(long))
    }
}
