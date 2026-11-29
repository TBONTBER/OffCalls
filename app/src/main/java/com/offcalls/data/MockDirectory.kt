package com.offcalls.data

/**
 * Sample data lifted from the design prototype (design/project/search.jsx).
 * Used to drive Compose previews and runtime mock state until a real sync backend lands.
 *
 * The rows below are deliberately crafted to exercise the tricky matching paths:
 *  - "010 1234 5678" is shared by c-1 and c-4 (same tier) → two callers, "张三 或 赵青" (§5.2.4).
 *  - "139 8888 0000" is shared by c-6 (直属) and r-1 (行业) → cross-tier number clash; hit-stop must
 *    surface only the 直属层 identity (§5.2.2).
 *  - c-8 is 张三 again (second organization, same mobile) → one caller with two organizations (§5.2.3).
 *  - "陈六" appears as c-6 and r-3 (different id, different person) → same-name disambiguation.
 *  - c-1 carries 3 phones (mobile / landline / +86 形式) → multi-number row layout (§5.0.6).
 */
object MockDirectory {

    // 直属层 — 本单位与下级单位 (§5.1). Organization omits the unit's own name: it starts at the
    // 一级部门 (接口文档 §6), so every department is a first-level child of the tier root.
    val directTier: List<Contact> = listOf(
        Contact("c-1", "张三",   "技术中台", listOf("138 0000 1111", "010 1234 5678", "+86 21 5566 7788")),
        Contact("c-2", "李四",   "技术中台", listOf("138 0000 2222")),
        Contact("c-3", "王五",   "技术中台", listOf("138 0000 3333")),
        Contact("c-4", "赵青",   "财务",     listOf("010 1234 5678")),
        Contact("c-5", "林子涵", "财务",     listOf("138 0000 4444")),
        Contact("c-6", "陈六",   "党委办公室", listOf("139 8888 0000")),
        Contact("c-7", "张景行", "产品",     listOf("138 0000 4422")),
        Contact("c-8", "张三",   "工会",     listOf("138 0000 1111")),
    )

    // 行业层 — 同行业其它组织 (§5.1). Organization starts with each unit's name; intentionally tiny
    // vs. the real 万-级 layer.
    val industryTier: List<Contact> = listOf(
        Contact("r-1", "张雨欣", "友商集团 / 市场部",       listOf("139 8888 0000")),
        Contact("r-2", "李紫张", "示例物流 / 运营",         listOf("188 7777 3322")),
        Contact("r-3", "陈六",   "友商集团 / 示例科技子公司", listOf("139 5555 0000")),
    )

    val tierReady: Pair<TierState, TierState> = TierState(
        tier = Tier.Direct,
        url = "https://contacts.example.cn/directory/v1?tier=direct&t=eyJhbGciOiJI…",
        records = 482,
        added = 3,
        removed = 1,
        lastSyncRelative = "3 小时前",
        lastSyncAbsolute = "2026-05-20 06:12:44",
    ) to TierState(
        tier = Tier.Industry,
        url = "https://contacts.example.cn/directory/v1?tier=industry&t=eyJhbGciOiJ…",
        records = 14_820,
        added = 0,
        removed = 0,
        lastSyncRelative = "昨天",
        lastSyncAbsolute = "2026-05-19 09:01:10",
    )
}
