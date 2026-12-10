package com.prem.tejas.ui.screens.network

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.data.network.NetworkMapper
import com.prem.tejas.domain.model.MobileNetworkInfo
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkGeneration
import com.prem.tejas.domain.model.NetworkOverview
import com.prem.tejas.domain.model.NetworkQualityInfo
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.WifiNetworkInfo
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun NetworkScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NetworkViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = TejasTheme.colors

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        val error = uiState.errorMessage
        if (error != null) {
            onShowMessage(error)
            viewModel.dismissError()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        NetworkTopBar(
            onBack = onBack,
            isRefreshing = uiState.isRefreshing,
            onRefresh = viewModel::refresh
        )

        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.accentPrimary)
                }
            }

            uiState.snapshot == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(TejasSpacing.screenHorizontal),
                    contentAlignment = Alignment.Center
                ) {
                    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Network information unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(TejasSpacing.md))
                        TejasPrimaryButton(
                            text = "Retry",
                            onClick = viewModel::refresh
                        )
                    }
                }
            }

            else -> {
                val snapshot = uiState.snapshot!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = TejasSpacing.screenHorizontal,
                        end = TejasSpacing.screenHorizontal,
                        top = TejasSpacing.sm,
                        bottom = TejasSpacing.xxl
                    ),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
                ) {
                    item(key = "network_overview") {
                        NetworkOverviewCard(
                            overview = snapshot.overview,
                            refreshedAtMillis = snapshot.refreshedAtMillis
                        )
                    }

                    item(key = "network_wifi") {
                        WifiInfoCard(wifi = snapshot.wifi)
                    }

                    item(key = "network_mobile") {
                        MobileInfoCard(mobile = snapshot.mobile)
                    }

                    item(key = "network_quality") {
                        NetworkQualityCard(
                            overview = snapshot.overview,
                            quality = snapshot.quality
                        )
                    }

                    item(key = "network_advanced") {
                        AdvancedNetworkCard(
                            snapshot = snapshot,
                            expanded = uiState.isAdvancedExpanded,
                            onToggleExpand = viewModel::toggleAdvancedMetrics
                        )
                    }

                    item(key = "network_privacy_note") {
                        Text(
                            text = "All network diagnostics stay local on-device. Restricted identifiers (such as SSID/BSSID) are never requested via location permissions.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = TejasSpacing.xs)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkTopBar(
    onBack: () -> Unit,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TejasSpacing.screenHorizontal, vertical = TejasSpacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(
                        minWidth = TejasSpacing.minTouchTarget,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Spacer(modifier = Modifier.width(TejasSpacing.md))
            Text(
                text = "Network Intelligence",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Surface(
            shape = CircleShape,
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.borderSubtle)
        ) {
            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh network",
                    tint = colors.accentPrimary
                )
            }
        }
    }
}

