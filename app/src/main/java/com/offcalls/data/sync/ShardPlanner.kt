package com.offcalls.data.sync

import java.net.URI

/** One shard entry of a v2 manifest (接口文档 §3.4). [sha256] is over the *uncompressed* JSON. */
data class ShardRef(val id: Int, val path: String, val sha256: String, val count: Int)

/**
 * Diff between the shards already in the 号码库 and a fresh manifest — the heart of the v2
 * incremental sync. Only [Plan.toFetch] costs traffic / CPU / writes; a sync interrupted midway
 * leaves the finished shards' sha recorded, so the next plan simply excludes them (resume).
 * Pure → unit-tested.
 */
object ShardPlanner {

    data class Plan(
        val toFetch: List<ShardRef>,   // new or changed (sha differs), ordered by id
        val toDrop: List<Int>,         // stored locally but absent from the manifest (incl. a v1 layer)
        val unchanged: List<Int>,      // same sha → untouched
    )

    fun plan(local: Map<Int, String>, manifest: List<ShardRef>): Plan {
        val wanted = manifest.associateBy { it.id }
        val (same, changed) = manifest.partition { local[it.id] == it.sha256 }
        return Plan(
            toFetch = changed.sortedBy { it.id },
            toDrop = local.keys.filter { it !in wanted }.sorted(),
            unchanged = same.map { it.id }.sorted(),
        )
    }

    /**
     * Resolve a shard [path] against the manifest URL. A relative path inherits the manifest's
     * query string when it has none of its own, so a `?token=…` on the configured URL also
     * authorizes the shards (鉴权放 URL, 接口文档 §2.1). Returns null unless the result is https.
     */
    fun resolveUrl(manifestUrl: String, path: String): String? = runCatching {
        val base = URI(manifestUrl)
        val ref = URI(path)
        var resolved = base.resolve(ref)
        if (!ref.isAbsolute && ref.rawQuery == null && base.rawQuery != null) {
            // resolve() drops the base query (and ref has none), so just append it, still encoded.
            resolved = URI(resolved.toString() + "?" + base.rawQuery)
        }
        resolved.toString().takeIf { resolved.scheme.equals("https", ignoreCase = true) }
    }.getOrNull()
}
