package com.offcalls.data.sync

import com.offcalls.data.Contact
import com.offcalls.data.DbContact
import com.offcalls.data.InMemoryPhoneDb
import com.offcalls.data.PhoneDb
import com.offcalls.data.TieredContactRepository
import com.offcalls.data.Tier
import com.offcalls.data.TierMeta
import com.offcalls.data.currentMeta
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

/**
 * TDD spec for [SyncEngine] — PRD §5.1.4 / §7.2 / §7.3 / §7.4:
 *   v1: 200 → parse + 整层替换; 304 → up-to-date; unsupported version → reject; malformed → fail;
 *       5xx / network → retry once then fail (keep old data); 4xx → fail (no retry).
 *   v2: only changed shards are fetched; sha verified; interrupted syncs resume; 浏览集 capped.
 */
class SyncEngineTest {

    private sealed interface Resp {
        data class Body(val text: String, val etag: String? = null, val lastModified: String? = null) : Resp
        data class Status(val result: FetchResult<Nothing>) : Resp
    }

    /** Scriptable fetcher: per-URL queues; bodies go through the real [Payload.open] cap like production. */
    private class FakeFetcher : HttpFetcher {
        val script = HashMap<String, ArrayDeque<Resp>>()
        val calls = ArrayList<String>()
        var lastEtag: String? = null
        var lastModified: String? = null

        fun on(url: String, vararg r: Resp) = apply { script.getOrPut(url) { ArrayDeque() }.addAll(r) }

        override fun <T> fetch(url: String, etag: String?, lastModified: String?, maxBytes: Long, consume: (InputStream) -> T): FetchResult<T> {
            calls += url; lastEtag = etag; this.lastModified = lastModified
            return when (val r = script[url]?.removeFirstOrNull() ?: error("unscripted GET $url")) {
                is Resp.Status -> r.result
                is Resp.Body -> try {
                    FetchResult.Ok(Payload.open(r.text.byteInputStream(), maxBytes).use(consume), r.etag, r.lastModified)
                } catch (e: PayloadTooLargeException) {
                    FetchResult.TooLarge(e.limit)
                }
            }
        }
    }

    private val url = "https://x/pb.json"
    private val src = SyncEngine.sourceOf(url)

    private fun engine(
        db: PhoneDb, fetcher: HttpFetcher, maxBrowsable: Int = SyncEngine.MAX_BROWSABLE, free: Long = Long.MAX_VALUE,
        v1DiffMaxOld: Int = SyncEngine.V1_DIFF_MAX_OLD,
    ) = SyncEngine(fetcher, db, clock = { 9_999L }, sleeper = {}, freeBytes = { free }, maxBrowsable = maxBrowsable,
        v1DiffMaxOld = v1DiffMaxOld)

    private fun contactJson(id: String, name: String = id, phone: String = "138 0000 0000", extra: String = "") =
        """{"id":"$id","name":"$name","organization":"示例科技","phones":["$phone"]$extra}"""

    private fun v1(vararg contacts: String) = """{"schema_version":1,"contacts":[${contacts.joinToString(",")}]}"""
    private fun body(text: String, etag: String? = null, lm: String? = null) = Resp.Body(text, etag, lm)
    private fun status(r: FetchResult<Nothing>) = Resp.Status(r)

    /** Direct-tier rows are browsable by default, so the 浏览集 lists the whole small layer. */
    private fun names(db: PhoneDb, tier: Tier = Tier.Direct) = db.loadBrowsable(tier).map { it.contact.name }

    private fun oldDirect() = InMemoryPhoneDb().seed(Tier.Direct, Contact("a", "旧人", "示例科技", listOf("138 0000 1111")))

    // ================= v1 =================

