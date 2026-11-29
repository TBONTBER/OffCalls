package com.offcalls.service

import android.os.Process
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import com.offcalls.util.OffLog
import com.offcalls.data.CallFilter
import com.offcalls.data.AppData
import com.offcalls.data.CallMatch
import com.offcalls.data.Caller
import androidx.core.app.NotificationCompat
import com.offcalls.notify.CallNotificationHelper
import com.offcalls.util.Redact
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * System-bound on-demand caller-ID service (PRD §5.3 / §5.4 / §6.6).
 *
 * On each screened call: identify the number via [AppData.calls] (号码库 only) and, on a hit,
 * post a heads-up notification. We NEVER reject / silence / block — [respondToCall] always
 * gets a default (allow) response (PRD §5.3.1).
 *
 * Process lifecycle: the system binds this service on demand (§6.6), so identification works
 * even when the app process wasn't already running. After a user force-stop, AOSP Telecom still binds
 * (an explicit bind clears the STOPPED state); some vendor ROMs don't until the app is opened once.
 *
 * Threading: `onScreenCall` arrives on the main thread, but matching queries the 号码库 (Room),
 * so identify + post run on [scope] (IO), which is cancelled in [onDestroy]. Telecom unbinds right
 * after `respondToCall`, so the one identification already launched is started atomically
 * ([ScreeningWork]) and finishes; nothing else outlives the binding (安卓开发规范 §3.3). The notification channel is ensured once in OffCallsApp.onCreate,
 * which always runs before this service in the same process (§5).
 */
class OffCallsScreeningService : CallScreeningService() {

    // Last line of defense: anything thrown while posting is logged, never crashes the process.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            CoroutineExceptionHandler { _, t -> OffLog.e(TAG, "identify failed (${t.javaClass.simpleName})") },
    )

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onScreenCall(callDetails: Call.Details) {
        // Stage timing (测试清单 G3) only when DEBUG logs are on — release never reads the clock here.
        val screenNs = if (OffLog.isEnabled(OffLog.Level.DEBUG)) SystemClock.elapsedRealtimeNanos() else 0L
        val processAgeMs = if (screenNs != 0L) SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() else 0L
        // 1. Always allow the call through, first thing — identification is side-channel only.
        respondToCall(callDetails, CallResponse.Builder().build())

        val number = callDetails.handle?.schemeSpecificPart.orEmpty()
        val outgoing = callDetails.callDirection == Call.Details.DIRECTION_OUTGOING
        // PRD §4.5 / §6.5: never log a raw call number (it may be phonebook-external) — direction only.
        OffLog.d(TAG, "onScreenCall dir=${if (outgoing) "OUT" else "IN"}")

        // PRD §5.4: skip empty / emergency numbers — and never log the number itself.
        if (CallFilter.shouldSkip(number)) {
            OffLog.d(TAG, "skip: empty or emergency number")
            return
        }
        // PRD §5.3.3: dedupe repeated screening of the same call within a short window → post once.
        if (isDuplicateScreening(number)) {
            OffLog.d(TAG, "duplicate screening within window → skip")
            return
        }

        ScreeningWork.launch(scope) { identify(number, outgoing, screenNs, processAgeMs) }
    }

    /** [screenNs] ≠ 0 → log the stage timing ([CallTiming]) once the call is decided. */
    private fun identify(number: String, outgoing: Boolean, screenNs: Long, processAgeMs: Long) {
        val lookupStartNs = if (screenNs != 0L) SystemClock.elapsedRealtimeNanos() else 0L
        // Straight to the 号码库 behind a prefs gate — no start-up work, no repository, no 浏览集
        // (§5.8.3). Errors come back as None (see CallIdentifier).
        val match = AppData.calls.identify(number)
        val lookupEndNs = if (screenNs != 0L) SystemClock.elapsedRealtimeNanos() else 0L
        val posted = when (match) {
            // Phonebook-external → no UI, no notification, and NO number in the log (§4.5 零打扰).
            CallMatch.None -> { OffLog.d(TAG, "no match → no notification (PRD §5.6)"); false }

            is CallMatch.Hit -> {
                OffLog.d(TAG, "matched → ${match.callers.size}人 (${Redact.phone(number)})")
                val redacted = redactedOrNull(match.callers, outgoing)
                val full = CallNotificationHelper.build(this, match.callers, outgoing, publicVersion = redacted)
                post(full, private = redacted != null)
            }
        }
        if (screenNs != 0L) {
            // posted = notify() actually called (a hit with notifications off is a "done" sample, not a notify one)
            OffLog.d(TAG, CallTiming.line(screenNs, lookupStartNs, lookupEndNs, SystemClock.elapsedRealtimeNanos(), processAgeMs, posted))
        }
    }

    /**
     * 锁屏隐私模式 on → the redacted form (一级组织 only), attached as `publicVersion` of a PRIVATE
     * notification: the system picks the lock-screen form itself. Off → null, PRD-original PUBLIC.
     */
    private fun redactedOrNull(callers: List<Caller>, outgoing: Boolean): NotificationCompat.Builder? =
        if (AppData.isLockPrivacy()) CallNotificationHelper.buildRedacted(this, callers, outgoing) else null

    /** @return whether `notify()` was called (see [CallNotificationHelper.post]). */
    private fun post(full: NotificationCompat.Builder, private: Boolean): Boolean {
        OffLog.d(TAG, "post${if (private) " (private + publicVersion)" else ""}")
        return CallNotificationHelper.post(this, full)
    }

    /**
     * Recently-screened numbers, scoped to this service instance (the system binds on demand per
     * call period). A second `onScreenCall` for the *same* call lands within [DEDUP_WINDOW_MS] and
     * is dropped; a genuinely later call (new binding / past the window) is screened normally.
     */
    private val recentByDigits = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun isDuplicateScreening(number: String): Boolean {
        val digits = number.filter { it.isDigit() }
        val now = System.currentTimeMillis()
        recentByDigits.entries.removeIf { now - it.value >= DEDUP_WINDOW_MS }   // bounded (§3.3)
        val prev = recentByDigits.put(digits, now)
        return prev != null && now - prev < DEDUP_WINDOW_MS
    }

    companion object {
        private const val TAG = "OffCalls/Screening"
        private const val DEDUP_WINDOW_MS = 5_000L
    }
}
