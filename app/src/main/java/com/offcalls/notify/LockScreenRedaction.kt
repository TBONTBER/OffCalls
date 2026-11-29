package com.offcalls.notify

import com.offcalls.data.Caller
import com.offcalls.data.OrgTreeBuilder

/**
 * 锁屏隐私模式 (PRD §5.3.2) — pure, JVM-tested rules for what a call notification may reveal
 * while the device is locked. The redacted form is attached as the notification's `publicVersion`
 * (VISIBILITY_PRIVATE); the system shows it on the lock screen when the user's lock-screen setting
 * hides sensitive content, and the full form once unlocked — no receiver, no re-posting.
 *
 * Like the full form, the redacted title carries no `Offcalls` / `来电` / `拨出`. It shows only the
 * 一级组织 of every organization involved (distinct, `、`-joined) — never a name, never a count.
 */
object LockScreenRedaction {

    const val PLACEHOLDER = "号码簿联系人"
    const val LIFETIME_MS = 60_000L     // same as the notification's auto-dismiss (§5.3)

    /** 一级组织 = first segment of each organization (PRD §5.2.4); none → [PLACEHOLDER]. */
    fun redactedTitle(callers: List<Caller>): String =
        callers.flatMap { it.organizations }
            .mapNotNull { OrgTreeBuilder.segments(it).firstOrNull() }
            .distinct()
            .joinToString("、")
            .ifEmpty { PLACEHOLDER }
}
