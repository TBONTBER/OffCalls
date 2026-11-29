package com.offcalls.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.offcalls.ScriptedFetcher
import com.offcalls.TestPayloads.contact
import com.offcalls.TestPayloads.manifest
import com.offcalls.TestPayloads.shard
import com.offcalls.TestPayloads.v1
import com.offcalls.data.sync.SyncOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * [AppData] end to end on the device — real 号码库, real SharedPreferences — with a scripted
 * fetcher instead of the network. Covers what the JVM tests can't: the resume URL reaching disk
 * before a sync is cut short, and the global write lock keeping `has_phonebook_v1` honest.
 *
 * Wipes the app's own phonebook + URLs (dedicated AVD only — see 安卓开发规范 §10).
 */
@RunWith(AndroidJUnit4::class)
class AppDataSyncTest {

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val a = "https://a.test/pb.json"
    private val b = "https://b.test/pb.json"
    private fun shardUrl(root: String, i: Int) = root.substringBeforeLast('/') + "/s/$i.json"

    private val s0 = shard(contact("i0", "张一", "139 0000 0001"), contact("i1", "张二", "139 0000 0002"))
    private val s1 = shard(contact("i2", "张三", "139 0000 0003"))

    private fun init(vararg routes: Pair<String, () -> String?>) = AppData.init(ctx, ScriptedFetcher(routes.toMap()))

    private fun clearAll() = runBlocking { Tier.entries.forEach { AppData.clear(it) } }

    @Before fun setUp() { init(); clearAll() }
    @After fun tearDown() { init(); clearAll() }

    /** The URL as committed to disk — not the in-process SharedPreferences cache. */
    private fun urlOnDisk(tier: Tier): String? {
        val xml = File(ctx.dataDir, "shared_prefs/offcalls.xml").takeIf { it.exists() }?.readText() ?: return null
        val key = "url_${tier.name.lowercase()}_v1"
        return Regex("""<string name="$key">([^<]*)</string>""").find(xml)?.groupValues?.get(1)
    }

    /** Sync that stops right after shard 0 committed, the way a leaving ViewModel does. */
    private fun syncCancelledAfterFirstShard(tier: Tier, url: String) = runBlocking {
        try {
            AppData.sync(tier, url) { p -> if (p.done == 1) throw CancellationException("user left") }
        } catch (_: CancellationException) {}
    }

    @Test fun firstSyncCancelledMidwayKeepsItsUrlOnDiskAndItsRows() {
        init(b to { manifest(listOf(s0, s1)) }, shardUrl(b, 0) to { s0 }, shardUrl(b, 1) to { s1 })
        syncCancelledAfterFirstShard(Tier.Industry, b)

        assertEquals(b, urlOnDisk(Tier.Industry))
        assertTrue(AppData.meta(Tier.Industry)!!.partial)
        assertEquals(2, AppData.meta(Tier.Industry)!!.count)
        assertTrue(AppData.hasPhonebook())
    }

    @Test fun switchingSourceThenCancellingRemembersTheNewSource() {
        init(a to { v1(contact("d0", "王一", "138 0000 0001")) })
        assertTrue(runBlocking { AppData.sync(Tier.Industry, a) } is SyncOutcome.Success)
        assertEquals(a, urlOnDisk(Tier.Industry))

        init(b to { manifest(listOf(s0, s1)) }, shardUrl(b, 0) to { s0 }, shardUrl(b, 1) to { s1 })
        syncCancelledAfterFirstShard(Tier.Industry, b)
        assertEquals(b, urlOnDisk(Tier.Industry))
    }

    @Test fun aSourceThatFailsBeforeWritingNeverReplacesTheWorkingOne() {
        init(a to { v1(contact("d0", "王一", "138 0000 0001")) })
        runBlocking { AppData.sync(Tier.Industry, a) }

        init()   // b → 404
        assertTrue(runBlocking { AppData.sync(Tier.Industry, b) } is SyncOutcome.Failed)
        assertEquals(a, urlOnDisk(Tier.Industry))
        assertEquals(1, AppData.meta(Tier.Industry)!!.count)
    }

    @Test fun clearingOneTierWaitsForTheOtherTiersFirstSyncAndTheCallGateStaysUp() = runBlocking {
        val inFetch = CountDownLatch(1)
        val release = CountDownLatch(1)
        init(
            a to { v1(contact("d0", "王一", "138 0000 0001")) },
            b to { manifest(listOf(s0)) },
            shardUrl(b, 0) to { inFetch.countDown(); release.await(10, TimeUnit.SECONDS); s0 },
        )
        AppData.sync(Tier.Direct, a)                                    // 直属层 has rows
        val sync = async(Dispatchers.IO) { AppData.sync(Tier.Industry, b) }   // 行业层 first sync…
        assertTrue(inFetch.await(10, TimeUnit.SECONDS))                 // …held before its first write
        val clear = async(Dispatchers.IO) { AppData.clear(Tier.Direct) }
        delay(300)
        assertFalse("clear must wait for the running sync", clear.isCompleted)
        assertTrue(AppData.hasPhonebook())

        release.countDown()
        assertTrue(sync.await() is SyncOutcome.Success)
        clear.await()
        assertTrue(AppData.hasPhonebook())                              // 行业层 rows → calls still identified
        assertEquals(0, AppData.meta(Tier.Direct)?.count ?: 0)
        assertEquals(2, AppData.meta(Tier.Industry)!!.count)
    }
}
