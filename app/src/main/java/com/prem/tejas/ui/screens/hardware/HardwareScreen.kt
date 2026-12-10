package com.prem.tejas.ui.screens.hardware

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
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Thermostat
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.data.hardware.HardwareMapper
import com.prem.tejas.domain.model.AndroidSystemInfo
import com.prem.tejas.domain.model.CpuProcessorInfo
import com.prem.tejas.domain.model.DeviceIdentityInfo
import com.prem.tejas.domain.model.DisplayMetricsInfo
import com.prem.tejas.domain.model.GpuGraphicsInfo
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.model.SensorSummaryInfo
import com.prem.tejas.domain.model.ThermalStatusInfo
import com.prem.tejas.domain.model.ThermalStatusLevel
import com.prem.tejas.domain.model.UptimeBootInfo
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HardwareScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HardwareViewModel = hiltViewModel()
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
        HardwareTopBar(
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
                            text = "Hardware information unavailable",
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
                    item(key = "device_overview") {
                        DeviceOverviewCard(
                            device = snapshot.device,
                            refreshedAtMillis = snapshot.refreshedAtMillis
                        )
                    }
                    item(key = "android_system") {
                        AndroidSystemCard(system = snapshot.system)
                    }
                    item(key = "cpu_processor") {
                        CpuProcessorCard(cpu = snapshot.cpu)
                    }
                    item(key = "gpu_graphics") {
                        GpuGraphicsCard(gpu = snapshot.gpu)
                    }
                    item(key = "display_intelligence") {
                        DisplayIntelligenceCard(display = snapshot.display)
                    }
                    item(key = "sensor_inventory") {
                        SensorInventoryCard(
                            sensors = snapshot.sensors,
                            expanded = uiState.isSensorsExpanded,
                            onToggleExpand = viewModel::toggleSensorsExpanded
                        )
                    }
                    item(key = "thermal_status") {
                        ThermalStatusCard(thermal = snapshot.thermal)
                    }
                    item(key = "uptime_boot") {
                        UptimeBootCard(uptime = snapshot.uptime)
                    }
                    item(key = "advanced_details") {
                        AdvancedHardwareCard(
                            snapshot = snapshot,
                            expanded = uiState.isAdvancedExpanded,
                            onToggleExpand = viewModel::toggleAdvancedExpanded
                        )
                    }
                    item(key = "hardware_privacy_note") {
                        Text(
                            text = "No unique device identifiers (IMEI, serial, Android ID) are accessed. All hardware diagnostics remain local on-device.",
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
private fun HardwareTopBar(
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
                text = "Hardware & System",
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
                    contentDescription = "Refresh hardware",
                    tint = colors.accentPrimary
                )
            }
        }
    }
}

@Composable
private fun DeviceOverviewCard(
    device: DeviceIdentityInfo,
    refreshedAtMillis: Long
) {
    val colors = TejasTheme.colors
    val title = listOfNotNull(device.manufacturer, device.model)
        .joinToString(" ")
        .ifBlank { "Android Device" }

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Device Overview",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Last refreshed: ${formatTimeMillis(refreshedAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            Surface(
                shape = CircleShape,
                color = colors.accentPrimary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.35f)),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
            HardwareMetricRow("Manufacturer", device.manufacturer ?: "Not available")
            HardwareMetricRow("Model", device.model ?: "Not available")
            HardwareMetricRow("Device / Codename", device.deviceName ?: "Not available")
            HardwareMetricRow("Brand", device.brand ?: "Not available")
            HardwareMetricRow("Hardware", device.hardware ?: "Not available")
            HardwareMetricRow("Board", device.board ?: "Not available")
        }
    }
}

@Composable
private fun AndroidSystemCard(system: AndroidSystemInfo) {
    SectionCard(
        title = "Android System",
        icon = Icons.Rounded.Android
    ) {
        HardwareMetricRow(
            "Android version",
            system.androidVersion?.let { "Android $it" } ?: "Not available"
        )
        HardwareMetricRow("API level", "API ${system.apiLevel}")
        HardwareMetricRow("Build ID", system.buildId ?: "Not available")
        HardwareMetricRow("Security patch", system.securityPatch ?: "Not available")
        HardwareMetricRow("Kernel version", system.kernelVersion ?: "Not available")
        HardwareMetricRow("System arch", system.osArch ?: "Not available")
        HardwareMetricRow(
            "Supported ABIs",
            system.supportedAbis.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not available"
        )
    }
}

@Composable
private fun CpuProcessorCard(cpu: CpuProcessorInfo) {
    SectionCard(
        title = "CPU & Processor",
        icon = Icons.Rounded.Memory
    ) {
        HardwareMetricRow("SoC manufacturer", cpu.socManufacturer ?: "Not available")
        HardwareMetricRow("SoC model", cpu.socModel ?: "Not available")
        HardwareMetricRow("Processor", cpu.processorName ?: "Not available")
        HardwareMetricRow("CPU architecture", cpu.architecture ?: "Not available")
        HardwareMetricRow("Processor cores", "${cpu.coreCount} cores")
        HardwareMetricRow("Hardware / Board", listOfNotNull(cpu.hardware, cpu.board).joinToString(" · ").ifBlank { "Not available" })
        HardwareMetricRow(
            "ABIs",
            cpu.supportedAbis.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not available"
        )
    }
}

@Composable
private fun GpuGraphicsCard(gpu: GpuGraphicsInfo) {
    SectionCard(
        title = "GPU & Graphics",
        icon = Icons.Rounded.DeveloperBoard
    ) {
        HardwareMetricRow("GPU renderer", gpu.renderer ?: "Not available")
        HardwareMetricRow("GPU vendor", gpu.vendor ?: "Not available")
        HardwareMetricRow("OpenGL ES version", gpu.glEsVersion ?: "Not available")
    }
}

