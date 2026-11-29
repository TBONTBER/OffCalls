package com.offcalls.ui.screens.search

import com.offcalls.data.PermissionHealth
import com.offcalls.ui.components.BannerKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec for [searchHealthBanner] — PRD §4.6 permission degradation. */
class SearchHealthBannerTest {

    @Test
    fun `all granted shows no banner`() {
        assertNull(searchHealthBanner(PermissionHealth(callScreeningGranted = true, notificationsGranted = true)))
    }

    @Test
    fun `call-screening missing shows Err 无法识别来电`() {
        val b = searchHealthBanner(PermissionHealth(callScreeningGranted = false, notificationsGranted = true))!!
        assertEquals(BannerKind.Err, b.kind)
        assertTrue(b.text.contains("无法识别来电"))
        assertTrue(b.text.contains("来电筛查"))
    }

    @Test
    fun `notifications-only off shows Warn 识别成功但无法显示`() {
        val b = searchHealthBanner(PermissionHealth(callScreeningGranted = true, notificationsGranted = false))!!
        assertEquals(BannerKind.Warn, b.kind)
        assertTrue(b.text.contains("识别成功但无法显示"))
        assertTrue(b.text.contains("通知"))
    }

    @Test
    fun `a blocked 来电识别 channel counts as notifications off`() {
        val b = searchHealthBanner(PermissionHealth(true, true, channel = PermissionHealth.ChannelState.Off))!!
        assertEquals(BannerKind.Warn, b.kind)
        assertTrue(b.text.contains("识别成功但无法显示"))
        assertTrue(b.text.contains("来电识别"))
    }

    @Test
    fun `a channel below HIGH warns that nothing pops up`() {
        val b = searchHealthBanner(PermissionHealth(true, true, channel = PermissionHealth.ChannelState.NoHeadsUp))!!
        assertEquals(BannerKind.Warn, b.kind)
        assertTrue(b.text.contains("不会弹出"))
    }

    @Test
    fun `missing READ_CONTACTS warns that saved contacts aren't identified, after notification problems`() {
        val b = searchHealthBanner(PermissionHealth(true, true, contactsGranted = false))!!
        assertEquals(BannerKind.Warn, b.kind)
        assertTrue(b.text.contains("已存联系人"))
        val n = searchHealthBanner(PermissionHealth(true, false, contactsGranted = false))!!
        assertTrue(n.text.contains("无法显示"))
    }

    @Test
    fun `both missing prioritizes the call-screening Err`() {
        val b = searchHealthBanner(PermissionHealth(callScreeningGranted = false, notificationsGranted = false))!!
        assertEquals(BannerKind.Err, b.kind)
        assertTrue(b.text.contains("无法识别来电"))
    }
}
