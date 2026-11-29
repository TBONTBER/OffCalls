package com.offcalls.util

import java.net.URI

/**
 * Log redaction helpers (PRD §4.5 / §6.5).
 *
 * Debug logging is intentionally rich for field debugging, but it must never leak:
 *   1. **phonebook-external call numbers** — §4.5 requires zero trace for unmatched calls, so
 *      such numbers are simply *not logged at all* (don't even pass them here);
 *   2. **URL tokens** — §6.5 keeps the (possibly token-bearing) URL in private prefs only.
 *
 * Use [phone] only for *matched* (in-phonebook) numbers, where a masked tail aids debugging
 * without printing PII in full. Use [url] for any URL that reaches logcat.
 */
object Redact {

    /** Mask all but the last 2 digits: "13800001111" → "*********11". "∅" for null/blank. */
    fun phone(raw: String?): String {
        if (raw.isNullOrBlank()) return "∅"
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.isEmpty()    -> "∅"
            digits.length <= 2  -> "*".repeat(digits.length)
            else                -> "*".repeat(digits.length - 2) + digits.takeLast(2)
        }
    }

    /** Drop the query string (where tokens live): "https://host/path?t=secret" → "https://host/path?…". */
    fun url(raw: String?): String {
        if (raw.isNullOrBlank()) return "∅"
        return runCatching {
            val u = URI(raw)
            buildString {
                u.scheme?.let { append(it).append("://") }
                u.host?.let { append(it) }
                if (u.port > 0) append(":").append(u.port)
                u.rawPath?.takeIf { it.isNotEmpty() }?.let { append(it) }
                if (u.rawQuery != null) append("?…")   // a query existed; its value is hidden
            }.ifEmpty { "<url>" }
        }.getOrElse { "<url>" }
    }

    /**
     * Exception type only: "ConnectException". Network messages embed IP addresses — the server's
     * and the device's own LAN IP ("failed to connect to /192.168.… from /192.168.…").
     */
    fun error(t: Throwable): String = t.javaClass.simpleName
}