    @Test
    fun `200 applies full-layer replace and persists meta`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val f = FakeFetcher().on(url, body(v1(contactJson("张三"), contactJson("李四")), etag = "v2"))
        val out = engine(db, f).sync(Tier.Direct, url)
        assertEquals(SyncOutcome.Success(records = 2, skipped = 0, added = 2, removed = 0), out)
        assertEquals(setOf("张三", "李四"), names(db).toSet())
        val meta = db.meta(Tier.Direct)!!
        assertEquals("v2", meta.etag)
        assertEquals(9_999L, meta.lastSyncEpochMs)
        assertEquals(2, meta.count)
        assertEquals(2, meta.browsableCount)
    }

    @Test
    fun `200 reports added and removed vs existing data`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb().seed(Tier.Direct,
            Contact("a", "张三", "示例科技", listOf("138 0000 1111")),
            Contact("b", "李四", "示例科技", listOf("138 0000 2222")))
        val f = FakeFetcher().on(url, body(v1(contactJson("a", "张三"), contactJson("c", "王五")), "v3"))
        val out = engine(db, f).sync(Tier.Direct, url)
        assertEquals(SyncOutcome.Success(records = 2, skipped = 0, added = 1, removed = 1), out)
        assertEquals(1, db.meta(Tier.Direct)!!.added)
        assertEquals(1, db.meta(Tier.Direct)!!.removed)
    }

    @Test
    fun `sends If-None-Match and If-Modified-Since from the stored meta`() = runBlocking<Unit> {
        val ts = "Wed, 21 Oct 2026 07:28:00 GMT"
        val db = InMemoryPhoneDb().apply { saveMeta(Tier.Direct, TierMeta(etag = "old", lastModified = ts, source = src)) }
        val f = FakeFetcher().on(url, status(FetchResult.NotModified))
        engine(db, f).sync(Tier.Direct, url)
        assertEquals("old", f.lastEtag)
        assertEquals(ts, f.lastModified)
    }

    @Test
    fun `validators are never sent to a different URL`() = runBlocking<Unit> {
        val db = oldDirect().apply { saveMeta(Tier.Direct, TierMeta(etag = "same", lastModified = "x", source = src, count = 1)) }
        val other = "https://y/pb.json"
        val f = FakeFetcher().on(other, body(v1(contactJson("新人")), etag = "same"))
        assertTrue(engine(db, f).sync(Tier.Direct, other) is SyncOutcome.Success)
        assertNull(f.lastEtag)
        assertNull(f.lastModified)
        assertEquals(listOf("新人"), names(db))
        assertEquals(SyncEngine.sourceOf(other), db.meta(Tier.Direct)!!.source)
    }

    @Test
    fun `a 200 without validators drops the old ones`() = runBlocking<Unit> {
        val db = oldDirect().apply { saveMeta(Tier.Direct, TierMeta(etag = "old", lastModified = "x", source = src, count = 1)) }
        engine(db, FakeFetcher().on(url, body(v1(contactJson("新人"))))).sync(Tier.Direct, url)
        assertNull(db.meta(Tier.Direct)!!.etag)
        assertNull(db.meta(Tier.Direct)!!.lastModified)
    }

    @Test
    fun `200 persists the Last-Modified validator`() = runBlocking<Unit> {
        val ts = "Wed, 21 Oct 2026 07:28:00 GMT"
        val db = InMemoryPhoneDb()
        engine(db, FakeFetcher().on(url, body(v1(contactJson("张三")), "v2", ts))).sync(Tier.Direct, url)
        assertEquals(ts, db.meta(Tier.Direct)!!.lastModified)
    }

    @Test
    fun `304 keeps contacts and only bumps lastSync`() = runBlocking<Unit> {
        val db = oldDirect().apply { saveMeta(Tier.Direct, TierMeta(etag = "old", source = src, lastSyncEpochMs = 1L, count = 1, added = 4)) }
        val out = engine(db, FakeFetcher().on(url, status(FetchResult.NotModified))).sync(Tier.Direct, url)
        assertEquals(SyncOutcome.UpToDate, out)
        assertEquals(listOf("旧人"), names(db))
        assertEquals(9_999L, db.meta(Tier.Direct)!!.lastSyncEpochMs)
        assertEquals(0, db.meta(Tier.Direct)!!.added)
    }

    @Test
    fun `unsupported version rejects and keeps old data`() = runBlocking<Unit> {
        val db = oldDirect()
        val out = engine(db, FakeFetcher().on(url, body("""{"schema_version":3,"contacts":[]}"""))).sync(Tier.Direct, url)
        assertEquals(SyncOutcome.VersionTooOld(3), out)
        assertEquals(listOf("旧人"), names(db))
    }

    @Test
    fun `malformed body fails and keeps old data`() = runBlocking<Unit> {
        val db = oldDirect()
        val out = engine(db, FakeFetcher().on(url, body("<html/>"))).sync(Tier.Direct, url)
        assertTrue(out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.Schema)
        assertEquals(listOf("旧人"), names(db))
    }

    @Test
    fun `an oversized root body fails as TooLarge and keeps old data`() = runBlocking<Unit> {
        val db = oldDirect()
        val huge = v1(*Array(120_000) { contactJson("id$it", "很长的名字$it") })   // > 8 MB
        val out = engine(db, FakeFetcher().on(url, body(huge))).sync(Tier.Direct, url)
        assertTrue("was $out", out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.TooLarge)
        assertEquals(listOf("旧人"), names(db))
    }

    @Test
    fun `5xx retries once then succeeds`() = runBlocking<Unit> {
        val f = FakeFetcher().on(url, status(FetchResult.HttpError(503)), body(v1(contactJson("张三")), "v1"))
        assertEquals(SyncOutcome.Success(1, 0, 1, 0), engine(InMemoryPhoneDb(), f).sync(Tier.Direct, url))
        assertEquals(2, f.calls.size)
    }

    @Test
    fun `5xx twice fails and keeps old data`() = runBlocking<Unit> {
        val db = oldDirect()
        val f = FakeFetcher().on(url, status(FetchResult.HttpError(500)), status(FetchResult.HttpError(500)))
        val out = engine(db, f).sync(Tier.Direct, url)
        assertTrue(out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.Http5xx)
        assertEquals(2, f.calls.size)
        assertEquals(listOf("旧人"), names(db))
    }

    @Test
    fun `4xx fails without retry`() = runBlocking<Unit> {
        val f = FakeFetcher().on(url, status(FetchResult.HttpError(404)))
        val out = engine(InMemoryPhoneDb(), f).sync(Tier.Direct, url)
        assertTrue(out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.Http4xx)
        assertEquals(1, f.calls.size)
    }

    @Test
    fun `network error retries once then succeeds`() = runBlocking<Unit> {
        val f = FakeFetcher().on(url, status(FetchResult.NetworkError("timeout")), body(v1(contactJson("张三")), "v1"))
        assertEquals(SyncOutcome.Success(1, 0, 1, 0), engine(InMemoryPhoneDb(), f).sync(Tier.Direct, url))
        assertEquals(2, f.calls.size)
    }

    @Test
    fun `empty contacts clears the layer as a success`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb().seed(Tier.Industry, Contact("x", "旧", "金融业", listOf("138 0000 0000")))
        val out = engine(db, FakeFetcher().on(url, body(v1(), "v1"))).sync(Tier.Industry, url)
        assertEquals(SyncOutcome.Success(0, 0, 0, 1), out)     // x is 删除 1
        assertEquals(0, db.count(Tier.Industry))
    }

    @Test
    fun `industry defaults to lookup-only and browsable=true joins the 浏览集`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val payload = v1(
            contactJson("a", "VIP", "138 0000 1111", ""","browsable":true"""),
            contactJson("b", "普通甲", "138 0000 2222"),
            contactJson("c", "普通乙", "138 0000 3333"),
        )
        assertEquals(SyncOutcome.Success(records = 3, skipped = 0, added = 3, removed = 0),
            engine(db, FakeFetcher().on(url, body(payload, "v1"))).sync(Tier.Industry, url))
        assertEquals(listOf("VIP"), db.loadBrowsable(Tier.Industry).map { it.contact.name })
        assertEquals(3, db.count(Tier.Industry))
        assertEquals("普通甲", db.byE164(Tier.Industry, "+8613800002222").single().contact.name)
        assertEquals(1, db.meta(Tier.Industry)!!.browsableCount)
    }

    @Test
    fun `stats span the whole layer`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb().seed(Tier.Industry,
            Contact("o1", "旧一", "金融业", listOf("139 0000 1111")),
            Contact("o2", "旧二", "金融业", listOf("139 0000 2222")))
        val payload = v1(
            contactJson("o1", "旧一", "139 0000 1111"),
            contactJson("n1", "新甲", "010 6000 1111"),
            contactJson("n2", "新乙", "159 0000 1111"),
        )
        val out = engine(db, FakeFetcher().on(url, body(payload, "v1"))).sync(Tier.Industry, url) as SyncOutcome.Success
        assertEquals(3, out.records)
        assertEquals(2, out.added)
        assertEquals(1, out.removed)
    }

    @Test
    fun `the 浏览集 cap demotes the overflow by name order (v1)`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val payload = v1(contactJson("c", "C"), contactJson("a", "A"), contactJson("b", "B"))
        val out = engine(db, FakeFetcher().on(url, body(payload)), maxBrowsable = 2).sync(Tier.Direct, url) as SyncOutcome.Success
        assertEquals(1, out.demoted)
        assertEquals(listOf("A", "B"), db.loadBrowsable(Tier.Direct).map { it.contact.name }.sorted())
        assertEquals(3, db.count(Tier.Direct))   // C still in the 号码库 → still recognized on a call
    }

    @Test
    fun `write failure keeps old data and surfaces Storage`() = runBlocking<Unit> {
        val db = oldDirect().apply { failWrites = { RuntimeException("disk full") } }
        val out = engine(db, FakeFetcher().on(url, body(v1(contactJson("新人")), "v1"))).sync(Tier.Direct, url)
        assertTrue(out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.Storage && !out.partial)
        assertEquals(listOf("旧人"), names(db))
    }

    @Test
    fun `a v1 write that rolls back puts the old meta back`() = runBlocking<Unit> {
        val old = TierMeta(etag = "old", source = src, count = 1, browsableCount = 1)
        val db = oldDirect().apply { saveMeta(Tier.Direct, old) }
        var metaSaves = 0
        val failing = object : PhoneDb by db {
            override fun replaceAll(tier: Tier, contacts: List<DbContact>) = throw RuntimeException("disk full")
            override fun saveMeta(tier: Tier, meta: TierMeta) { metaSaves++; db.saveMeta(tier, meta) }
        }
        val out = engine(failing, FakeFetcher().on(url, body(v1(contactJson("新人")), "v9"))).sync(Tier.Direct, url)
        assertTrue(out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.Storage && !out.partial)
        assertEquals(2, metaSaves)                 // partial marker, then the restore
        assertEquals(old, db.meta(Tier.Direct))
    }

    @Test
    fun `killed after the v1 rows land - the restart sees the rows and refetches`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        var killed: InMemoryPhoneDb? = null
        db.afterRowWrite = { if (killed == null) killed = it.snapshot() }
        engine(db, FakeFetcher().on(url, body(v1(contactJson("张三"), contactJson("李四")), "v1"))).sync(Tier.Direct, url)

        val disk = killed!!                        // the meta save after replaceAll never ran
        assertTrue(disk.meta(Tier.Direct)!!.partial)
        assertEquals(2, disk.currentMeta(Tier.Direct)!!.count)    // → 来电识别 stays on
        val f = FakeFetcher().on(url, body(v1(contactJson("张三"), contactJson("李四")), "v1"))
        assertTrue(engine(disk, f).sync(Tier.Direct, url) is SyncOutcome.Success)
        assertNull(f.lastEtag)
        assertFalse(disk.meta(Tier.Direct)!!.partial)
    }

    @Test
    fun `storage failure reason carries only the exception type, never its message`() = runBlocking<Unit> {
        val db = oldDirect().apply { failWrites = { IllegalStateException("row 张三 13800001111") } }
        val out = engine(db, FakeFetcher().on(url, body(v1(contactJson("新人")), "v1"))).sync(Tier.Direct, url)
        assertEquals("本地写入失败：IllegalStateException", (out as SyncOutcome.Failed).reason)
    }

    @Test
    fun `304 save failure surfaces as Storage`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb().apply {
            saveMeta(Tier.Direct, TierMeta(etag = "old", source = src))
            failWrites = { RuntimeException("disk full") }
        }
        val out = engine(db, FakeFetcher().on(url, status(FetchResult.NotModified))).sync(Tier.Direct, url)
        assertTrue(out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.Storage)
    }

    @Test
    fun `cancel during retry backoff stops the sync without a second fetch`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val f = FakeFetcher().on(url, status(FetchResult.NetworkError("timeout")), body(v1(contactJson("张三")), "v1"))
        // Real (default) sleeper = coroutine delay; a long backoff we cancel in the middle of (安卓开发规范 §3.4).
        val engine = SyncEngine(f, db, clock = { 9_999L }, retryBackoffMs = 60_000L)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { engine.sync(Tier.Direct, url) }
        while (f.calls.isEmpty()) yield()
        job.cancel()
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, f.calls.size)
        assertNull(db.meta(Tier.Direct))
    }

    // ================= v2 =================

    private fun shardJson(vararg contacts: String) = """{"contacts":[${contacts.joinToString(",")}]}"""
    private fun sha(text: String) = Payload.hex(Payload.sha256().digest(text.toByteArray()))
    private fun shardUrl(id: Int) = "https://x/s/$id.json"

    /** Manifest over the given shard bodies; returns the manifest text. */
    private fun manifest(shards: Map<Int, String>) = """{"schema_version":2,"shards":[${
        shards.entries.joinToString(",") { (id, text) ->
            """{"id":$id,"path":"s/$id.json","sha256":"${sha(text)}","count":${text.split("\"id\"").size - 1}}"""
        }
    }]}"""

    private val s0 = shardJson(contactJson("a", "张三", "138 0000 0001"), contactJson("b", "李四", "138 0000 0002"))
    private val s1 = shardJson(contactJson("c", "王五", "138 0000 0003"))
    private val s1b = shardJson(contactJson("c", "王五", "138 0000 0003"), contactJson("d", "赵六", "138 0000 0004"))

    private fun firstSync(db: InMemoryPhoneDb) = runBlocking {
        val f = FakeFetcher()
            .on(url, body(manifest(mapOf(0 to s0, 1 to s1)), etag = "m1"))
            .on(shardUrl(0), body(s0)).on(shardUrl(1), body(s1))
        engine(db, f).sync(Tier.Industry, url)
    }

    @Test
    fun `v2 first sync fetches every shard and commits the manifest etag`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        assertEquals(SyncOutcome.Success(records = 3, skipped = 0, added = 3, removed = 0), firstSync(db))
        assertEquals(3, db.count(Tier.Industry))
        assertEquals("王五", db.byE164(Tier.Industry, "+8613800000003").single().contact.name)
        val meta = db.meta(Tier.Industry)!!
        assertEquals("m1", meta.etag)
        assertEquals(3, meta.count)
        assertFalse(meta.partial)
    }

    @Test
    fun `v2 resync fetches only the changed shard`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        firstSync(db)
        val writesBefore = db.shardWrites
        val f = FakeFetcher()
            .on(url, body(manifest(mapOf(0 to s0, 1 to s1b)), etag = "m2"))
            .on(shardUrl(1), body(s1b))                    // shard 0 unscripted: fetching it would throw
        val out = engine(db, f).sync(Tier.Industry, url)
        assertEquals(SyncOutcome.Success(records = 4, skipped = 0, added = 1, removed = 0), out)
        assertEquals(listOf(url, shardUrl(1)), f.calls)
        assertEquals(1, db.shardWrites - writesBefore)
        assertEquals("m2", db.meta(Tier.Industry)!!.etag)
    }

    @Test
    fun `v2 drops shards that left the manifest`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        firstSync(db)
        val f = FakeFetcher().on(url, body(manifest(mapOf(0 to s0)), etag = "m2"))
        val out = engine(db, f).sync(Tier.Industry, url) as SyncOutcome.Success
        assertEquals(2, out.records)
        assertEquals(1, out.removed)
        assertTrue(db.byE164(Tier.Industry, "+8613800000003").isEmpty())
    }

    @Test
    fun `v2 replaces a previous v1 layer`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb().seed(Tier.Industry, Contact("old", "旧人", "金融业", listOf("139 0000 9999")))
        firstSync(db)
        assertEquals(3, db.count(Tier.Industry))
        assertFalse(PhoneDb.V1_SHARD in db.shardShas(Tier.Industry))
    }

    @Test
    fun `v2 sha mismatch rejects the shard as Integrity`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val f = FakeFetcher()
            .on(url, body(manifest(mapOf(0 to s0)), etag = "m1"))
            .on(shardUrl(0), body(s0.replace("张三", "篡改")))
        val out = engine(db, f).sync(Tier.Industry, url)
        assertTrue(out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.Integrity && !out.partial)
        assertEquals(0, db.count(Tier.Industry))
    }

    @Test
    fun `v2 failure midway is partial, and the next sync resumes with only the remaining shards`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val m = manifest(mapOf(0 to s0, 1 to s1))
        val f1 = FakeFetcher()
            .on(url, body(m, etag = "m1"))
            .on(shardUrl(0), body(s0))
            .on(shardUrl(1), status(FetchResult.HttpError(404)))
        val out = engine(db, f1).sync(Tier.Industry, url)
        assertTrue(out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.Http4xx && out.partial)
        val meta = db.meta(Tier.Industry)!!
        assertTrue(meta.partial)
        assertNull(meta.etag)                // manifest validators NOT committed
        assertEquals(2, meta.count)          // shard 0 landed and is usable for calls already

        val f2 = FakeFetcher().on(url, body(m, etag = "m1")).on(shardUrl(1), body(s1))
        assertTrue(engine(db, f2).sync(Tier.Industry, url) is SyncOutcome.Success)
        assertEquals(listOf(url, shardUrl(1)), f2.calls)   // resumed: shard 0 not refetched
        assertFalse(db.meta(Tier.Industry)!!.partial)
    }

    @Test
    fun `killed after the first shard of a first v2 sync - the restart counts it and resumes`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        var killed: InMemoryPhoneDb? = null
        db.afterRowWrite = { if (killed == null) killed = it.snapshot() }
        firstSync(db)

        val disk = killed!!
        assertTrue(disk.meta(Tier.Industry)!!.partial)
        assertEquals(0, disk.meta(Tier.Industry)!!.count)            // cached count predates the write…
        assertEquals(2, disk.currentMeta(Tier.Industry)!!.count)     // …the live one doesn't
        val m = manifest(mapOf(0 to s0, 1 to s1))
        val f = FakeFetcher().on(url, body(m, etag = "m1")).on(shardUrl(1), body(s1))
        assertTrue(engine(disk, f).sync(Tier.Industry, url) is SyncOutcome.Success)
        assertEquals(listOf(url, shardUrl(1)), f.calls)
        assertEquals(3, disk.currentMeta(Tier.Industry)!!.count)
    }

    @Test
    fun `while partial, the manifest is fetched without validators`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb().apply { saveMeta(Tier.Industry, TierMeta(etag = "m0", lastModified = "x", partial = true, source = src)) }
        val f = FakeFetcher().on(url, body(manifest(emptyMap()), etag = "m1"))
        engine(db, f).sync(Tier.Industry, url)
        assertNull(f.lastEtag)
        assertNull(f.lastModified)
    }

    @Test
    fun `v2 checks free space before writing anything`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val f = FakeFetcher().on(url, body(manifest(mapOf(0 to s0)), etag = "m1"))
        val out = engine(db, f, free = 100).sync(Tier.Industry, url)
        assertTrue(out is SyncOutcome.Failed && out.kind == SyncOutcome.Failed.Kind.Storage)
        assertEquals(listOf(url), f.calls)   // no shard was even downloaded
    }

    @Test
    fun `v2 browsable cap counts rows kept in unchanged shards`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val b0 = shardJson(contactJson("a", "A", "138 0000 0001", ""","browsable":true"""))
        val b1 = shardJson(contactJson("b", "B", "138 0000 0002", ""","browsable":true"""), contactJson("c", "C", "138 0000 0003", ""","browsable":true"""))
        val f1 = FakeFetcher().on(url, body(manifest(mapOf(0 to b0, 1 to b1)))).on(shardUrl(0), body(b0)).on(shardUrl(1), body(b1))
        val out = engine(db, f1, maxBrowsable = 2).sync(Tier.Industry, url) as SyncOutcome.Success
        assertEquals(1, out.demoted)                                    // A (shard 0) + B fit, C demoted
        assertEquals(listOf("A", "B"), db.loadBrowsable(Tier.Industry).map { it.contact.name })
        assertEquals(3, db.count(Tier.Industry))
    }

    @Test
    fun `v2 cancellation between shards records the partial state`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val f = FakeFetcher()
            .on(url, body(manifest(mapOf(0 to s0, 1 to s1)), etag = "m1"))
            .on(shardUrl(0), body(s0)).on(shardUrl(1), body(s1))
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            engine(db, f).sync(Tier.Industry, url) { p ->
                if (p.done == 1) throw kotlinx.coroutines.CancellationException("user left")   // after shard 0
            }
        }
        job.join()
        assertTrue(db.meta(Tier.Industry)!!.partial)
        assertEquals(2, db.count(Tier.Industry))
    }

    @Test
    fun `browsable rows moving across shards - a failure midway never loads past the cap`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val vip = ""","browsable":true"""
        val a1 = shardJson(contactJson("a", "A", "138 0000 0001"), contactJson("b", "B", "138 0000 0002"))
        val b1 = shardJson(contactJson("c", "C", "138 0000 0003", vip), contactJson("d", "D", "138 0000 0004", vip))
        engine(db, FakeFetcher().on(url, body(manifest(mapOf(0 to a1, 1 to b1)))).on(shardUrl(0), body(a1)).on(shardUrl(1), body(b1)),
            maxBrowsable = 2).sync(Tier.Industry, url)
        // Next version: the browsable slots move from shard 1 to shard 0; shard 1 then fails.
        val a2 = shardJson(contactJson("a", "A", "138 0000 0001", vip), contactJson("b", "B", "138 0000 0002", vip))
        val b2 = shardJson(contactJson("c", "C", "138 0000 0003"), contactJson("d", "D", "138 0000 0004"))
        val f = FakeFetcher().on(url, body(manifest(mapOf(0 to a2, 1 to b2))))
            .on(shardUrl(0), body(a2)).on(shardUrl(1), status(FetchResult.HttpError(404)))
        assertTrue((engine(db, f, maxBrowsable = 2).sync(Tier.Industry, url) as SyncOutcome.Failed).partial)

        assertEquals(4, db.currentMeta(Tier.Industry)!!.browsableCount)      // the DB is briefly over…
        val repo = TieredContactRepository(db, maxBrowsable = 2)
        assertEquals(2, repo.orgTree(Tier.Industry)!!.total)                  // …memory never is
        assertEquals("D", repo.search("D").industry.shown.single().contact.name)   // the rest: by prefix
    }

    // ---- onWriteStart: when the tier's resume URL gets persisted ----

    @Test
    fun `onWriteStart fires once, before the first row write, and the rows survive a cancel`() = runBlocking<Unit> {
        val db = InMemoryPhoneDb()
        val f = FakeFetcher()
            .on(url, body(manifest(mapOf(0 to s0, 1 to s1)), etag = "m1"))
            .on(shardUrl(0), body(s0)).on(shardUrl(1), body(s1))
        val rowsAtStart = ArrayList<Int>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            engine(db, f).sync(Tier.Industry, url, onWriteStart = { rowsAtStart += db.count(Tier.Industry) }) { p ->
                if (p.done == 1) throw kotlinx.coroutines.CancellationException("left")   // after shard 0
            }
        }
        job.join()
        assertEquals(listOf(0), rowsAtStart)          // once, and nothing had landed yet
        assertEquals(2, db.count(Tier.Industry))      // shard 0 landed → the remembered URL resumes it
    }

    @Test
    fun `onWriteStart does not fire when nothing is written`() = runBlocking<Unit> {
        var calls = 0
        val other = "https://y/pb.json"
        val db = oldDirect().apply { saveMeta(Tier.Direct, TierMeta(etag = "e", source = src, count = 1)) }
        engine(db, FakeFetcher().on(other, status(FetchResult.HttpError(404)))).sync(Tier.Direct, other, onWriteStart = { calls++ })
        engine(db, FakeFetcher().on(url, status(FetchResult.NotModified))).sync(Tier.Direct, url, onWriteStart = { calls++ })
        engine(db, FakeFetcher().on(other, body(manifest(mapOf(0 to s0)))), free = 1)   // fails the space check
            .sync(Tier.Direct, other, onWriteStart = { calls++ })
        assertEquals(0, calls)
        assertEquals(listOf("旧人"), names(db))
    }

    @Test
    fun `switching URL - onWriteStart fires for the new source right before its rows land`() = runBlocking<Unit> {
        val db = oldDirect().apply { saveMeta(Tier.Direct, TierMeta(etag = "e", source = src, count = 1)) }
        val other = "https://y/pb.json"
        var namesAtStart: List<String>? = null
        engine(db, FakeFetcher().on(other, body(v1(contactJson("新人")))))
            .sync(Tier.Direct, other, onWriteStart = { namesAtStart = names(db) })
        assertEquals(listOf("旧人"), namesAtStart)
        assertEquals(listOf("新人"), names(db))
    }

    @Test
    fun `v1 over a big layer left by a killed v2 sync diffs coarsely, never enumerating the old ids`() = runBlocking<Unit> {
        // What a kill after shard 0 of a first v2 sync leaves: 3 rows landed, cached meta still says 0.
        val base = InMemoryPhoneDb()
        base.replaceShard(Tier.Industry, 0, sha(s0 + s1b), (DbContact.of(Contact("a", "张三", "o", listOf("138 0000 0001")), Tier.Industry)
            .let { listOf(it, it.copy(contact = it.contact.copy(id = "b")), it.copy(contact = it.contact.copy(id = "c"))) }))
        base.saveMeta(Tier.Industry, TierMeta(partial = true, count = 0))
        var idScans = 0
        val db = object : PhoneDb by base {
            override fun idsInShard(tier: Tier, shard: Int): Set<String> { idScans++; return base.idsInShard(tier, shard) }
        }
        val out = engine(db, FakeFetcher().on(url, body(v1(contactJson("新人")))), v1DiffMaxOld = 2)
            .sync(Tier.Industry, url) as SyncOutcome.Success
        assertEquals(0, idScans)               // the live count (3 > 2) decided, not the stale cached 0
        assertEquals(3, out.removed)           // coarse: the whole old layer
        assertEquals(1, out.added)
    }

    @Test
    fun `seeded rows keep their keys without renormalizing`() {
        val row = DbContact.of(Contact("a", "张三", "o", listOf("138 0000 1111")), Tier.Direct)
        assertEquals(listOf("+8613800001111"), row.e164Keys)
    }
}
