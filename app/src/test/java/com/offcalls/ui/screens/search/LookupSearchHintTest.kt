package com.offcalls.ui.screens.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** §5.8.4 capability hint wording for contacts outside the 浏览集. */
class LookupSearchHintTest {

    @Test
    fun `no hint when everything is browsable`() {
        assertNull(LookupSearchHint.text(lookupOnlyDirect = 0, lookupOnlyIndustry = 0))
    }

    @Test
    fun `industry lookup-only`() {
        assertEquals("行业层支持号码与姓名前缀查找", LookupSearchHint.text(lookupOnlyDirect = 0, lookupOnlyIndustry = 5))
    }

    @Test
    fun `some direct contacts lookup-only`() {
        assertEquals("部分直属联系人支持号码与姓名前缀查找", LookupSearchHint.text(lookupOnlyDirect = 3, lookupOnlyIndustry = 0))
    }

    @Test
    fun `both tiers`() {
        assertEquals(
            "行业层、部分直属联系人支持号码与姓名前缀查找",
            LookupSearchHint.text(lookupOnlyDirect = 3, lookupOnlyIndustry = 5),
        )
    }
}