@Composable
private fun NetworkOverviewCard(
    overview: NetworkOverview,
    refreshedAtMillis: Long
) {
    val colors = TejasTheme.colors
    val statusColor = when {
        !overview.isConnected -> MaterialTheme.colorScheme.error
        overview.isInternetValidated -> colors.success
        else -> colors.warning
    }
    val statusIcon = when {
        !overview.isConnected -> Icons.Rounded.SignalWifiOff
        overview.isVpnActive -> Icons.Rounded.VpnLock
        overview.connectionType == NetworkConnectionType.WIFI -> Icons.Rounded.Wifi
        overview.connectionType == NetworkConnectionType.CELLULAR -> Icons.Rounded.CellTower
        else -> Icons.Rounded.Public
    }

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = overview.isConnected && overview.isInternetValidated
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Connection Status",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = if (overview.isConnected) "Connected" else "Disconnected",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = statusColor
                )
                Text(
                    text = when {
                        !overview.isConnected -> "No active network"
                        overview.isInternetValidated -> "Internet verified (${overview.connectionType.displayLabel()})"
                        overview.hasInternetCapability -> "Connected, internet not validated"
                        else -> "Local network only (no internet capability)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            Surface(
                shape = CircleShape,
                color = statusColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            NetworkStatPill(
                label = "Active Type",
                value = overview.connectionType.displayLabel(),
                tint = colors.accentPrimary,
                modifier = Modifier.weight(1f)
            )
            NetworkStatPill(
                label = "Metering",
                value = when (overview.isMetered) {
                    true -> "Metered"
                    false -> "Unmetered"
                    null -> "Not available"
                },
                tint = colors.accentSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            NetworkStatPill(
                label = "VPN",
                value = if (overview.isVpnActive) "Active" else "Inactive",
                tint = if (overview.isVpnActive) colors.accentPrimary else colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            NetworkStatPill(
                label = "Captive Portal",
                value = when (overview.isCaptivePortal) {
                    true -> "Detected"
                    false -> "None"
                    null -> "Not available"
                },
                tint = if (overview.isCaptivePortal == true) colors.warning else colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Text(
            text = "Last refreshed: ${formatTimeMillis(refreshedAtMillis)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun WifiInfoCard(wifi: WifiNetworkInfo) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Wifi,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Wi-Fi Intelligence",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
            NetworkMetricRow(
                label = "Wi-Fi radio",
                value = when (wifi.isWifiEnabled) {
                    true -> "Enabled"
                    false -> "Disabled"
                    null -> "Not available"
                }
            )
            NetworkMetricRow(
                label = "Wi-Fi connection",
                value = if (wifi.isWifiConnected) "Connected" else "Not connected"
            )
            NetworkMetricRow(
                label = "Link speed",
                value = wifi.linkSpeedMbps?.let { "$it Mbps" } ?: "Not available"
            )
            NetworkMetricRow(
                label = "Frequency band",
                value = when {
                    wifi.frequencyBand != null && wifi.frequencyMhz != null ->
                        "${wifi.frequencyBand} (${wifi.frequencyMhz} MHz)"
                    wifi.frequencyBand != null -> wifi.frequencyBand
                    else -> "Not available"
                }
            )
            NetworkMetricRow(
                label = "Signal (RSSI)",
                value = wifi.rssiDbm?.let { "$it dBm" } ?: "Not available"
            )
            NetworkMetricRow(
                label = "Security",
                value = wifi.securityType ?: "Not available"
            )
        }
    }
}

@Composable
private fun MobileInfoCard(mobile: MobileNetworkInfo) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.CellTower,
                contentDescription = null,
                tint = colors.accentSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Mobile Network",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
            NetworkMetricRow(
                label = "Cellular connection",
                value = if (mobile.isCellularConnected) "Connected" else "Not connected"
            )
            NetworkMetricRow(
                label = "Mobile data",
                value = when (mobile.isMobileDataEnabled) {
                    true -> "Enabled"
                    false -> "Disabled"
                    null -> "Not available"
                }
            )
            NetworkMetricRow(
                label = "Network generation",
                value = mobile.generation.displayLabel()
            )
            NetworkMetricRow(
                label = "Roaming",
                value = when (mobile.isRoaming) {
                    true -> "Roaming"
                    false -> "Home network"
                    null -> "Not available"
                }
            )
            NetworkMetricRow(
                label = "Signal strength",
                value = mobile.signalStrengthDbm?.let { "$it dBm" } ?: "Not available"
            )
        }
    }
}

