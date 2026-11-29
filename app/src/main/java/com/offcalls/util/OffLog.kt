package com.offcalls.util

import android.util.Log
import com.offcalls.BuildConfig

/**
 * Thin logging facade over [android.util.Log] with a single severity gate (PRD §6.5.1).
 *
 * [minLevel] defaults from the build type:
 *   - **debug** build   → [Level.VERBOSE]: log everything (rich field debugging)
 *   - **release** build → [Level.ERROR]:   only ERROR reaches logcat (安卓开发规范 §8)
 *
 * Same method shapes as `android.util.Log` (`d/i/w/v/e`), so call sites read the same; the gate
 * just suppresses the actual logcat write below [minLevel]. TAGs stay `OffCalls/<Area>`. Number /
 * URL redaction ([Redact]) is orthogonal and still applies at the call site regardless of level.
 * No `Throwable` overloads on purpose: a stack trace prints the exception message, whose content
 * we can't vouch for — log [Redact.error] instead (安卓开发规范 §8).
 *
 * [minLevel] is a plain mutable field, so a future debug-only toggle can raise/lower it at runtime.
 */
object OffLog {

    /** Ordered by android.util.Log priority constants (VERBOSE=2 … ERROR=6); [NONE] mutes all. */
    enum class Level(val priority: Int) {
        VERBOSE(2), DEBUG(3), INFO(4), WARN(5), ERROR(6), NONE(100)
    }

    @Volatile
    var minLevel: Level = if (BuildConfig.DEBUG) Level.VERBOSE else Level.ERROR

    fun isEnabled(level: Level): Boolean = level.priority >= minLevel.priority

    fun v(tag: String, msg: String) { if (isEnabled(Level.VERBOSE)) Log.v(tag, msg) }
    fun d(tag: String, msg: String) { if (isEnabled(Level.DEBUG)) Log.d(tag, msg) }
    fun i(tag: String, msg: String) { if (isEnabled(Level.INFO)) Log.i(tag, msg) }
    fun w(tag: String, msg: String) { if (isEnabled(Level.WARN)) Log.w(tag, msg) }
    fun e(tag: String, msg: String) { if (isEnabled(Level.ERROR)) Log.e(tag, msg) }
}
