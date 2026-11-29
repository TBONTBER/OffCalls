package com.offcalls.ui.screens.search

import com.offcalls.data.PermissionHealth
import com.offcalls.ui.components.BannerKind

/** What the find-page health banner should show, or null when everything is healthy. */
data class HealthBannerInfo(val text: String, val kind: BannerKind)

/** The single most severe health problem: a [title] (card headline) + [detail] (banner tail). */
data class HealthStatus(val title: String, val detail: String, val kind: BannerKind)

/**
 * Most severe permission problem (PRD §4.6), or null when healthy:
 *   1. 来电筛查角色未授权     → Err「无法识别来电」：识别根本无法运行
 *   2. 通知权限 / 渠道关闭    → Warn「识别成功但无法显示」
 *   3. 渠道低于 HIGH         → Warn「识别成功但不会弹出」：只进通知栏，响铃时看不到
 *   4. 通讯录权限未授权       → Warn「已存联系人来电无法识别」：系统不把这类来电交给 OffCalls
 * Shared by the find-page banner and the settings health card. Pure → 单元测试。
 */
fun healthStatus(health: PermissionHealth): HealthStatus? = when {
    !health.callScreeningGranted -> HealthStatus("无法识别来电", "来电筛查角色未授权", BannerKind.Err)
    !health.notificationsGranted -> HealthStatus("识别成功但无法显示", "通知权限已关闭", BannerKind.Warn)
    health.channel == PermissionHealth.ChannelState.Off ->
        HealthStatus("识别成功但无法显示", "「来电识别」通知已关闭", BannerKind.Warn)
    health.channel == PermissionHealth.ChannelState.NoHeadsUp ->
        HealthStatus("识别成功但不会弹出", "「来电识别」悬浮通知已关闭", BannerKind.Warn)
    !health.contactsGranted -> HealthStatus("已存联系人来电无法识别", "通讯录权限未授权", BannerKind.Warn)
    else -> null
}

/** Find-page banner: one line, "title · detail" (PRD §4.6 — not a copy of the full settings card). */
fun searchHealthBanner(health: PermissionHealth): HealthBannerInfo? =
    healthStatus(health)?.let { HealthBannerInfo("${it.title} · ${it.detail}", it.kind) }
