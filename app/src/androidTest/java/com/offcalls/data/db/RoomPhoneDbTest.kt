package com.offcalls.data.db

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.offcalls.data.Contact
import com.offcalls.data.DbContact
import com.offcalls.data.Tier
import com.offcalls.data.TierMeta
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * [RoomPhoneDb] on real SQLite (file-backed → WAL, separate reader / writer connections, as in
 * production). Covers what the JVM `InMemoryPhoneDb` can't: the join-read mapping, and that reads
 * racing shard swaps never see a contact without its phones (one statement = one snapshot).
 * Uses its own `test-phonebook.db`, deleted afterwards.
 */
@RunWith(AndroidJUnit4::class)
class RoomPhoneDbTest {

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: PhoneDatabase
    private lateinit var db: RoomPhoneDb

    @Before fun open() {
        ctx.deleteDatabase(NAME)
        database = Room.databaseBuilder(ctx, PhoneDatabase::class.java, NAME).build()
        db = RoomPhoneDb(database)
    }

    @After fun close() {
        database.close()
        ctx.deleteDatabase(NAME)
    }

    private fun row(id: String, name: String, vararg phones: String, browsable: Boolean = true) =
        DbContact.of(Contact(id, name, "示例科技 / 测试", phones.toList(), browsable), Tier.Industry)

    @Test fun joinReadsReturnEveryPhoneInOrder() {
        db.replaceShard(Tier.Industry, 0, "s0", listOf(
            row("a", "张三", "138 0000 1111", "010 1234 5678", "+86 21 5566 7788"),
            row("b", "张四", "138 0000 2222"),
            row("c", "李五", "138 0000 3333", browsable = false),
        ))
        val a = db.byE164(Tier.Industry, "+8613800001111").single()
        assertEquals(listOf("138 0000 1111", "010 1234 5678", "+86 21 5566 7788"), a.contact.phones)
        assertEquals(3, a.phones.size)
        assertEquals("a", db.byLast7(Tier.Industry, "0001111").single().contact.id)
        assertEquals(listOf("张三", "张四"), db.byNamePrefix(Tier.Industry, "张", 10).map { it.contact.name })
        assertEquals(listOf("张三"), db.byNamePrefix(Tier.Industry, "张", 1).map { it.contact.name })
        assertEquals(listOf("a", "b"), db.loadBrowsable(Tier.Industry).map { it.contact.id })
        assertEquals(listOf("a"), db.loadBrowsable(Tier.Industry, 1).map { it.contact.id })
        assertEquals(3, db.loadBrowsable(Tier.Industry, 1).single().phones.size)   // limit counts contacts, not phones
        assertEquals(3, db.count(Tier.Industry))
        assertEquals(2, db.browsableCount(Tier.Industry))
    }

    @Test fun metaRoundTripsSourceAndPartial() {
        val m = TierMeta(etag = "e", lastModified = "lm", source = "abc", partial = true, count = 3, browsableCount = 2)
        db.saveMeta(Tier.Direct, m)
        assertEquals(m, db.meta(Tier.Direct))
    }

    @Test fun readsRacingShardSwapsNeverSeeAContactWithoutPhones() {
        val n = 300
        val versions = listOf("甲", "乙").map { tag ->
            (0 until n).map { i -> row("id$i", "张$tag%04d".format(i), "138%08d".format(i), "139%08d".format(i)) }
        }
        db.replaceShard(Tier.Industry, 0, "v0", versions[0])

        val stop = AtomicBoolean(false)
        val problems = ConcurrentLinkedQueue<String>()
        var swaps = 0
        val writer = thread {
            while (!stop.get()) {
                swaps++
                db.replaceShard(Tier.Industry, 0, "v${swaps % 2}", versions[swaps % 2])
            }
        }
        var reads = 0
        try {
            val until = System.currentTimeMillis() + 3_000
            while (System.currentTimeMillis() < until) {
                val all = db.loadBrowsable(Tier.Industry)
                if (all.size != n) problems += "loadBrowsable size ${all.size}"
                all.filter { it.phones.size != 2 }.forEach { problems += "loadBrowsable ${it.contact.id} phones=${it.phones.size}" }
                db.byNamePrefix(Tier.Industry, "张", n).filter { it.phones.size != 2 }
                    .forEach { problems += "byNamePrefix ${it.contact.id} phones=${it.phones.size}" }
                db.byE164(Tier.Industry, "+8613800000007").filter { it.phones.size != 2 }
                    .forEach { problems += "byE164 phones=${it.phones.size}" }
                reads++
            }
        } finally {
            // Even if a read throws: stop the writer before @After closes / deletes the DB.
            stop.set(true)
            writer.join()
        }
        assertTrue("too little overlap to mean anything: $reads reads / $swaps swaps", reads > 20 && swaps > 20)
        assertTrue(problems.take(5).joinToString("\n"), problems.isEmpty())
    }

    private companion object {
        const val NAME = "test-phonebook.db"
    }
}
