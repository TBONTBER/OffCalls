package com.offcalls.data

import java.text.Collator
import java.util.Locale

/**
 * Locale-aware name ordering (PRD §5.2.4 / §5.0.4 / §5.0.10): Chinese names sort by 拼音 via
 * `java.text.Collator` (zh-CN), with `id` as a stable, reproducible tiebreak. Used for the
 * call-notification caller order (the first two lead the title), search-result rows, and org-tree
 * leaf contacts — so all three agree on "name 升序".
 */
object NameOrder {

    // Collator instances aren't thread-safe; give each thread its own (search runs on Default,
    // call-matching on the telecom binder thread, ingest on IO).
    private val collator: ThreadLocal<Collator> =
        ThreadLocal.withInitial { Collator.getInstance(Locale.CHINA) }

    // get() is typed nullable (ThreadLocal.get() can return null in general), but withInitial always
    // supplies a value here → non-null assert is safe and keeps the build warning-free.
    private fun cmp(a: String, b: String): Int = collator.get()!!.compare(a, b)

    /** zh-CN 拼音 order on the display name, `id` as a stable tiebreak. */
    val byContact: Comparator<Contact> = Comparator { a, b ->
        val c = cmp(a.name, b.name)
        if (c != 0) c else a.id.compareTo(b.id)
    }

    val byIndexed: Comparator<IndexedContact> = Comparator { a, b -> byContact.compare(a.contact, b.contact) }

    /** zh-CN 拼音 order on a bare string (e.g. sub-org names). */
    val byString: Comparator<String> = Comparator { a, b -> cmp(a, b) }
}
