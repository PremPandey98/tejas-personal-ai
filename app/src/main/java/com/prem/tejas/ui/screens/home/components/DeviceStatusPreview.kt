package com.prem.tejas.ui.screens.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.DashboardModuleData
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.screens.home.HomeBatteryCardData
import com.prem.tejas.ui.screens.home.HomeDashboardDestination
import com.prem.tejas.ui.screens.home.HomeDeviceSummary
import com.prem.tejas.ui.screens.home.HomeNetworkCardData
import com.prem.tejas.ui.screens.home.HomeUsageCardData
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun DeviceStatusPreview(
    deviceSummary: HomeDeviceSummary,
    onDestinationClick: (HomeDashboardDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TejasSectionHeader(
                title = "Device Status",
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Full dashboard →",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onDestinationClick(HomeDashboardDestination.DEVICE_STATUS) }
                    .padding(horizontal = TejasSpacing.xs, vertical = TejasSpacing.xxs)
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        // Row 1: Battery & Storage
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            BatteryHomeCard(
                state = deviceSummary.battery,
                onClick = { onDestinationClick(HomeDashboardDestination.BATTERY) },
                modifier = Modifier.weight(1f)
            )
            UsageHomeCard(
                title = "Storage",
                icon = Icons.Rounded.SdStorage,
                state = deviceSummary.storage,
                onClick = { onDestinationClick(HomeDashboardDestination.STORAGE) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        // Row 2: Memory & Network
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            UsageHomeCard(
                title = "Memory",
                icon = Icons.Rounded.Memory,
                state = deviceSummary.memory,
                onClick = { onDestinationClick(HomeDashboardDestination.MEMORY) },
                modifier = Modifier.weight(1f)
            )
            NetworkHomeCard(
                state = deviceSummary.network,
                onClick = { onDestinationClick(HomeDashboardDestination.NETWORK) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BatteryHomeCard(
    state: DashboardModuleData<HomeBatteryCardData>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val icon = if ((state as? DashboardModuleData.Available)?.data?.isCharging == true) {
        Icons.Rounded.BatteryChargingFull
    } else {
        Icons.Rounded.BatteryStd
    }

    DeviceMetricShell(
        title = "Battery",
        icon = icon,
        onClick = onClick,
        modifier = modifier
    ) {
        when (state) {
            DashboardModuleData.Loading -> StatusPlaceholder("Loading...")
            is DashboardModuleData.Unavailable -> StatusPlaceholder("Not available")
            is DashboardModuleData.Available -> {
                val b = state.data
                Text(
                    text = b.percentageText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = b.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                MetricProgressBar(progress = b.progress)
            }
        }
    }
}

@Composable
private fun UsageHomeCard(
    title: String,
    icon: ImageVector,
    state: DashboardModuleData<HomeUsageCardData>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    DeviceMetricShell(
        title = title,
        icon = icon,
        onClick = onClick,
        modifier = modifier
    ) {
        when (state) {
            DashboardModuleData.Loading -> StatusPlaceholder("Loading...")
            is DashboardModuleData.Unavailable -> StatusPlaceholder("Not available")
            is DashboardModuleData.Available -> {
                val u = state.data
                Text(
                    text = u.usagePercentText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = u.usedOverTotalText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = u.availableText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                MetricProgressBar(progress = u.progress)
            }
        }
    }
}

@Composable
private fun NetworkHomeCard(
    state: DashboardModuleData<HomeNetworkCardData>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val connected = (state as? DashboardModuleData.Available)?.data?.isConnected == true
    val icon = if (connected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff

    DeviceMetricShell(
        title = "Network",
        icon = icon,
        onClick = onClick,
        modifier = modifier
    ) {
        when (state) {
            DashboardModuleData.Loading -> StatusPlaceholder("Loading...")
            is DashboardModuleData.Unavailable -> StatusPlaceholder("Not available")
            is DashboardModuleData.Available -> {
                val n = state.data
                Text(
                    text = n.statusText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (n.isConnected) colors.accentPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = n.detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                MetricProgressBar(progress = if (n.isConnected) 1f else 0f)
            }
        }
    }
}

@Composable
private fun DeviceMetricShell(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        onClick = onClick,
        modifier = modifier,
        shape = TejasShapeTokens.CardShape,
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(TejasSpacing.xs))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.xs))
        content()
    }
}

@Composable
private fun StatusPlaceholder(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = TejasTheme.colors.textSecondary
    )
}

@Composable
private fun MetricProgressBar(progress: Float) {
    val colors = TejasTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(colors.borderSubtle.copy(alpha = 0.7f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            colors.accentPrimary,
                            colors.accentSecondary
                        )
                    )
                )
        )
    }
}