@Composable
private fun DisplayIntelligenceCard(display: DisplayMetricsInfo) {
    SectionCard(
        title = "Display Intelligence",
        icon = Icons.Rounded.Screenshot
    ) {
        HardwareMetricRow(
            "Physical resolution",
            if (display.physicalWidthPx != null && display.physicalHeightPx != null) {
                "${display.physicalWidthPx} × ${display.physicalHeightPx} px"
            } else {
                "Not available"
            }
        )
        HardwareMetricRow(
            "Logical dimensions",
            if (display.logicalWidthPx != null && display.logicalHeightPx != null) {
                "${display.logicalWidthPx} × ${display.logicalHeightPx} px"
            } else {
                "Not available"
            }
        )
        HardwareMetricRow(
            "Density",
            if (display.density != null && display.densityDpi != null) {
                String.format(Locale.US, "%.2fx (%d dpi)", display.density, display.densityDpi)
            } else {
                "Not available"
            }
        )
        HardwareMetricRow(
            "Refresh rate",
            display.refreshRateHz?.let { "${it.roundToInt()} Hz" } ?: "Not available"
        )
        HardwareMetricRow(
            "Rotation",
            display.rotationDegrees?.let { "${it}°" } ?: "Not available"
        )
        HardwareMetricRow("Current mode", display.currentModeSummary ?: "Not available")
    }
}

@Composable
private fun SensorInventoryCard(
    sensors: List<SensorSummaryInfo>,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        onClick = onToggleExpand,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sensors,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Sensor Inventory",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${sensors.size} sensors detected (passive enumeration only)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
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
                if (sensors.isEmpty()) {
                    Text(
                        text = "No sensors reported by SensorManager",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                } else {
                    sensors.forEach { sensor ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = TejasShapeTokens.InputShape,
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.borderSubtle)
                        ) {
                            Column(modifier = Modifier.padding(TejasSpacing.md)) {
                                Text(
                                    text = sensor.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${sensor.typeName} · ${sensor.vendor} · v${sensor.version}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accentPrimary
                                )
                                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                                Text(
                                    text = buildString {
                                        append("Range: ${sensor.maxRange}")
                                        append(" · Res: ${sensor.resolution}")
                                        append(" · Power: ${sensor.powerMa} mA")
                                        if (sensor.isWakeUp) append(" · Wake-up")
                                        if (sensor.isDynamic) append(" · Dynamic")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThermalStatusCard(thermal: ThermalStatusInfo) {
    val colors = TejasTheme.colors
    val thermalColor = when (thermal.status) {
        ThermalStatusLevel.NONE -> colors.success
        ThermalStatusLevel.LIGHT -> colors.accentPrimary
        ThermalStatusLevel.MODERATE -> colors.warning
        ThermalStatusLevel.SEVERE,
        ThermalStatusLevel.CRITICAL,
        ThermalStatusLevel.EMERGENCY,
        ThermalStatusLevel.SHUTDOWN -> MaterialTheme.colorScheme.error
        ThermalStatusLevel.UNAVAILABLE -> colors.textSecondary
    }

    SectionCard(
        title = "Thermal Status",
        icon = Icons.Rounded.Thermostat
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Current status",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Text(
                text = thermal.status.displayLabel(),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = thermalColor
            )
        }
        HardwareMetricRow(
            "Thermal warning",
            if (thermal.isWarning) "Warning active" else "No warning"
        )
        HardwareMetricRow(
            "Thermal API",
            if (thermal.isApiSupported) "Supported (API 29+)" else "Unavailable (< API 29)"
        )
        Text(
            text = thermal.sourceNote,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun UptimeBootCard(uptime: UptimeBootInfo) {
    SectionCard(
        title = "Uptime & Boot Information",
        icon = Icons.Rounded.Schedule
    ) {
        HardwareMetricRow("Device uptime (awake)", HardwareMapper.formatDuration(uptime.uptimeMillis))
        HardwareMetricRow("Time since last boot", HardwareMapper.formatDuration(uptime.elapsedRealtimeMillis))
        HardwareMetricRow("Estimated boot time", formatDateTimeMillis(uptime.estimatedBootTimeMillis))
        HardwareMetricRow("Long-running (7d+)", if (uptime.isLongRunning) "Yes" else "No")
    }
}

@Composable
private fun AdvancedHardwareCard(
    snapshot: HardwareSnapshot,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val colors = TejasTheme.colors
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
                    text = "Advanced Hardware Details",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Build fingerprint, display modes & OpenGL ES extensions",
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
                HardwareMetricRow(
                    "Build fingerprint",
                    snapshot.system.fingerprint ?: "Not available"
                )
                HardwareMetricRow(
                    "Supported display modes",
                    snapshot.display.supportedModes.takeIf { it.isNotEmpty() }?.joinToString("\n")
                        ?: "Not available"
                )
                HardwareMetricRow(
                    "OpenGL ES extensions",
                    if (snapshot.gpu.glEsExtensions.isNotEmpty()) {
                        "${snapshot.gpu.glEsExtensions.size} extensions (e.g. ${
                            snapshot.gpu.glEsExtensions.take(4).joinToString(", ")
                        })"
                    } else {
                        "Not available"
                    }
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.sm))
        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
            content()
        }
    }
}

@Composable
private fun HardwareMetricRow(
    label: String,
    value: String
) {
    val colors = TejasTheme.colors
    val isLongValue = value.contains('\n') || value.length > 28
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

private fun ThermalStatusLevel.displayLabel(): String = when (this) {
    ThermalStatusLevel.NONE -> "None (Normal)"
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

private fun formatDateTimeMillis(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
        .format(formatter)
}

