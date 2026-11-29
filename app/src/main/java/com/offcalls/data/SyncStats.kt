package com.offcalls.data

/**
 * Sync-time dataset statistics (PRD §5.7.2): the 新增 / 删除 diff by `id`. Diffs run per shard
 * (v2) or per layer (v1, ≤ 8 MB), so the id sets here stay small. Pure + deterministic → unit-tested.
 */
object SyncStats {

    /** Count of [newIds] not in [oldIds] (新增). */
    fun added(oldIds: Set<String>, newIds: Collection<String>): Int = newIds.count { it !in oldIds }

    /** Count of [oldIds] not in [newIds] (删除). */
    fun removed(oldIds: Set<String>, newIds: Set<String>): Int = oldIds.count { it !in newIds }
}
