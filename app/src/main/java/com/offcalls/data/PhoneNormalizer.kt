package com.offcalls.data

import com.google.i18n.phonenumbers.PhoneNumberUtil

/**
 * Normalized phone keys for matching (PRD §5.2.1).
 *
 * @property raw    the original display string, e.g. "138 0000 1111"
 * @property e164   E.164 form ("+8613800001111") or null when unparseable/invalid
 * @property last7  last 7 digits ("0001111") or null when fewer than 7 digits —
 *                  invariant across country-code / trunk-prefix variants, so it's
 *                  computed purely from the digit string
 * @property digits all digits of the main number (extension stripped), for substring search
 */
data class NormalizedPhone(
    val raw: String,
    val e164: String?,
    val last7: String?,
    val digits: String,
)

/**
 * Wraps libphonenumber with region = CN hard-wired (PRD §1.5 decision).
 *
 * Used both at ingest (build indexes per contact phone) and at query time (normalize the
 * incoming/search number the same way). Pure + deterministic → unit-tested on the JVM.
 */
object PhoneNormalizer {

    private const val REGION = "CN"
    private const val CN_CC = "86"

    private val util: PhoneNumberUtil by lazy { PhoneNumberUtil.getInstance() }

    /** Strip everything that isn't a digit. */
    fun digitsOnly(s: String): String = buildString {
        for (ch in s) if (ch in '0'..'9') append(ch)
    }

    /**
     * Cut off a Chinese-style extension ("转 8888") and the common ASCII markers, so the
     * main-number keys ignore the extension (PRD §5.2.1: 分机视为同一主号).
     */
    private fun stripExtension(raw: String): String {
        var s = raw
        for (marker in listOf("转", "ext", "EXT", "Ext", "#")) {
            val i = s.indexOf(marker)
            if (i >= 0) s = s.substring(0, i)
        }
        return s.trim()
    }

    /** A trailing "-<1..5 digits>" extension candidate (PRD §5.2.1: `-` 后位数 ≤ 5). */
    private val DASH_EXT = Regex("""(.*\d)\s*-\s*(\d{1,5})""")

    /**
     * Strip a trailing dash extension (PRD §5.2.1) — but **only when removing it turns an
     * otherwise-invalid number into a valid one**. This is the safe rule: normal mobile formatting
     * like "138-0000-1111" is already valid (libphonenumber ignores the dashes), so it's left
     * intact, while a real "<完整号码>-<分机>" such as "010-12345678-123" gets the 分机 cut.
     */
    private fun stripDashExtension(s: String): String {
        val m = DASH_EXT.matchEntire(s) ?: return s
        if (isValidCn(s)) return s                       // full string valid → trailing group isn't an ext
        val head = m.groupValues[1].trim()
        return if (isValidCn(head)) head else s          // stripping yields a valid number → it was an ext
    }

    private fun isValidCn(s: String): Boolean =
        runCatching { util.isValidNumber(util.parse(s, REGION)) }.getOrDefault(false)

    fun normalize(raw: String): NormalizedPhone {
        val main = stripDashExtension(stripExtension(raw))
        val digits = digitsOnly(main)
        val last7 = if (digits.length >= 7) digits.takeLast(7) else null
        val e164 = parseE164(main, digits)
        // No number logging here: normalize() also runs on the call/query path, and PRD §4.5 forbids
        // logging phonebook-external numbers at all (even a masked tail).
        return NormalizedPhone(raw = raw, e164 = e164, last7 = last7, digits = digits)
    }

    private fun parseE164(main: String, digits: String): String? {
        // First attempt: parse as a CN number.
        runCatching {
            val parsed = util.parse(main, REGION)
            if (util.isValidNumber(parsed)) {
                return util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)
            }
        }   // parse failures are expected for non-standard formats; swallowed (no number logging, §4.5)

        // Fallback: a country-coded string without '+' (e.g. "8613800001111").
        if (digits.length == 13 && digits.startsWith(CN_CC)) {
            runCatching {
                val parsed = util.parse("+$digits", /* defaultRegion = */ null)
                if (util.isValidNumber(parsed)) {
                    return util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)
                }
            }   // swallow; see above
        }
        return null
    }
}
