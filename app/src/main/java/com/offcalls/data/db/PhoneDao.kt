package com.offcalls.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * 号码库 queries (PRD §5.8.3 / §5.8.4). Every read the call / find path issues is an indexed
 * lookup — no table scan, no "load all" (the 浏览集 load is bounded by the browsable cap). Write
 * primitives are composed into transactions by [RoomPhoneDb].
 */
@Dao
interface PhoneDao {

    // ---- lookups ----
    // Each read is ONE statement joining contact → phone: SQLite runs a statement on one snapshot,
    // so a shard swap committing mid-read can't pair old contacts with new phones (a contact with
    // no phones). No transaction needed — in WAL a transaction would queue behind sync writes on
    // the primary connection, stalling the call path; a plain read never waits for a writer.

    @Query(
        "SELECT $JOIN_COLS FROM contact c LEFT JOIN phone p ON p.contactRow = c.rowId " +
            "WHERE c.rowId IN (SELECT contactRow FROM phone WHERE tier = :tier AND e164 = :e164) ORDER BY c.rowId, p.id",
    )
    fun byE164(tier: Int, e164: Long): List<ContactPhoneRow>

    @Query(
        "SELECT $JOIN_COLS FROM contact c LEFT JOIN phone p ON p.contactRow = c.rowId " +
            "WHERE c.rowId IN (SELECT contactRow FROM phone WHERE tier = :tier AND last7 = :last7) ORDER BY c.rowId, p.id",
    )
    fun byLast7(tier: Int, last7: Int): List<ContactPhoneRow>

    /** Range scan on the NOCASE `(tier, name)` index: `lo ≤ name < hi`, first [limit] by name. */
    @Query(
        "SELECT $JOIN_COLS FROM (SELECT * FROM contact WHERE tier = :tier AND name >= :lo AND name < :hi " +
            "ORDER BY name LIMIT :limit) c LEFT JOIN phone p ON p.contactRow = c.rowId " +
            "ORDER BY c.name COLLATE NOCASE, c.rowId, p.id",
    )
    fun byNameRange(tier: Int, lo: String, hi: String, limit: Int): List<ContactPhoneRow>

    /** The first [limit] browsable contacts by rowId, each with its phones. */
    @Query(
        "SELECT $JOIN_COLS FROM (SELECT * FROM contact WHERE tier = :tier AND browsable = 1 " +
            "ORDER BY rowId LIMIT :limit) c LEFT JOIN phone p ON p.contactRow = c.rowId ORDER BY c.rowId, p.id",
    )
    fun browsable(tier: Int, limit: Int): List<ContactPhoneRow>

    // ---- counts / stats ----

    // Summed over the shard table (≤ a few hundred rows), which every shard swap updates in the same
    // transaction → exact, and no index scan over 100 万 contacts.
    @Query("SELECT COALESCE(SUM(count), 0) FROM shard WHERE tier = :tier")
    fun count(tier: Int): Int

    @Query("SELECT COALESCE(SUM(browsableCount), 0) FROM shard WHERE tier = :tier")
    fun browsableCount(tier: Int): Int

    // ---- shards ----

    @Query("SELECT * FROM shard WHERE tier = :tier")
    fun shards(tier: Int): List<ShardEntity>

    @Query("SELECT contactId FROM contact WHERE tier = :tier AND shard = :shard")
    fun idsInShard(tier: Int, shard: Int): List<String>

    @Query("DELETE FROM phone WHERE contactRow IN (SELECT rowId FROM contact WHERE tier = :tier AND shard = :shard)")
    fun deleteShardPhones(tier: Int, shard: Int)

    @Query("DELETE FROM contact WHERE tier = :tier AND shard = :shard")
    fun deleteShardContacts(tier: Int, shard: Int)

    @Query("DELETE FROM shard WHERE tier = :tier AND shardId = :shard")
    fun deleteShardRow(tier: Int, shard: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertShard(row: ShardEntity)

    // ---- bulk insert ----

    @Insert
    fun insertContacts(rows: List<ContactEntity>): List<Long>

    @Insert
    fun insertPhones(rows: List<PhoneEntity>)

    // ---- tier-wide ----

    @Query("DELETE FROM phone WHERE tier = :tier")
    fun clearPhones(tier: Int)

    @Query("DELETE FROM contact WHERE tier = :tier")
    fun clearContacts(tier: Int)

    @Query("DELETE FROM shard WHERE tier = :tier")
    fun clearShards(tier: Int)

    @Query("SELECT * FROM tier_meta WHERE tier = :tier")
    fun meta(tier: Int): TierMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertMeta(row: TierMetaEntity)

    @Query("DELETE FROM tier_meta WHERE tier = :tier")
    fun clearMeta(tier: Int)

    companion object {
        /** Columns of a [ContactPhoneRow]; aliased because `contact` and `phone` share column names. */
        const val JOIN_COLS =
            "c.rowId AS rowId, c.contactId AS contactId, c.name AS name, c.organization AS organization, " +
                "c.browsable AS browsable, p.id AS phoneId, p.raw AS raw, p.e164 AS e164, p.last7 AS last7, p.digits AS digits"
    }
}
