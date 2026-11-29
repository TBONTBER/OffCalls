package com.offcalls.ui.screens.settings

import com.offcalls.data.sync.SyncOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Locks the settings-page status wording to PRD §5.7.2 / §8 (error matrix + success/304 note). */
class SettingsStatusTextTest {

    @Test
    fun `4xx error shows URL-invalid with the http code`() {
        assertEquals(
            "URL 无效或访问被拒（错误码 404）",
            SettingsStatusText.error(SyncOutcome.Failed("HTTP 404", SyncOutcome.Failed.Kind.Http4xx)),
        )
    }

    @Test
    fun `5xx error shows server error`() {
        assertEquals(
            "服务端错误，稍后重试",
            SettingsStatusText.error(SyncOutcome.Failed("HTTP 503", SyncOutcome.Failed.Kind.Http5xx)),
        )
    }

    @Test
    fun `version mismatch shows incompatible`() {
        assertEquals("号码簿格式版本不兼容（支持 v1 / v2）", SettingsStatusText.error(SyncOutcome.VersionTooOld(2)))
    }

    @Test
    fun `network error shows check-connection`() {
        assertEquals(
            "网络错误，请检查连接",
            SettingsStatusText.error(SyncOutcome.Failed("timeout", SyncOutcome.Failed.Kind.Network)),
        )
    }

    @Test
    fun `schema error shows data-format`() {
        assertEquals(
            "数据格式错误，请联系号码簿维护者",
            SettingsStatusText.error(SyncOutcome.Failed("bad json", SyncOutcome.Failed.Kind.Schema)),
        )
    }

    @Test
    fun `storage error shows local-write failure`() {
        assertEquals(
            "本地存储写入失败，请重试",
            SettingsStatusText.error(SyncOutcome.Failed("本地写入失败：disk full", SyncOutcome.Failed.Kind.Storage)),
        )
    }

    @Test
    fun `partial failure says the next sync resumes`() {
        assertEquals(
            "网络错误，请检查连接（已部分更新，再次同步将续传）",
            SettingsStatusText.error(SyncOutcome.Failed("timeout", SyncOutcome.Failed.Kind.Network, partial = true)),
        )
    }

    @Test
    fun `too-large, integrity and no-space errors`() {
        assertEquals("号码簿数据过大，请检查 URL 或联系维护者",
            SettingsStatusText.error(SyncOutcome.Failed("x", SyncOutcome.Failed.Kind.TooLarge)))
        assertEquals("号码簿分片校验失败，请稍后重试",
            SettingsStatusText.error(SyncOutcome.Failed("x", SyncOutcome.Failed.Kind.Integrity)))
        assertEquals("手机存储空间不足，请清理后重试",
            SettingsStatusText.error(SyncOutcome.Failed("存储空间不足", SyncOutcome.Failed.Kind.Storage)))
    }

    @Test
    fun `success note mentions contacts demoted by the 浏览集 cap`() {
        assertEquals("同步成功 · 共 5 条 · 新增 5 · 删除 0 · 2 条超出浏览上限，仅可来电识别",
            SettingsStatusText.note(SyncOutcome.Success(records = 5, skipped = 0, added = 5, removed = 0, demoted = 2)))
    }

    @Test
    fun `success and up-to-date have no error line`() {
        assertNull(SettingsStatusText.error(SyncOutcome.Success(records = 3, skipped = 0, added = 1, removed = 0)))
        assertNull(SettingsStatusText.error(SyncOutcome.UpToDate))
    }

    @Test
    fun `success note shows count and delta`() {
        assertEquals(
            "同步成功 · 共 3 条 · 新增 1 · 删除 0",
            SettingsStatusText.note(SyncOutcome.Success(records = 3, skipped = 0, added = 1, removed = 0)),
        )
    }

    @Test
    fun `success note appends skipped when nonzero`() {
        assertEquals(
            "同步成功 · 共 3 条 · 新增 1 · 删除 0 · 忽略 2 条",
            SettingsStatusText.note(SyncOutcome.Success(records = 3, skipped = 2, added = 1, removed = 0)),
        )
    }

    @Test
    fun `304 note is up-to-date and failures have no note`() {
        assertEquals("已是最新", SettingsStatusText.note(SyncOutcome.UpToDate))
        assertNull(SettingsStatusText.note(SyncOutcome.Failed("HTTP 404", SyncOutcome.Failed.Kind.Http4xx)))
    }
}
