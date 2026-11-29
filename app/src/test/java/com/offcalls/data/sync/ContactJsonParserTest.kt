package com.offcalls.data.sync

import com.offcalls.data.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TDD spec for [ContactJsonParser] — PRD §7.1 schema + §7.2 strictness, v1 file + v2 manifest/shard.
 */
class ContactJsonParserTest {

    private fun parse(json: String) = ContactJsonParser.parseRoot(json, Tier.Direct)
    private fun v1(json: String) = parse(json) as ContactJsonParser.RootResult.V1Layer

    @Test
    fun `valid payload parses all contacts`() {
        val json = """
            {
              "schema_version": 1,
              "generated_at": "2026-05-18T10:00:00Z",
              "contacts": [
                {"id":"a","name":"张三","organization":"示例科技/技术中台","phones":["138-0000-1111","010-12345678"]},
                {"id":"b","name":"李四","phones":["138 0000 2222"]}
              ]
            }
        """.trimIndent()
        val r = v1(json)
        assertEquals(2, r.contacts.size)
        assertEquals(0, r.skipped)
        assertEquals("", r.contacts[1].contact.organization)          // organization optional → ""
        assertEquals(listOf("138-0000-1111", "010-12345678"), r.contacts[0].contact.phones)
        assertEquals("+8613800001111", r.contacts[0].phones[0].e164)  // keys normalized once, kept
    }

    @Test
    fun `schema_version mismatch is rejected wholesale`() {
        val r = parse("""{"schema_version":3,"contacts":[]}""")
        assertEquals(ContactJsonParser.RootResult.VersionMismatch(3), r)
    }

    @Test
    fun `missing schema_version is malformed`() {
        val r = parse("""{"contacts":[]}""")
        assertTrue(r is ContactJsonParser.RootResult.Malformed)
    }

    @Test
    fun `non-json input is malformed`() {
        val r = parse("<html>nope</html>")
        assertTrue(r is ContactJsonParser.RootResult.Malformed)
    }

    @Test
    fun `empty contacts array means clear the layer`() {
        val r = v1("""{"schema_version":1,"contacts":[]}""")
        assertTrue(r.contacts.isEmpty())
        assertEquals(0, r.skipped)
    }

    @Test
    fun `contact missing required field is skipped and counted`() {
        val json = """
            {"schema_version":1,"contacts":[
              {"id":"a","name":"张三","phones":["138 0000 1111"]},
              {"id":"b","phones":["138 0000 2222"]},
              {"id":"c","name":"无号","phones":[]}
            ]}
        """.trimIndent()
        val r = v1(json)
        assertEquals(listOf("张三"), r.contacts.map { it.contact.name })
        assertEquals(2, r.skipped)   // b (no name), c (no phones)
    }

    @Test
    fun `garbage phone is dropped but contact kept`() {
        val json = """
            {"schema_version":1,"contacts":[
              {"id":"a","name":"张三","phones":["（无）","138 0000 1111"]}
            ]}
        """.trimIndent()
        val r = v1(json)
        assertEquals(1, r.contacts.size)
        assertEquals(listOf("138 0000 1111"), r.contacts[0].contact.phones)   // 0-digit phone dropped
    }

    @Test
    fun `too-short phone fragment is dropped (no standardizable key)`() {
        val json = """
            {"schema_version":1,"contacts":[
              {"id":"a","name":"张三","phones":["12345","138 0000 1111"]}
            ]}
        """.trimIndent()
        val r = v1(json)
        // "12345" yields neither E.164 nor 末7位 (<7 digits) → dropped; the valid mobile is kept.
        assertEquals(listOf("138 0000 1111"), r.contacts[0].contact.phones)
    }

    @Test
    fun `contact whose phones are all garbage is skipped`() {
        val json = """
            {"schema_version":1,"contacts":[
              {"id":"a","name":"张三","phones":["（无）","tbd"]}
            ]}
        """.trimIndent()
        val r = v1(json)
        assertTrue(r.contacts.isEmpty())
        assertEquals(1, r.skipped)
    }

