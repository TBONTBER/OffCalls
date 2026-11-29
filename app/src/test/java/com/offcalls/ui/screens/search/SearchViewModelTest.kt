package com.offcalls.ui.screens.search

import com.offcalls.data.CallMatch
import com.offcalls.data.Contact
import com.offcalls.data.ContactRepository
import com.offcalls.data.OrgTree
import com.offcalls.data.PermissionHealth
import com.offcalls.data.SearchResults
import com.offcalls.data.InMemoryPhoneDb
import com.offcalls.data.InMemoryContactRepository
import com.offcalls.data.Tier
import com.offcalls.data.TieredContactRepository
import com.offcalls.ui.components.BannerKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TDD spec for [SearchViewModel.compute] — the pure query→state mapping (PRD §5.0).
 *
 * The 150ms debounce + `stateIn` plumbing around it is thin framework glue (validated at
 * runtime); the branching logic that can actually be wrong lives in `compute()`, tested here.
 */
class SearchViewModelTest {

    private val repo = InMemoryContactRepository(
        direct = listOf(
            Contact("d1", "张三", "示例科技 / 技术中台", listOf("138 0000 1111")),
            Contact("d2", "李四", "示例科技 / 财务", listOf("138 0000 2222")),
        ),
        industry = listOf(
            Contact("i1", "张雨欣", "金融业 / 市场部", listOf("139 8888 0000")),
        ),
    )
    private val vm = SearchViewModel(repo = repo)

    @Test
    fun `blank query maps to Idle with both org trees`() {
        val s = vm.compute("")
        assertTrue(s is SearchUiState.Idle)
        s as SearchUiState.Idle
        assertEquals(listOf("示例科技"), s.direct?.root?.children?.map { it.name })
        assertEquals(listOf("金融业"), s.industry?.root?.children?.map { it.name })
    }

    @Test
    fun `name query maps to Results across tiers`() {
        val s = vm.compute("张")
        assertTrue(s is SearchUiState.Results)
        s as SearchUiState.Results
        assertEquals(1, s.results.direct.total)
        assertEquals(1, s.results.industry.total)
    }

    @Test
    fun `number query maps to Results`() {
        val s = vm.compute("138")
        assertTrue(s is SearchUiState.Results)
        s as SearchUiState.Results
        assertEquals(2, s.results.direct.total)
    }

    @Test
    fun `unknown query maps to NoResult carrying the query`() {
        val s = vm.compute("周八")
        assertEquals(SearchUiState.NoResult("周八"), s)
    }

    @Test
    fun `not-ready repository maps to NotSynced`() {
        val empty = SearchViewModel(repo = InMemoryContactRepository(emptyList(), emptyList()))
        assertEquals(SearchUiState.NotSynced, empty.compute("anything"))
        assertEquals(SearchUiState.NotSynced, empty.compute(""))
    }

    // ---- §5.8.4 lookup-only rows in the idle / results states ----

    private fun lookupOnlyRepo() = TieredContactRepository(
        InMemoryPhoneDb().seed(Tier.Industry, Contact("i1", "陈六", "金融业 / 友商", listOf("139 5555 0000"))),
    )

    @Test
    fun `lookup-only tier idle has null trees but carries the capability hint`() {
        val s = SearchViewModel(repo = lookupOnlyRepo()).compute("")
        s as SearchUiState.Idle
        assertNull(s.direct)
        assertNull(s.industry)
        assertEquals("行业层支持号码与姓名前缀查找", s.lookupHint)
    }

    @Test
    fun `results carry the hint whenever lookup-only rows exist`() {
        val repo = TieredContactRepository(
            InMemoryPhoneDb()
                .seed(Tier.Direct, Contact("d1", "张三", "示例科技", listOf("138 0000 1111")))
                .seed(Tier.Industry, Contact("i1", "陈六", "金融业", listOf("139 5555 0000"))),
        )
        val s = SearchViewModel(repo = repo).compute("张")
        s as SearchUiState.Results
        assertEquals("行业层支持号码与姓名前缀查找", s.lookupHint)
    }

    // ---- construction runs on the main thread: it must not touch the 号码库 ----

    /** A ready repository whose data access stands in for Room's main-thread check. */
    private val dbBackedRepo = object : ContactRepository {
        override fun isReady() = true
        override fun count(tier: Tier) = 1
        override fun search(query: String): SearchResults = error("DB access on the main thread")
        override fun orgTree(tier: Tier): OrgTree? = error("DB access on the main thread")
        override fun match(number: String): CallMatch = error("DB access on the main thread")
    }

    @Test
    fun `constructing the VM over a ready repository does no DB work (long-lived process re-open)`() {
        val vm = SearchViewModel(repo = dbBackedRepo)     // used to compute the idle tree right here → crash
        assertEquals(SearchUiState.Loading, vm.uiState.value)
    }

    // ---- health banner: re-read on every resume (A7: back from system settings) ----

    @Test
    fun `refreshHealth replaces the banner — revoking notifications in system settings shows on return`() {
        assertNull(vm.banner.value)                                   // healthy until told otherwise
        vm.refreshHealth(PermissionHealth(callScreeningGranted = true, notificationsGranted = false))
        assertEquals(BannerKind.Warn, vm.banner.value?.kind)
        vm.refreshHealth(PermissionHealth(callScreeningGranted = true, notificationsGranted = true))
        assertNull(vm.banner.value)                                   // re-granted → banner gone
    }
}
