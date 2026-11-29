package com.offcalls.data.sync

import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * A response body exceeded its byte budget (counted **after** decompression, so a gzip bomb is
 * caught too). Deliberately not an IOException: it must not be retried as a network blip.
 */
class PayloadTooLargeException(val limit: Long) : RuntimeException("payload exceeds $limit bytes")

/** Throws [PayloadTooLargeException] as soon as more than [maxBytes] have been read. */
class LimitedInputStream(input: InputStream, private val maxBytes: Long) : FilterInputStream(input) {
    private var count = 0L

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) charge(1)
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0) charge(n.toLong())
        return n
    }

    override fun skip(n: Long): Long = super.skip(n).also { if (it > 0) charge(it) }

    private fun charge(n: Long) {
        count += n
        if (count > maxBytes) throw PayloadTooLargeException(maxBytes)
    }
}

/**
 * Body-stream plumbing shared by the fetcher and the sync engine. Pure JVM → unit-tested.
 * Bodies are streamed straight into the parser — never buffered into one big String (§10).
 */
object Payload {

    /** Root document (v1 single file or v2 manifest). */
    const val ROOT_MAX_BYTES = 8L * 1024 * 1024
    /** One v2 shard (≈ 4–5k contacts at ~130 B each, with headroom). */
    const val SHARD_MAX_BYTES = 4L * 1024 * 1024

    /**
     * Wrap a raw response body: transparently gunzip a `.gz` file served without
     * `Content-Encoding` (detected by the 1f 8b magic; the platform only undoes Content-Encoding),
     * then cap the decompressed size at [maxBytes].
     */
    fun open(raw: InputStream, maxBytes: Long): InputStream {
        val buffered = BufferedInputStream(raw)
        buffered.mark(2)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        val body = if (b0 == 0x1f && b1 == 0x8b) GZIPInputStream(buffered) else buffered
        return LimitedInputStream(body, maxBytes)
    }

    /** Read [input] to EOF (so a digest wrapped around it covers trailing whitespace too). */
    fun drain(input: InputStream) {
        val buf = ByteArray(8 * 1024)
        while (input.read(buf) >= 0) { /* discard */ }
    }

    fun sha256(): MessageDigest = MessageDigest.getInstance("SHA-256")

    fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (b in bytes) {
            val v = b.toInt() and 0xff
            append(HEX[v ushr 4]); append(HEX[v and 0x0f])
        }
    }

    private const val HEX = "0123456789abcdef"
}
