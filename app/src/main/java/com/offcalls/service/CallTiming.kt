package com.offcalls.service

import java.util.Locale

/**
 * Debug-only stage timing of one screened call (PRD §6.1 / 测试清单 G3). Pure — the service passes
 * `elapsedRealtimeNanos` marks, and only reads the clock when DEBUG logging is on, so release pays
 * nothing.
 *
 *  - queue   = `onScreenCall` → the IO coroutine starts (dispatch; longer in a cold / just-unfrozen process)
 *  - lookup  = number normalization + 号码库 open (first call in a process) + index point query
 *  - total   = `onScreenCall` → `notify()` returned ([line]'s `posted`), else → decision made
 *              (a miss, or a hit whose post was skipped because notifications are off): only
 *              `→notify` samples count toward the PRD §6.1 latency target
 *  - procAge = process age sampled at `onScreenCall` entry: small ⇒ a cold start (still confirm
 *              cold runs with an explicit force-stop, 测试清单 G3)
 *
 * When the notification actually appears is the system's side — see 测试清单 G3 for measuring it.
 */
object CallTiming {
    fun line(
        screenNs: Long,
        lookupStartNs: Long,
        lookupEndNs: Long,
        doneNs: Long,
        processAgeMs: Long,
        posted: Boolean,
    ): String {
        val total = if (posted) "onScreenCall→notify" else "onScreenCall→done"
        return "timing: queue=${ms(lookupStartNs - screenNs)}ms lookup=${ms(lookupEndNs - lookupStartNs)}ms " +
            "$total=${ms(doneNs - screenNs)}ms (procAge=${processAgeMs}ms)"
    }

    private fun ms(nanos: Long): String = String.format(Locale.ROOT, "%.1f", nanos / 1_000_000.0)
}
