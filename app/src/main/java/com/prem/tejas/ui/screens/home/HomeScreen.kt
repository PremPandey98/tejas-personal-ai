package com.prem.tejas.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    onDashboardDestinationClick: (HomeDashboardDestination) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onAssistantSuggestionClick: (String) -> Unit = { onAssistantClick() },
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LazyColumn(
        state = listState,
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
                showSuggestions = uiState.allowAssistantSuggestions,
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
                summary = uiState.today,
                onDestinationClick = onDashboardDestinationClick
            )
        }
        item(key = "device_status_preview") {
            DeviceStatusPreview(
                deviceSummary = uiState.device,
                onDestinationClick = onDashboardDestinationClick
            )
        }
    }
}
