package com.prem.tejas.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.prem.tejas.ui.screens.home.components.AssistantCard
import com.prem.tejas.ui.screens.home.components.DeviceStatusPreview
import com.prem.tejas.ui.screens.home.components.GreetingSection
import com.prem.tejas.ui.screens.home.components.HomeHeader
import com.prem.tejas.ui.screens.home.components.QuickActionsSection
import com.prem.tejas.ui.screens.home.components.TodayOverviewSection
import com.prem.tejas.ui.theme.TejasSpacing

@Composable
fun HomeScreen(
    onNotificationClick: () -> Unit,
    onAssistantClick: () -> Unit,
    onQuickActionClick: (QuickActionItem) -> Unit,
    onOverviewMetricClick: (OverviewMetric) -> Unit,
    onDeviceStatusClick: () -> Unit,
    modifier: Modifier = Modifier,
    onAssistantSuggestionClick: (String) -> Unit = { onAssistantClick() }
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = TejasSpacing.screenHorizontal,
            vertical = TejasSpacing.lg
        ),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.sectionGap)
    ) {
        item(key = "header") {
            HomeHeader(onNotificationClick = onNotificationClick)
        }
        item(key = "greeting") {
            GreetingSection()
        }
        item(key = "assistant_card") {
            AssistantCard(
                onClick = onAssistantClick,
                onSuggestionClick = onAssistantSuggestionClick
            )
        }
        item(key = "quick_actions") {
            QuickActionsSection(
                actions = HomeSampleData.quickActions,
                onActionClick = onQuickActionClick
            )
        }
        item(key = "today_overview") {
            TodayOverviewSection(
                metrics = HomeSampleData.todayOverview,
                onMetricClick = onOverviewMetricClick
            )
        }
        item(key = "device_status_preview") {
            DeviceStatusPreview(
                metrics = HomeSampleData.deviceStatusSample,
                onClick = onDeviceStatusClick
            )
        }
    }
}

