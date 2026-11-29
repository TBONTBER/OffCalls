package com.offcalls.service

import org.junit.Assert.assertEquals
import org.junit.Test

/** Spec for [CallTiming] — the debug-only stage timing line of one screened call (测试清单 G3). */
class CallTimingTest {

    private fun ms(x: Double) = (x * 1_000_000).toLong()   // → nanos

    @Test
    fun `splits queue, lookup and the whole screen-to-notify span`() {
        val line = CallTiming.line(
            screenNs = ms(1000.0), lookupStartNs = ms(1001.2), lookupEndNs = ms(1004.7), doneNs = ms(1006.0),
            processAgeMs = 12_345, posted = true,
        )
        assertEquals("timing: queue=1.2ms lookup=3.5ms onScreenCall→notify=6.0ms (procAge=12345ms)", line)
    }

    @Test
    fun `a hit whose post was skipped (notifications off) is a done sample, not a notify one`() {
        val line = CallTiming.line(ms(0.0), ms(0.4), ms(1.0), ms(1.3), processAgeMs = 9_000, posted = false)
        assertEquals("timing: queue=0.4ms lookup=0.6ms onScreenCall→done=1.3ms (procAge=9000ms)", line)
    }

    @Test
    fun `a miss reports the span up to the decision, not a notify`() {
        val line = CallTiming.line(ms(0.0), ms(0.5), ms(2.0), ms(2.1), processAgeMs = 80, posted = false)
        assertEquals("timing: queue=0.5ms lookup=1.5ms onScreenCall→done=2.1ms (procAge=80ms)", line)
    }
}
