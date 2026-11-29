package com.offcalls.data.sync

import com.offcalls.util.OffLog
import com.offcalls.data.Contact
import com.offcalls.data.DbContact
import com.offcalls.data.PhoneNormalizer
import com.offcalls.data.Tier
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.InputStream

/**
 * Parses phonebook payloads straight from the response stream (no intermediate String) with the
 * strictness rules of PRD §7.2:
 *   - root `schema_version` 1 → v1 single file (`contacts`); 2 → v2 manifest (`shards`); else reject
 *   - malformed JSON / missing top-level structure → reject ([RootResult.Malformed])
 *   - a contact missing a required field (id / name / ≥1 usable phone) → skip + count,
 *     never fail the whole batch
 *   - a phone with no standardizable key → drop it (keep the contact's other phones)
 *   - empty `contacts` / `shards` → success with 0 (caller treats as "clear this layer")
 *
 * Each phone is normalized exactly once, here; the keys travel with the row as a [DbContact].
 */
@OptIn(ExperimentalSerializationApi::class)
object ContactJsonParser {

    private const val TAG = "OffCalls/Parser"
    const val V1 = 1
    const val V2 = 2
    /** Upper bound on manifest entries (256 is the 100 万 recommendation; this is a sanity cap). */
    const val MAX_SHARDS = 4096

    sealed interface RootResult {
        data class V1Layer(val contacts: List<DbContact>, val skipped: Int) : RootResult
        data class V2Manifest(val shards: List<ShardRef>) : RootResult
        data class VersionMismatch(val got: Int) : RootResult
        data class Malformed(val reason: String) : RootResult
    }

    sealed interface ShardResult {
        data class Success(val contacts: List<DbContact>, val skipped: Int) : ShardResult
        data class Malformed(val reason: String) : ShardResult
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = false }

    @Serializable
    private data class RootDto(
        val schema_version: Int? = null,
        val generated_at: String? = null,
        val contacts: List<ContactDto>? = null,
        val shards: List<ShardDto>? = null,
    )

    @Serializable
    private data class ShardFileDto(val contacts: List<ContactDto>? = null)

    @Serializable
    private data class ShardDto(
        val id: Int? = null,
        val path: String? = null,
        val sha256: String? = null,
        val count: Int? = null,
    )

    @Serializable
    private data class ContactDto(
        val id: String? = null,
        val name: String? = null,
        val organization: String? = null,
        val phones: List<String>? = null,
        val browsable: Boolean? = null,   // §5.8.2 浏览集 declaration; null → resolve by tier
    )

    fun parseRoot(input: InputStream, tier: Tier): RootResult {
        val dto = decode<RootDto>(input) { return RootResult.Malformed(it) }
        val version = dto.schema_version ?: return RootResult.Malformed("missing schema_version")
        return when (version) {
            V1 -> {
                val raw = dto.contacts ?: return RootResult.Malformed("missing contacts array")
                val (contacts, skipped) = convert(raw, tier)
                OffLog.i(TAG, "parsed v1: kept=${contacts.size}, skipped=$skipped")
                RootResult.V1Layer(contacts, skipped)
            }
            V2 -> manifest(dto.shards ?: return RootResult.Malformed("missing shards array"))
            else -> {
                OffLog.w(TAG, "schema_version=$version (supported $V1/$V2) → reject")
                RootResult.VersionMismatch(version)
            }
        }
    }

    /** Test / small-payload convenience. */
    fun parseRoot(raw: String, tier: Tier): RootResult = parseRoot(raw.byteInputStream(), tier)

    fun parseShard(input: InputStream, tier: Tier): ShardResult {
        val dto = decode<ShardFileDto>(input) { return ShardResult.Malformed(it) }
        val raw = dto.contacts ?: return ShardResult.Malformed("missing contacts array")
        val (contacts, skipped) = convert(raw, tier)
        return ShardResult.Success(contacts, skipped)
    }

    /**
     * Decode or bail out via [onMalformed]. Only *format* errors count as malformed; I/O errors and
     * [PayloadTooLargeException] propagate so the fetcher can classify them (retry / too large).
     */
    private inline fun <reified T> decode(input: InputStream, onMalformed: (String) -> Nothing): T =
        try {
            json.decodeFromStream<T>(input)
        } catch (e: SerializationException) {
            safeReason(e).let { OffLog.w(TAG, "malformed payload: $it"); onMalformed(it) }
        } catch (e: IllegalArgumentException) {
            safeReason(e).let { OffLog.w(TAG, "malformed payload: $it"); onMalformed(it) }
        }

    /**
     * Exception type + offset + JSON path only. kotlinx messages append a raw excerpt of the input
     * ("JSON input: …") that can hold names and numbers — never let it reach a log (安卓开发规范 §8).
     */
    internal fun safeReason(e: Throwable): String = buildString {
        val msg = e.message.orEmpty()
        append(e.javaClass.simpleName)
        OFFSET.find(msg)?.let { append(" at offset ").append(it.groupValues[1]) }
        PATH.find(msg)?.let { append(", path ").append(it.groupValues[1]) }
    }

    private fun manifest(raw: List<ShardDto>): RootResult {
        if (raw.size > MAX_SHARDS) return RootResult.Malformed("too many shards (${raw.size} > $MAX_SHARDS)")
        val seen = HashSet<Int>()
        val shards = raw.map { s ->
            val id = s.id?.takeIf { it >= 0 } ?: return RootResult.Malformed("shard id missing/negative")
            if (!seen.add(id)) return RootResult.Malformed("duplicate shard id $id")
            val path = s.path?.takeIf { it.isNotBlank() } ?: return RootResult.Malformed("shard $id: missing path")
            val sha = s.sha256?.lowercase()?.takeIf { SHA256.matches(it) }
                ?: return RootResult.Malformed("shard $id: bad sha256")
            val count = s.count?.takeIf { it >= 0 } ?: return RootResult.Malformed("shard $id: bad count")
            ShardRef(id, path, sha, count)
        }
        OffLog.i(TAG, "parsed v2 manifest: ${shards.size} shards, ${shards.sumOf { it.count.toLong() }} contacts declared")
        return RootResult.V2Manifest(shards)
    }

    private fun convert(raw: List<ContactDto>, tier: Tier): Pair<List<DbContact>, Int> {
        var skipped = 0
        val contacts = ArrayList<DbContact>(raw.size)
        for (c in raw) {
            val id = c.id?.takeIf { it.isNotBlank() }
            val name = c.name?.takeIf { it.isNotBlank() }
            // §7.2 / §5.2.1: keep a phone only if it standardizes to a usable matching key — an
            // E.164 OR a 末7位 (≥7 digits). The normalized form is kept: this is the only pass.
            val usable = (c.phones ?: emptyList())
                .map { PhoneNormalizer.normalize(it) }
                .filter { it.e164 != null || it.last7 != null }
            if (id == null || name == null || usable.isEmpty()) {
                skipped++
                continue
            }
            val contact = Contact(id, name, c.organization.orEmpty(), usable.map { it.raw }, c.browsable)
            contacts.add(DbContact(contact, usable, contact.resolvedBrowsable(tier)))
        }
        return contacts to skipped
    }

    private val SHA256 = Regex("[0-9a-f]{64}")
    private val OFFSET = Regex("""offset (\d+)""")
    private val PATH = Regex("""at path: (\$[^\s]*)""")
}