@Composable
private fun NetworkQualityCard(
    overview: NetworkOverview,
    quality: NetworkQualityInfo
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Speed,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = "Network Quality & Estimates",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Estimated from NetworkCapabilities (not a live speed test)",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            NetworkStatPill(
                label = "Est. Downstream",
                value = NetworkMapper.formatBandwidthKbps(quality.downstreamBandwidthKbps),
                tint = colors.accentPrimary,
                modifier = Modifier.weight(1f)
            )
            NetworkStatPill(
                label = "Est. Upstream",
                value = NetworkMapper.formatBandwidthKbps(quality.upstreamBandwidthKbps),
                tint = colors.accentSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        NetworkMetricRow(
            label = "Internet capability",
            value = if (overview.hasInternetCapability) "Yes" else "No"
        )
        NetworkMetricRow(
            label = "Android validated",
            value = if (overview.isInternetValidated) "Validated" else "Not validated"
        )
        NetworkMetricRow(
            label = "Restricted",
            value = when (overview.isNotRestricted) {
                true -> "Unrestricted"
                false -> "Restricted"
                null -> "Not available"
            }
        )
        NetworkMetricRow(
            label = "Suspended",
            value = when (overview.isSuspended) {
                true -> "Suspended"
                false -> "Active"
                null -> "Not available"
            }
        )
    }
}

@Composable
private fun AdvancedNetworkCard(
    snapshot: NetworkSnapshot,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val colors = TejasTheme.colors
    val advanced = snapshot.advanced
    SpatialGlassCard(
        onClick = onToggleExpand,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Advanced Network Details",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Interfaces, local IP addresses, DNS & capabilities",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = colors.accentPrimary
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = TejasSpacing.md),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                NetworkMetricRow(
                    label = "Interface",
                    value = advanced.interfaceName ?: "Not available"
                )
                NetworkMetricRow(
                    label = "Transports",
                    value = snapshot.overview.transports.takeIf { it.isNotEmpty() }?.joinToString(", ")
                        ?: "None"
                )
                NetworkMetricRow(
                    label = "MTU",
                    value = advanced.mtu?.toString() ?: "Not available"
                )
                NetworkMetricRow(
                    label = "Private DNS",
                    value = when (advanced.privateDnsActive) {
                        true -> advanced.privateDnsServerName ?: "Active"
                        false -> "Off"
                        null -> "Not available"
                    }
                )
                NetworkMetricRow(
                    label = "Local IP addresses",
                    value = advanced.localAddresses.takeIf { it.isNotEmpty() }?.joinToString("\n")
                        ?: "Not available"
                )
                NetworkMetricRow(
                    label = "DNS servers",
                    value = advanced.dnsServers.takeIf { it.isNotEmpty() }?.joinToString(", ")
                        ?: "Not available"
                )
                NetworkMetricRow(
                    label = "Capabilities",
                    value = snapshot.quality.capabilitiesSummary.takeIf { it.isNotEmpty() }?.joinToString(", ")
                        ?: "None"
                )
            }
        }
    }
}

@Composable
private fun NetworkStatPill(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    Surface(
        modifier = modifier,
        shape = TejasShapeTokens.InputShape,
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xxs))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tint
            )
        }
    }
}

@Composable
private fun NetworkMetricRow(
    label: String,
    value: String
) {
    val colors = TejasTheme.colors
    val isLongValue = value.contains('\n') || value.length > 26
    if (isLongValue) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.xxs)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (value == "Not available") colors.textSecondary else MaterialTheme.colorScheme.onSurface
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(TejasSpacing.sm))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (value == "Not available") colors.textSecondary else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End
            )
        }
    }
}

private fun NetworkConnectionType.displayLabel(): String = when (this) {
    NetworkConnectionType.WIFI -> "Wi-Fi"
    NetworkConnectionType.CELLULAR -> "Cellular"
    NetworkConnectionType.ETHERNET -> "Ethernet"
    NetworkConnectionType.VPN -> "VPN"
    NetworkConnectionType.OTHER -> "Other"
    NetworkConnectionType.NONE -> "None"
}

private fun NetworkGeneration.displayLabel(): String = when (this) {
    NetworkGeneration.GEN_2G -> "2G"
    NetworkGeneration.GEN_3G -> "3G"
    NetworkGeneration.GEN_4G -> "4G (LTE)"
    NetworkGeneration.GEN_5G -> "5G (NR)"
    NetworkGeneration.UNKNOWN -> "Not available"
}

private fun formatTimeMillis(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(formatter)
}

