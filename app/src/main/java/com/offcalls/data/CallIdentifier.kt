package com.offcalls.data

import com.offcalls.util.OffLog

/**
 * Everything the call path touches (PRD §5.2 / §5.8.3), kept deliberately minimal:
 *
 *  1. [hasPhonebook] — a cheap flag (one SharedPreferences boolean). False → skip without opening
 *     the DB at all, so a fresh install never creates a database just because the phone rang.
 *  2. [source] — the 号码库 itself (2–4 indexed page reads per rung). No repository, no 浏览集,
 *     no [AppData.ensureReady]: the call path never waits on start-up work, never writes.
 *  3. Any failure (DB can't open, I/O error) → [CallMatch.None], logged at ERROR (kept in release).
 *     Identification is side-channel — the call was already allowed through — so an error must
 *     cost a notification, never the process.
 *
 * The flag may be stale *true* (harmless: an empty 号码库 just answers None) but is kept from going
 * stale *false* — see [AppData.reloadRepository] / [AppData.sync]. Pure → unit-tested.
 */
class CallIdentifier(
    private val hasPhonebook: () -> Boolean,
    private val source: () -> MatchSource,
) {
    fun identify(number: String): CallMatch {
        if (!hasPhonebook()) {
            OffLog.d(TAG, "no phonebook → skip")
            return CallMatch.None
        }
        return try {
            CallMatcher.match(number, source())
        } catch (e: Exception) {
            // Class name only: an exception message could echo query arguments (§4.5 no numbers in logs).
            OffLog.e(TAG, "lookup failed (${e.javaClass.simpleName}) → no notification")
            CallMatch.None
        }
    }

    companion object {
        private const val TAG = "OffCalls/CallId"
    }
}
