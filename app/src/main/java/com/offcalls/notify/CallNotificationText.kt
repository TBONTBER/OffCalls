package com.offcalls.notify

import com.offcalls.data.Caller

/**
 * Heads-up wording (PRD §5.3 / §5.2.4) — pure, JVM-tested. The notification only says *who*:
 * no `Offcalls` / `来电` / `拨出` (the header shows the app name, the small icon the direction) and
 * no word for *how* the number matched.
 *
 *   - title: `张三` · `王五 或 赵六` · `王五、赵六 等 5 人` (two names at most → always one line)
 *   - body:  every organization, `；`-joined (the system ellipsizes it collapsed)
 *   - big text (expanded): one organization per line for one caller; `{name} · {orgs}` per caller
 *     otherwise; null when the collapsed form already says it all
 *
 * [callers] are non-empty and pre-sorted by name ([com.offcalls.data.CallMatcher]).
 */
object CallNotificationText {

    private const val SEP = "；"

    fun title(callers: List<Caller>): String = when (callers.size) {
        1 -> callers[0].name
        2 -> "${callers[0].name} 或 ${callers[1].name}"
        else -> "${callers[0].name}、${callers[1].name} 等 ${callers.size} 人"
    }

    fun body(callers: List<Caller>): String =
        callers.flatMap { it.organizations }.distinct().joinToString(SEP)

    fun bigText(callers: List<Caller>): String? =
        if (callers.size == 1) callers[0].organizations.takeIf { it.size > 1 }?.joinToString("\n")
        else callers.joinToString("\n") { c ->
            if (c.organizations.isEmpty()) c.name else "${c.name} · ${c.organizations.joinToString(SEP)}"
        }
}
