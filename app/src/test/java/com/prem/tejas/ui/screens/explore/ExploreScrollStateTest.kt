package com.prem.tejas.ui.screens.explore

import androidx.compose.foundation.lazy.LazyListState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreScrollStateTest {

    @Test
    fun `explore categories and modules have unique stable keys for scroll restoration`() {
        val categoryIds = ExploreSampleData.categories.map { it.id }
        assertEquals(categoryIds.distinct().size, categoryIds.size)
        assertTrue(categoryIds.isNotEmpty())

        val moduleIds = ExploreSampleData.categories.flatMap { cat -> cat.modules.map { it.id } }
        assertEquals(moduleIds.distinct().size, moduleIds.size)
    }

    @Test
    fun `lazyListState preserves exact firstVisibleItemIndex and scrollOffset`() {
        val state = LazyListState(firstVisibleItemIndex = 3, firstVisibleItemScrollOffset = 148)
        assertEquals(3, state.firstVisibleItemIndex)
        assertEquals(148, state.firstVisibleItemScrollOffset)
    }
}

