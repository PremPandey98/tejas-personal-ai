package com.prem.tejas.ui.screens.home

import androidx.compose.foundation.lazy.LazyListState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScrollStateTest {

    @Test
    fun `home quick actions have unique stable ids for scroll restoration`() {
        val actionIds = HomeSampleData.quickActions.map { it.id }
        assertEquals(actionIds.distinct().size, actionIds.size)
        assertTrue(actionIds.isNotEmpty())
    }

    @Test
    fun `home dashboard destinations have unique route titles`() {
        val routeTitles = HomeDashboardDestination.entries.map { it.routeTitle }
        assertEquals(routeTitles.distinct().size, routeTitles.size)
    }

    @Test
    fun `lazyListState preserves exact firstVisibleItemIndex and scrollOffset`() {
        val state = LazyListState(firstVisibleItemIndex = 4, firstVisibleItemScrollOffset = 216)
        assertEquals(4, state.firstVisibleItemIndex)
        assertEquals(216, state.firstVisibleItemScrollOffset)
    }
}

