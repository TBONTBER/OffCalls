package com.offcalls.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ConnectException

class RedactTest {

    /** P4: a failed sync logged "failed to connect to /192.168.x.x … from /192.168.x.x" — the device's LAN IP. */
    @Test
    fun `error keeps the exception type and drops its message`() {
        val e = ConnectException("failed to connect to /192.168.3.10 (port 8443) from /192.168.3.66 (port 41234)")
        assertEquals("ConnectException", Redact.error(e))
    }
}
