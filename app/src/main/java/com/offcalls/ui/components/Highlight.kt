package com.offcalls.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.offcalls.data.PhoneNormalizer
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Mirrors `design-v4/project/search.jsx` `Hl` helper.
 *
 * Supports **multi-token** highlighting. The query is whitespace-split, and every
 * non-empty token substring (case-insensitive) gets the accent-tinted `.hit` background
 * (ranges from [highlightRanges]). With [digitAware] (phone pills) digit queries also match
 * across separators and via E.164, the same way the search matched them.
 *
 * v4 deepened the hit styling (chat3 critique #6 — the old tint was too faint on mono
 * digits): background alpha 0.15 → 0.22 (`0x38C45A2E`) plus SemiBold weight. The
 * prototype also adds a 1px accent under-line (`box-shadow: inset 0 -1px`); Compose
 * can't tint a substring's underline independently, so the deeper bg + bold carries
 * the "more visible" intent instead.
 *
 * An empty / null query renders [text] unstyled.
 */
@Composable
fun HighlightedText(
    text: String,
    query: String?,
    style: TextStyle = LocalTextStyle.current,
    color: Color = OffCallsTokens.Ink,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    digitAware: Boolean = false,
) {
    val ranges = remember(text, query, digitAware) { highlightRanges(text, query, digitAware) }
    val annotated: AnnotatedString = buildAnnotatedString {
        var i = 0
        for (r in ranges) {
            append(text.substring(i, r.first))
            withStyle(
                SpanStyle(
                    background = Color(0x38C45A2E),       // accent @ 22% (v4: was 0x26 / 15%)
                    fontWeight = FontWeight.SemiBold,
                ),
            ) {
                append(text.substring(r.first, r.last + 1))
            }
            i = r.last + 1
        }
        append(text.substring(i))
    }
    Text(
        text = annotated,
        style = style,
        color = color,
        modifier = modifier,
        maxLines = maxLines,
        overflow = overflow,
    )
}

/**
 * Character ranges of [text] to highlight for [query], sorted and coalesced. Every token's
 * case-insensitive occurrences count. With [digitAware], each token's digits — and the whole
 * query's digits, so "+86 138 0000 1111" lights up as one number — also match [text]'s digits
 * ignoring separators, and its E.164 digits (mapped back onto the national form, as
 * [phoneMatchFlags] / SearchEngine match). Pure → unit-tested.
 */
internal fun highlightRanges(text: String, query: String?, digitAware: Boolean = false): List<IntRange> {
    val tokens = query?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() } ?: emptyList()
    if (tokens.isEmpty()) return emptyList()
    val hit = BooleanArray(text.length)
    val lower = text.lowercase()
    for (t in tokens.map { it.lowercase() }) {
        forEachOccurrence(lower, t) { s, e -> for (k in s until e) hit[k] = true }
    }
    if (digitAware) markDigitHits(text, tokens, hit)

    val ranges = mutableListOf<IntRange>()
    var k = 0
    while (k < hit.size) {
        if (!hit[k]) { k++; continue }
        val start = k
        while (k < hit.size && hit[k]) k++
        ranges += start until k
    }
    return ranges
}

private fun markDigitHits(text: String, tokens: List<String>, hit: BooleanArray) {
    val pos = text.indices.filter { text[it] in '0'..'9' }        // digit index → char index
    val digits = pos.map { text[it] }.joinToString("")
    // Light every char from the first to the last matched digit, separators included.
    val mark = { s: Int, e: Int -> for (k in pos[s]..pos[e - 1]) hit[k] = true }

    val n = PhoneNormalizer.normalize(text)
    val e164 = n.e164?.let(PhoneNormalizer::digitsOnly)
    // E.164 = country code + the main number minus any trunk 0: align them on their common tail.
    val common = e164?.let { commonSuffixLength(it, n.digits) } ?: 0
    val ccLen = (e164?.length ?: 0) - common
    val shift = n.digits.length - common

    val queries = (tokens + tokens.joinToString("")).map(PhoneNormalizer::digitsOnly).filter { it.isNotEmpty() }.distinct()
    for (q in queries) {
        forEachOccurrence(digits, q, mark)
        if (e164 != null) forEachOccurrence(e164, q) { s, e ->
            val from = maxOf(s, ccLen)                               // the country code has no national digits
            if (from < e) mark(from - ccLen + shift, e - ccLen + shift)
        }
    }
}

private inline fun forEachOccurrence(haystack: String, needle: String, action: (start: Int, end: Int) -> Unit) {
    var i = haystack.indexOf(needle)
    while (i >= 0) {
        action(i, i + needle.length)
        i = haystack.indexOf(needle, i + 1)
    }
}

private fun commonSuffixLength(a: String, b: String): Int {
    var n = 0
    while (n < a.length && n < b.length && a[a.length - 1 - n] == b[b.length - 1 - n]) n++
    return n
}
