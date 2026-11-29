package com.offcalls.data

/**
 * Pre-match filtering for the screening service (PRD §5.4): calls we must never annotate.
 * Pure + deterministic → unit-tested.
 *
 * Note on 自拨给本机号码: detecting the device's own number needs `READ_PHONE_NUMBERS`, which §6.4
 * bars, so self-calls aren't filtered here (benign: one's own number is rarely in a colleague
 * directory, so it simply won't match → no notification anyway).
 */
object CallFilter {

    /** CN emergency / service short codes — never identify or annotate (PRD §5.4). */
    val EMERGENCY: Set<String> = setOf("110", "119", "120", "122", "999")

    fun isEmergency(numberRaw: String?): Boolean {
        if (numberRaw.isNullOrBlank()) return false
        return numberRaw.filter { it.isDigit() } in EMERGENCY
    }

    /** True when the call must not be identified at all (empty / blank / emergency). */
    fun shouldSkip(numberRaw: String?): Boolean =
        numberRaw.isNullOrBlank() || isEmergency(numberRaw)
}
