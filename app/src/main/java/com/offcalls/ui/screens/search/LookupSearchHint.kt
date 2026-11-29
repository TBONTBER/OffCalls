package com.offcalls.ui.screens.search

/**
 * The §5.8.4 capability hint. Contacts outside the 浏览集 answer only number reverse-lookup +
 * name-prefix (not arbitrary substring / org), so when a tier holds such contacts we tell the user
 * — otherwise an org-substring search that quietly skips the 行业层 looks like a bug. Null when the
 * whole phonebook is browsable. Pure → unit-tested.
 */
internal object LookupSearchHint {

    fun text(lookupOnlyDirect: Int, lookupOnlyIndustry: Int): String? {
        val tiers = buildList {
            if (lookupOnlyIndustry > 0) add("行业层")
            if (lookupOnlyDirect > 0) add("部分直属联系人")
        }
        return if (tiers.isEmpty()) null else "${tiers.joinToString("、")}支持号码与姓名前缀查找"
    }
}
