package com.offcalls.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room schema of the 号码库 (PRD §5.8.5) — sized for ~100 万 contacts, so every column earns its
 * place: tiers are small ints, keys are integers, and nothing is stored twice.
 *
 *  - [ContactEntity] — one row per contact. `name` is NOCASE so the `(tier, name)` index serves the
 *    name-prefix range query; `(tier, shard)` makes a shard swap an index range delete.
 *  - [PhoneEntity]   — one row **per phone**, carrying both matching keys plus the display/search
 *    forms, so neither a call hit nor a 浏览集 load ever re-runs libphonenumber.
 *  - [ShardEntity]   — which shards (and versions) are stored: the resume point of a v2 sync.
 *  - [TierMetaEntity] — per-tier sync metadata, committed next to the data it describes.
 *
 * `tier` = [com.offcalls.data.Tier.ordinal]. The call path only ever runs equality lookups on the
 * `(tier, e164)` / `(tier, last7)` indexes → 2–4 page reads at any size (§6.1 / DoD-5.8-1).
 */
@Entity(
    tableName = "contact",
    indices = [Index(value = ["tier", "shard"]), Index(value = ["tier", "name"]), Index(value = ["tier", "browsable"])],
)
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val tier: Int,
    val shard: Int,
    val contactId: String,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val organization: String,
    val browsable: Boolean,
)

@Entity(
    tableName = "phone",
    indices = [Index(value = ["tier", "e164"]), Index(value = ["tier", "last7"]), Index(value = ["contactRow"])],
)
data class PhoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactRow: Long,
    val tier: Int,
    /** The phone as published (display). */
    val raw: String,
    /** E.164 digits without '+', e.g. 8613800001111 (≤ 15 digits fits a Long). */
    val e164: Long?,
    /** 末7位 as an int (leading zeros restored on read). */
    val last7: Int?,
    /** Main-number digits (extension stripped) for substring search. */
    val digits: String,
)

/**
 * One row of a contact ⟕ phone read ([PhoneDao.JOIN_COLS]): the contact repeated per phone, phone
 * columns null for a contact without phones. Folded back into contacts by `RoomPhoneDb`.
 */
data class ContactPhoneRow(
    val rowId: Long,
    val contactId: String,
    val name: String,
    val organization: String,
    val browsable: Boolean,
    val phoneId: Long?,
    val raw: String?,
    val e164: Long?,
    val last7: Int?,
    val digits: String?,
)

@Entity(tableName = "shard", primaryKeys = ["tier", "shardId"])
data class ShardEntity(
    val tier: Int,
    val shardId: Int,
    val sha256: String,
    val count: Int,
    val browsableCount: Int,
)

@Entity(tableName = "tier_meta")
data class TierMetaEntity(
    @PrimaryKey val tier: Int,
    val etag: String?,
    val lastModified: String?,
    val lastSyncEpochMs: Long?,
    val added: Int,
    val removed: Int,
    val count: Int,
    val browsableCount: Int,
    val partial: Boolean,
    val source: String?,
)