    @Test
    fun `browsable field is parsed and resolved by tier`() {
        val json = """
            {"schema_version":1,"contacts":[
              {"id":"a","name":"热","phones":["138 0000 1111"],"browsable":true},
              {"id":"b","name":"冷","phones":["138 0000 2222"],"browsable":false},
              {"id":"c","name":"缺省","phones":["138 0000 3333"]}
            ]}
        """.trimIndent()
        val direct = v1(json)
        assertEquals(listOf(true, false, null), direct.contacts.map { it.contact.browsable })
        assertEquals(listOf(true, false, true), direct.contacts.map { it.browsable })     // 直属层 default true
        val industry = ContactJsonParser.parseRoot(json, Tier.Industry) as ContactJsonParser.RootResult.V1Layer
        assertEquals(listOf(true, false, false), industry.contacts.map { it.browsable })  // 行业层 default false
    }

    // ---- v2 manifest ----

    private val sha = "ab".repeat(32)

    @Test
    fun `v2 manifest parses shard refs`() {
        val r = parse("""{"schema_version":2,"shards":[{"id":0,"path":"s/000.json.gz","sha256":"${sha.uppercase()}","count":3}]}""")
        assertEquals(ContactJsonParser.RootResult.V2Manifest(listOf(ShardRef(0, "s/000.json.gz", sha, 3))), r)
    }

    @Test
    fun `v2 manifest with no shards is valid (clears the layer)`() {
        assertEquals(ContactJsonParser.RootResult.V2Manifest(emptyList()), parse("""{"schema_version":2,"shards":[]}"""))
    }

    @Test
    fun `v2 manifest rejects missing shards, bad sha, duplicate ids`() {
        assertTrue(parse("""{"schema_version":2}""") is ContactJsonParser.RootResult.Malformed)
        assertTrue(parse("""{"schema_version":2,"shards":[{"id":0,"path":"a","sha256":"xyz","count":1}]}""")
            is ContactJsonParser.RootResult.Malformed)
        assertTrue(parse("""{"schema_version":2,"shards":[
            {"id":0,"path":"a","sha256":"$sha","count":1},{"id":0,"path":"b","sha256":"$sha","count":1}]}""")
            is ContactJsonParser.RootResult.Malformed)
    }

    @Test
    fun `shard file parses contacts with the v1 skip rules`() {
        val r = ContactJsonParser.parseShard(
            """{"contacts":[{"id":"a","name":"张三","phones":["138 0000 1111"]},{"id":"b","phones":["1"]}]}""".byteInputStream(),
            Tier.Industry,
        ) as ContactJsonParser.ShardResult.Success
        assertEquals(listOf("张三"), r.contacts.map { it.contact.name })
        assertEquals(1, r.skipped)
    }

    @Test
    fun `shard without contacts is malformed`() {
        assertTrue(ContactJsonParser.parseShard("{}".byteInputStream(), Tier.Industry) is ContactJsonParser.ShardResult.Malformed)
    }

    @Test(expected = PayloadTooLargeException::class)
    fun `a size-cap violation propagates instead of looking malformed`() {
        val body = """{"schema_version":1,"contacts":[${List(200) { """{"id":"$it","name":"n","phones":["138 0000 1111"]}""" }.joinToString(",")}]}"""
        ContactJsonParser.parseRoot(Payload.open(body.byteInputStream(), 1_000), Tier.Direct)
    }

    @Test
    fun `malformed reason carries no payload excerpt (安卓开发规范 §8)`() {
        // Broken right after a name + number: kotlinx would quote the surrounding input in its message.
        val r = parse("""{"schema_version":1,"contacts":[{"id":"a","name":"张三丰","phones":["13800001111"] oops}]}""")
            as ContactJsonParser.RootResult.Malformed
        assertTrue(r.reason, "张三丰" !in r.reason && "13800001111" !in r.reason)
        assertTrue(r.reason, r.reason.startsWith("JsonDecodingException"))
        assertTrue(r.reason, "offset" in r.reason)
    }
}
