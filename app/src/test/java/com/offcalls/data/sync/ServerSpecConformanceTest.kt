package com.offcalls.data.sync

import com.offcalls.data.PhoneNormalizer
import com.offcalls.data.Tier
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.security.DigestInputStream

/**
 * Keeps `server-spec/` (the hand-off package for server projects) honest: every fixture in
 * `fixtures/expectations.json` and every vector in `vectors/phones.json` must match what the real
 * parser / normalizer do. A contract change that breaks this test means the spec must change too.
 */
class ServerSpecConformanceTest {

    // Gradle runs unit tests with the module dir (app/) as working directory.
    private val spec = File("../server-spec").takeIf { it.isDirectory } ?: File("server-spec")

    private fun load(path: String): JsonObject = Json.parseToJsonElement(File(spec, path).readText()).jsonObject

    private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.contentOrNull
    private fun JsonObject.ids(key: String) = getValue(key).jsonArray.map { it.jsonPrimitive.content }

    private fun tierOf(case: JsonObject) = if (case.str("tier") == "industry") Tier.Industry else Tier.Direct

    @Test
    fun `fixtures parse exactly as expectations json says`() {
        val cases = load("fixtures/expectations.json").getValue("cases").jsonArray
        assertTrue(cases.isNotEmpty())
        for (c in cases.map { it.jsonObject }) {
            val file = File(spec, "fixtures/" + c.str("file"))
            val tier = tierOf(c)
            val r = file.inputStream().use { ContactJsonParser.parseRoot(it, tier) }
            val label = "${c.str("file")} (${tier.name})"
            when (c.str("result")) {
                "malformed" -> assertTrue("$label → $r", r is ContactJsonParser.RootResult.Malformed)
                "version_mismatch" ->
                    assertEquals(label, ContactJsonParser.RootResult.VersionMismatch(c.getValue("got").jsonPrimitive.int), r)
                "v1" -> {
                    val v1 = r as? ContactJsonParser.RootResult.V1Layer ?: return fail("$label → $r")
                    assertEquals(label, c.ids("kept_ids"), v1.contacts.map { it.contact.id })
                    assertEquals(label, c.getValue("skipped").jsonPrimitive.int, v1.skipped)
                    assertEquals(label, c.getValue("browsable").jsonPrimitive.int, v1.contacts.count { it.browsable })
                }
                "v2" -> checkManifest(label, file, r, c.getValue("shards") as JsonArray, tier)
                else -> fail("$label: unknown result ${c.str("result")}")
            }
        }
    }

    private fun checkManifest(label: String, manifest: File, r: ContactJsonParser.RootResult, want: JsonArray, tier: Tier) {
        val m = r as? ContactJsonParser.RootResult.V2Manifest ?: return fail("$label → $r")
        assertEquals(label, want.map { it.jsonObject.getValue("id").jsonPrimitive.int }, m.shards.map { it.id })
        for ((ref, w) in m.shards.zip(want.map { it.jsonObject })) {
            val shardLabel = "$label shard ${ref.id}"
            // Same pipeline as SyncEngine: gunzip by magic, sha256 over the decompressed bytes.
            val (res, sha) = File(manifest.parentFile, ref.path).inputStream().use { raw ->
                val digest = DigestInputStream(Payload.open(raw, Payload.SHARD_MAX_BYTES), Payload.sha256())
                val parsed = ContactJsonParser.parseShard(digest, tier)
                Payload.drain(digest)
                parsed to Payload.hex(digest.messageDigest.digest())
            }
            assertEquals("$shardLabel sha256", ref.sha256, sha)
            val ok = res as? ContactJsonParser.ShardResult.Success ?: return fail("$shardLabel → $res")
            assertEquals(shardLabel, w.ids("kept_ids"), ok.contacts.map { it.contact.id })
            assertEquals(shardLabel, w.getValue("skipped").jsonPrimitive.int, ok.skipped)
            assertEquals(shardLabel, w.getValue("browsable").jsonPrimitive.int, ok.contacts.count { it.browsable })
            assertEquals("$shardLabel count", ref.count, ok.contacts.size + ok.skipped)
        }
    }

    @Test
    fun `phone vectors match PhoneNormalizer`() {
        val vectors = load("vectors/phones.json").getValue("vectors").jsonArray.map { it.jsonObject }
        assertTrue(vectors.isNotEmpty())
        for (v in vectors) {
            val input = v.str("input")!!
            val n = PhoneNormalizer.normalize(input)
            assertEquals("e164 of '$input'", v.str("e164"), n.e164)
            assertEquals("last7 of '$input'", v.str("last7"), n.last7)
            assertEquals("usable of '$input'", v.getValue("usable").jsonPrimitive.boolean, n.e164 != null || n.last7 != null)
        }
    }
}
