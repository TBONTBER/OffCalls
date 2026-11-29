package com.offcalls.data

/** PRD §7.1 schema. `id` is the dedup key. */
data class Contact(
    val id: String,
    val name: String,
    val organization: String,
    val phones: List<String>,
    /**
     * §5.8.2 浏览集 declaration from the backend. `null` = not declared → resolve by tier via
     * [resolvedBrowsable]. Every contact lives in the 号码库 (DB, 来电识别 + 号码反查/姓名前缀);
     * browsable ones are additionally loaded into memory for 任意子串模糊搜索 + 组织树.
     */
    val browsable: Boolean? = null,
) {
    /** §5.8.2 default rule: explicit `browsable` wins; otherwise 直属层→true, 行业层→false. */
    fun resolvedBrowsable(tier: Tier): Boolean = browsable ?: (tier == Tier.Direct)
}

/** Tiers per PRD §2 / §5.1:
 *   - Direct   = 直属层  · 本单位与下级单位的通讯录
 *   - Industry = 行业层  · 同行业组织的通讯录
 *
 * V1 query order differs by use case:
 *   - Inbound call (§5.2): direct tier first, fall through on miss.
 *   - Find page (§5.0.5): both tiers, merge + dedup.
 */
enum class Tier { Direct, Industry }

/**
 * Per-tier UI state for the settings page (one instance for 直属层, one for 行业层). This is the
 * *view model* of a tier — distinct from the persisted [TierMeta] (sync metadata in the 号码库).
 * The ViewModel derives this from the meta + live sync state.
 */
data class TierState(
    val tier: Tier,
    val url: String?,
    val urlError: String? = null,
    val records: Int = 0,
    val added: Int = 0,
    val removed: Int = 0,
    val lastSyncRelative: String? = null,
    val lastSyncAbsolute: String? = null,
    val syncing: SyncPhase? = null,
    /** v2 分片同步进度: shards done / total (0/0 = indeterminate, e.g. v1 or fetching the manifest). */
    val syncDone: Int = 0,
    val syncTotal: Int = 0,
    val error: SyncError? = null,
    /**
     * The last sync stopped midway through a 分片同步 (some shards new, the rest old, §5.8.5) — so the
     * error state must not claim the whole layer is still the old version. Persisted in [TierMeta.partial].
     */
    val partialWrite: Boolean = false,
    /** Transient success/304 note (e.g. "已是最新"), shown ~5s then cleared (PRD §5.7.2). */
    val note: String? = null,
)

/** The three sync stages surfaced as a progress label in the UI (PRD §5.1 "立即同步" states). */
enum class SyncPhase(val label: String) {
    Fetch("拉取"),
    Parse("解析"),
    Write("写入"),
}

/** One progress tick: the current [phase] plus v2 shard progress ([total] = 0 → indeterminate). */
data class SyncProgress(val phase: SyncPhase, val done: Int = 0, val total: Int = 0)

/** A sync failure reduced to a UI-facing category + message. [kind] drives the wording in
 *  [com.offcalls.ui.screens.settings.SettingsStatusText.error] (PRD §5.7.2 / §8 error matrix). */
data class SyncError(val kind: Kind, val text: String) {
    enum class Kind { Network, Http4xx, Http5xx, Schema, Version }
}

/**
 * Permission health, PRD §4.6 / §5.7.1.
 *
 * @property notificationsGranted app-level notifications on (POST_NOTIFICATIONS / 应用通知总开关)
 * @property channel              the 「来电识别」 channel on its own: the user can block it, or lower it
 *                                below HIGH (no heads-up), while the app-level switch stays on
 * @property contactsGranted      READ_CONTACTS. Never used to read contacts: Telecom only hands a call
 *                                from a number saved in 系统通讯录 to a screening app that holds it
 */
data class PermissionHealth(
    val callScreeningGranted: Boolean,
    val notificationsGranted: Boolean,
    val channel: ChannelState = ChannelState.Ok,
    val contactsGranted: Boolean = true,
) {
    /** A notification can be posted at all (app switch on and the channel not blocked). */
    val canNotify: Boolean get() = notificationsGranted && channel != ChannelState.Off

    enum class ChannelState { Ok, NoHeadsUp, Off }
}
