package com.prem.tejas.ui.screens.devicedashboard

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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.data.hardware.HardwareMapper
import com.prem.tejas.data.memory.MemoryMapper
import com.prem.tejas.data.network.NetworkMapper
import com.prem.tejas.data.storage.StorageMapper
import com.prem.tejas.domain.model.BatteryChargingStatus
import com.prem.tejas.domain.model.BatteryHealthStatus
import com.prem.tejas.domain.model.BatteryPowerSource
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.model.DashboardAlert
import com.prem.tejas.domain.model.DashboardAlertSeverity
import com.prem.tejas.domain.model.DashboardModuleData
import com.prem.tejas.domain.model.DashboardTargetModule
import com.prem.tejas.domain.model.DeviceHealthEvaluation
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.model.MemoryPressureLevel
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.OverallDeviceHealth
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.ThermalStatusLevel
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DeviceDashboardScreen(
    onBack: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenNetwork: () -> Unit,
    onOpenHardware: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DeviceDashboardViewModel = hiltViewModel()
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

    fun openModule(module: DashboardTargetModule) {
        when (module) {
            DashboardTargetModule.BATTERY -> onOpenBattery()
            DashboardTargetModule.MEMORY -> onOpenMemory()
            DashboardTargetModule.STORAGE -> onOpenStorage()
            DashboardTargetModule.NETWORK -> onOpenNetwork()
            DashboardTargetModule.HARDWARE -> onOpenHardware()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        DashboardTopBar(
            onBack = onBack,
            isRefreshing = uiState.isRefreshing,
            onRefresh = viewModel::refresh
        )

        if (uiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.accentPrimary)
            }
        } else {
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
                item(key = "device_overview_health") {
                    DeviceOverviewHealthCard(
                        hardware = uiState.hardware,
                        evaluation = uiState.healthEvaluation,
                        lastRefreshedAtMillis = uiState.lastRefreshedAtMillis
                    )
                }

                if (uiState.healthEvaluation.alerts.isNotEmpty()) {
                    item(key = "active_alerts") {
                        DashboardAlertsSection(
                            alerts = uiState.healthEvaluation.alerts,
                            onAlertClick = { alert -> openModule(alert.module) }
                        )
                    }
                }

                item(key = "battery_summary") {
                    BatterySummaryCard(
                        state = uiState.battery,
                        onClick = onOpenBattery
                    )
                }

                item(key = "memory_summary") {
                    MemorySummaryCard(
                        state = uiState.memory,
                        onClick = onOpenMemory
                    )
                }

                item(key = "storage_summary") {
                    StorageSummaryCard(
                        state = uiState.storage,
                        onClick = onOpenStorage
                    )
                }

                item(key = "network_summary") {
                    NetworkSummaryCard(
                        state = uiState.network,
                        onClick = onOpenNetwork
                    )
                }

                item(key = "hardware_summary") {
                    HardwareSummaryCard(
                        state = uiState.hardware,
                        onClick = onOpenHardware
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardTopBar(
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
                text = "Device Dashboard",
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
                    contentDescription = "Refresh dashboard",
                    tint = colors.accentPrimary
                )
            }
        }
    }
}

