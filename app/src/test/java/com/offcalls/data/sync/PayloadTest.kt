package com.offcalls.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.DigestInputStream
import java.util.zip.GZIPOutputStream

/** Spec for the body plumbing: size cap after decompression, gzip sniffing, digest. */
class PayloadTest {

    private fun gzip(s: String): ByteArray =
        ByteArrayOutputStream().also { GZIPOutputStream(it).use { g -> g.write(s.toByteArray()) } }.toByteArray()

    @Test
    fun `plain body passes through unchanged`() {
        assertEquals("""{"a":1}""", Payload.open("""{"a":1}""".byteInputStream(), 100).readBytes().decodeToString())
    }

    @Test
    fun `gzip body is detected by magic and decompressed`() {
        assertEquals("hello 号码簿", Payload.open(gzip("hello 号码簿").inputStream(), 100).readBytes().decodeToString())
    }

    @Test(expected = PayloadTooLargeException::class)
    fun `oversized plain body is cut off`() {
        Payload.open(ByteArray(2_000).inputStream(), 1_000).readBytes()
    }

    @Test
    fun `a gzip bomb is capped on the decompressed size`() {
        val bomb = gzip("0".repeat(5_000_000))
        assertTrue(bomb.size < 100_000)   // tiny on the wire…
        val thrown = runCatching { Payload.open(bomb.inputStream(), 1_000_000).readBytes() }.exceptionOrNull()
        assertTrue(thrown is PayloadTooLargeException)   // …but stopped at 1 MB inflated
    }

    @Test
    fun `body exactly at the cap is accepted`() {
        assertEquals(1_000, Payload.open(ByteArray(1_000).inputStream(), 1_000).readBytes().size)
    }

    @Test
    fun `sha256 hex of the drained stream`() {
        val d = DigestInputStream("abc".byteInputStream(), Payload.sha256())
        Payload.drain(d)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Payload.hex(d.messageDigest.digest()))
    }
}
