package com.prem.tejas.ui.screens.timeline

import com.prem.tejas.domain.model.TimelineActivityEvent
import com.prem.tejas.domain.model.TimelineCategory
import com.prem.tejas.domain.model.TimelineDateSection
import com.prem.tejas.domain.model.TimelineNavigationTarget

data class TimelineUiState(
    val isLoading: Boolean = true,
    val sections: List<TimelineDateSection> = emptyList(),
    val totalCount: Int = 0,
    val selectedCategory: TimelineCategory? = null
)

sealed interface TimelineUiEvent {
    data class Navigate(val target: TimelineNavigationTarget) : TimelineUiEvent
    data class ShowMessage(val message: String) : TimelineUiEvent
}

fun interface TimelineEventNavigator {
    fun onNavigate(target: TimelineNavigationTarget)
}

