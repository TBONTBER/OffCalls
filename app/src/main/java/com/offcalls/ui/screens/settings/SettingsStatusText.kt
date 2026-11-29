package com.offcalls.ui.screens.settings

import com.offcalls.data.sync.SyncOutcome

/**
 * Maps a [SyncOutcome] to the settings-page status texts (PRD §5.7.2 / §8 error matrix). Kept as a
 * pure object (no ViewModel / AppData / Compose deps) so the exact wording is unit-tested and
 * locked against regression.
 */
internal object SettingsStatusText {

    /** Red error line for a failed / rejected sync, or null when the sync didn't fail. */
    fun error(outcome: SyncOutcome): String? = when (outcome) {
        is SyncOutcome.Success -> null
        SyncOutcome.UpToDate -> null
        is SyncOutcome.VersionTooOld -> "号码簿格式版本不兼容（支持 v1 / v2）"
        is SyncOutcome.Failed -> when (outcome.kind) {
            SyncOutcome.Failed.Kind.Network -> "网络错误，请检查连接"
            SyncOutcome.Failed.Kind.Http4xx -> "URL 无效或访问被拒（错误码 ${outcome.reason.filter { it.isDigit() }}）"
            SyncOutcome.Failed.Kind.Http5xx -> "服务端错误，稍后重试"
            SyncOutcome.Failed.Kind.Schema -> "数据格式错误，请联系号码簿维护者"
            SyncOutcome.Failed.Kind.Storage ->
                if (outcome.reason == "存储空间不足") "手机存储空间不足，请清理后重试" else "本地存储写入失败，请重试"
            SyncOutcome.Failed.Kind.TooLarge -> "号码簿数据过大，请检查 URL 或联系维护者"
            SyncOutcome.Failed.Kind.Integrity -> "号码簿分片校验失败，请稍后重试"
        }.let { if (outcome.partial) "$it（已部分更新，再次同步将续传）" else it }
    }

    /** Transient success / 304 note (§5.7.2), or null otherwise. */
    fun note(outcome: SyncOutcome): String? = when (outcome) {
        is SyncOutcome.Success -> buildString {
            append("同步成功 · 共 ${outcome.records} 条 · 新增 ${outcome.added} · 删除 ${outcome.removed}")
            if (outcome.skipped > 0) append(" · 忽略 ${outcome.skipped} 条")
            if (outcome.demoted > 0) append(" · ${outcome.demoted} 条超出浏览上限，仅可来电识别")
        }
        SyncOutcome.UpToDate -> "已是最新"
        else -> null
    }
}