@Composable
private fun DeviceOverviewHealthCard(
    hardware: DashboardModuleData<HardwareSnapshot>,
    evaluation: DeviceHealthEvaluation,
    lastRefreshedAtMillis: Long?
) {
    val colors = TejasTheme.colors
    val healthColor = when (evaluation.status) {
        OverallDeviceHealth.HEALTHY -> colors.success
        OverallDeviceHealth.GOOD -> colors.accentPrimary
        OverallDeviceHealth.ATTENTION_REQUIRED -> colors.warning
        OverallDeviceHealth.CRITICAL -> MaterialTheme.colorScheme.error
        OverallDeviceHealth.UNKNOWN -> colors.textSecondary
    }

    val hw = (hardware as? DashboardModuleData.Available)?.data
    val deviceTitle = if (hw != null) {
        listOfNotNull(hw.device.manufacturer, hw.device.model)
            .joinToString(" ")
            .ifBlank { "Android Device" }
    } else {
        "Android Device"
    }
    val subtitle = if (hw != null) {
        val ver = hw.system.androidVersion?.let { "Android $it" } ?: "Android"
        val uptime = HardwareMapper.formatDuration(hw.uptime.elapsedRealtimeMillis)
        "$ver · Uptime $uptime"
    } else {
        "Device identity loading"
    }

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = evaluation.status == OverallDeviceHealth.HEALTHY ||
            evaluation.status == OverallDeviceHealth.CRITICAL
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = deviceTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Surface(
                shape = CircleShape,
                color = healthColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, healthColor.copy(alpha = 0.35f)),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MonitorHeart,
                        contentDescription = null,
                        tint = healthColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Surface(
                shape = CircleShape,
                color = healthColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, healthColor.copy(alpha = 0.4f))
            ) {
                Text(
                    text = evaluation.status.displayLabel(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = healthColor,
                    modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs)
                )
            }
            if (evaluation.isPartialData) {
                Text(
                    text = "Partial data",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warning
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.xs))

        Text(
            text = evaluation.summary,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (lastRefreshedAtMillis != null) {
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = "Last updated: ${formatTimeMillis(lastRefreshedAtMillis)}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun DashboardAlertsSection(
    alerts: List<DashboardAlert>,
    onAlertClick: (DashboardAlert) -> Unit
) {
    val colors = TejasTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
        alerts.forEach { alert ->
            val alertColor = when (alert.severity) {
                DashboardAlertSeverity.INFO -> colors.accentPrimary
                DashboardAlertSeverity.WARNING -> colors.warning
                DashboardAlertSeverity.CRITICAL -> MaterialTheme.colorScheme.error
            }
            Surface(
                onClick = { onAlertClick(alert) },
                modifier = Modifier.fillMaxWidth(),
                shape = TejasShapeTokens.InputShape,
                color = alertColor.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, alertColor.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(TejasSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (alert.severity == DashboardAlertSeverity.INFO) {
                            Icons.Rounded.Info
                        } else {
                            Icons.Rounded.WarningAmber
                        },
                        contentDescription = null,
                        tint = alertColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(TejasSpacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${alert.title} · ${alert.module.displayLabel()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = alertColor
                        )
                        Text(
                            text = alert.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = alertColor
                    )
                }
            }
        }
    }
}

@Composable
private fun BatterySummaryCard(
    state: DashboardModuleData<BatterySnapshot>,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    ModuleSummaryCard(
        title = "Battery",
        icon = Icons.Rounded.BatteryChargingFull,
        iconTint = colors.success,
        state = state,
        onClick = onClick
    ) { b ->
        val pct = b.percentage?.let { "$it%" } ?: "Not available"
        val status = b.chargingStatus.displayLabel()
        val source = b.powerSource.displayLabel(b.isCharging)
        val temp = b.temperatureCelsius?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Not available"

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = pct,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.accentPrimary
            )
            Text(
                text = "$status · $source",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.xs))
        Text(
            text = "Health: ${b.healthStatus.displayLabel()} · Temp: $temp",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun MemorySummaryCard(
    state: DashboardModuleData<MemorySnapshot>,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    ModuleSummaryCard(
        title = "Memory",
        icon = Icons.Rounded.Memory,
        iconTint = colors.accentPrimary,
        state = state,
        onClick = onClick
    ) { m ->
        val sys = m.system
        val pct = sys.usagePercent ?: 0
        val pressureColor = when (sys.pressureLevel) {
            MemoryPressureLevel.NORMAL -> colors.success
            MemoryPressureLevel.MODERATE -> colors.accentPrimary
            MemoryPressureLevel.HIGH -> colors.warning
            MemoryPressureLevel.CRITICAL -> MaterialTheme.colorScheme.error
            MemoryPressureLevel.UNKNOWN -> colors.textSecondary
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${MemoryMapper.formatBytesReadable(sys.usedBytes)} / ${MemoryMapper.formatBytesReadable(sys.totalBytes)}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${sys.usagePercent?.let { "$it%" } ?: "--"} · ${sys.pressureLevel.displayLabel()}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = pressureColor
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.xs))
        LinearProgressIndicator(
            progress = { (pct / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape),
            color = pressureColor,
            trackColor = colors.borderSubtle.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.height(TejasSpacing.xs))
        Text(
            text = "Available: ${MemoryMapper.formatBytesReadable(sys.availableBytes)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun StorageSummaryCard(
    state: DashboardModuleData<StorageSnapshot>,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    ModuleSummaryCard(
        title = "Storage",
        icon = Icons.Rounded.SdStorage,
        iconTint = colors.accentSecondary,
        state = state,
        onClick = onClick
    ) { s ->
        val internal = s.internal
        val pct = internal.usagePercent ?: 0
        val healthColor = when (internal.healthStatus) {
            StorageHealthStatus.HEALTHY -> colors.success
            StorageHealthStatus.MODERATE -> colors.accentPrimary
            StorageHealthStatus.LOW -> colors.warning
            StorageHealthStatus.CRITICAL -> MaterialTheme.colorScheme.error
            StorageHealthStatus.UNKNOWN -> colors.textSecondary
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${StorageMapper.formatBytesReadable(internal.usedBytes)} / ${StorageMapper.formatBytesReadable(internal.totalBytes)}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${internal.usagePercent?.let { "$it%" } ?: "--"} · ${internal.healthStatus.displayLabel()}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = healthColor
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.xs))
        LinearProgressIndicator(
            progress = { (pct / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape),
            color = healthColor,
            trackColor = colors.borderSubtle.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.height(TejasSpacing.xs))
        Text(
            text = "Available: ${StorageMapper.formatBytesReadable(internal.availableBytes)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun NetworkSummaryCard(
    state: DashboardModuleData<NetworkSnapshot>,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    ModuleSummaryCard(
        title = "Network",
        icon = Icons.Rounded.Wifi,
        iconTint = colors.accentPrimary,
        state = state,
        onClick = onClick
    ) { n ->
        val ov = n.overview
        val statusText = if (ov.isConnected) "Connected (${ov.connectionType.displayLabel()})" else "Disconnected"
        val validatedText = when {
            !ov.isConnected -> "Offline"
            ov.isInternetValidated -> "Internet validated"
            else -> "Not validated"
        }
        val estDown = NetworkMapper.formatBandwidthKbps(n.quality.downstreamBandwidthKbps)
        val vpnText = if (ov.isVpnActive) "VPN Active" else "VPN Inactive"

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (ov.isConnected) colors.success else MaterialTheme.colorScheme.error
            )
            Text(
                text = validatedText,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.xs))
        Text(
            text = "Est. downstream (not speed test): $estDown · $vpnText",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun HardwareSummaryCard(
    state: DashboardModuleData<HardwareSnapshot>,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    ModuleSummaryCard(
        title = "Hardware & System",
        icon = Icons.Rounded.DeveloperBoard,
        iconTint = colors.accentSecondary,
        state = state,
        onClick = onClick
    ) { h ->
        val soc = h.cpu.socModel ?: h.cpu.hardware ?: "Unknown SoC"
        val gpu = h.gpu.renderer ?: "Not available"
        val res = if (h.display.physicalWidthPx != null && h.display.physicalHeightPx != null) {
            "${h.display.physicalWidthPx}×${h.display.physicalHeightPx}"
        } else {
            "Not available"
        }
        val hz = h.display.refreshRateHz?.let { "${it.roundToInt()} Hz" } ?: "--"

        Text(
            text = "$soc (${h.cpu.coreCount} cores) · $gpu",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(TejasSpacing.xs))
        Text(
            text = "Display: $res @ $hz · Thermal: ${h.thermal.status.displayLabel()}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun <T> ModuleSummaryCard(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    state: DashboardModuleData<T>,
    onClick: () -> Unit,
    content: @Composable (T) -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.sm))
        when (state) {
            is DashboardModuleData.Loading -> {
                Text(
                    text = "Loading $title...",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            is DashboardModuleData.Unavailable -> {
                Text(
                    text = "Unavailable: ${state.reason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            is DashboardModuleData.Available -> {
                content(state.data)
            }
        }
    }
}

private fun OverallDeviceHealth.displayLabel(): String = when (this) {
    OverallDeviceHealth.HEALTHY -> "Healthy"
    OverallDeviceHealth.GOOD -> "Good"
    OverallDeviceHealth.ATTENTION_REQUIRED -> "Attention Required"
    OverallDeviceHealth.CRITICAL -> "Critical"
    OverallDeviceHealth.UNKNOWN -> "Unknown"
}

private fun DashboardTargetModule.displayLabel(): String = when (this) {
    DashboardTargetModule.BATTERY -> "Battery"
    DashboardTargetModule.MEMORY -> "Memory"
    DashboardTargetModule.STORAGE -> "Storage"
    DashboardTargetModule.NETWORK -> "Network"
    DashboardTargetModule.HARDWARE -> "Hardware"
}

private fun BatteryChargingStatus.displayLabel(): String = when (this) {
    BatteryChargingStatus.CHARGING -> "Charging"
    BatteryChargingStatus.DISCHARGING -> "Discharging"
    BatteryChargingStatus.FULL -> "Full"
    BatteryChargingStatus.NOT_CHARGING -> "Not Charging"
    BatteryChargingStatus.UNKNOWN -> "Unknown"
}

private fun BatteryPowerSource.displayLabel(isCharging: Boolean): String = when (this) {
    BatteryPowerSource.AC -> "AC"
    BatteryPowerSource.USB -> "USB"
    BatteryPowerSource.WIRELESS -> "Wireless"
    BatteryPowerSource.DOCK -> "Dock"
    BatteryPowerSource.UNKNOWN -> if (isCharging) "Unknown" else "Battery"
}

private fun BatteryHealthStatus.displayLabel(): String = when (this) {
    BatteryHealthStatus.GOOD -> "Good"
    BatteryHealthStatus.OVERHEAT -> "Overheat"
    BatteryHealthStatus.DEAD -> "Dead"
    BatteryHealthStatus.OVER_VOLTAGE -> "Over Voltage"
    BatteryHealthStatus.COLD -> "Cold"
    BatteryHealthStatus.UNSPECIFIED_FAILURE -> "Failure"
    BatteryHealthStatus.UNKNOWN -> "Not available"
}

private fun MemoryPressureLevel.displayLabel(): String = when (this) {
    MemoryPressureLevel.NORMAL -> "Normal"
    MemoryPressureLevel.MODERATE -> "Moderate"
    MemoryPressureLevel.HIGH -> "High"
    MemoryPressureLevel.CRITICAL -> "Critical"
    MemoryPressureLevel.UNKNOWN -> "Unknown"
}

private fun StorageHealthStatus.displayLabel(): String = when (this) {
    StorageHealthStatus.HEALTHY -> "Healthy"
    StorageHealthStatus.MODERATE -> "Moderate"
    StorageHealthStatus.LOW -> "Low"
    StorageHealthStatus.CRITICAL -> "Critical"
    StorageHealthStatus.UNKNOWN -> "Unknown"
}

private fun NetworkConnectionType.displayLabel(): String = when (this) {
    NetworkConnectionType.WIFI -> "Wi-Fi"
    NetworkConnectionType.CELLULAR -> "Cellular"
    NetworkConnectionType.ETHERNET -> "Ethernet"
    NetworkConnectionType.VPN -> "VPN"
    NetworkConnectionType.OTHER -> "Other"
    NetworkConnectionType.NONE -> "None"
}

private fun ThermalStatusLevel.displayLabel(): String = when (this) {
    ThermalStatusLevel.NONE -> "None"
    ThermalStatusLevel.LIGHT -> "Light"
    ThermalStatusLevel.MODERATE -> "Moderate"
    ThermalStatusLevel.SEVERE -> "Severe"
    ThermalStatusLevel.CRITICAL -> "Critical"
    ThermalStatusLevel.EMERGENCY -> "Emergency"
    ThermalStatusLevel.SHUTDOWN -> "Shutdown"
    ThermalStatusLevel.UNAVAILABLE -> "Not available"
}

private fun formatTimeMillis(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(formatter)
}

