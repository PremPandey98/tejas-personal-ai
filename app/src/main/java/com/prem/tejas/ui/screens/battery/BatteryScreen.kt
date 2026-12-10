package com.prem.tejas.ui.screens.battery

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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import com.prem.tejas.domain.model.BatteryChargingStatus
import com.prem.tejas.domain.model.BatteryHealthStatus
import com.prem.tejas.domain.model.BatteryPowerSource
import com.prem.tejas.domain.model.BatterySnapshot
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
fun BatteryScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BatteryViewModel = hiltViewModel()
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
        BatteryTopBar(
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
                            text = "Battery information unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(TejasSpacing.xs))
                        Text(
                            text = "Unable to read battery telemetry from this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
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
                    item(key = "battery_hero") {
                        BatteryHeroCard(snapshot = snapshot)
                    }

                    item(key = "battery_condition") {
                        BatteryConditionCard(snapshot = snapshot)
                    }

                    item(key = "battery_advanced") {
                        BatteryAdvancedCard(
                            snapshot = snapshot,
                            expanded = uiState.isAdvancedExpanded,
                            onToggleExpand = viewModel::toggleAdvancedMetrics
                        )
                    }

                    item(key = "battery_privacy_note") {
                        Text(
                            text = "All readings are read locally from Android BatteryManager. Unsupported metrics are shown as Not available.",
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
private fun BatteryTopBar(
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
                text = "Battery Intelligence",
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
                    contentDescription = "Refresh battery",
                    tint = colors.accentPrimary
                )
            }
        }
    }
}

@Composable
private fun BatteryHeroCard(snapshot: BatterySnapshot) {
    val colors = TejasTheme.colors
    val percentText = snapshot.percentage?.let { "$it%" } ?: "Not available"
    val progress = ((snapshot.percentage ?: 0) / 100f).coerceIn(0f, 1f)
    val accent = when {
        snapshot.isCharging || snapshot.chargingStatus == BatteryChargingStatus.FULL -> colors.success
        (snapshot.percentage ?: 100) <= 20 -> MaterialTheme.colorScheme.error
        else -> colors.accentPrimary
    }

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = snapshot.isCharging
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Charge Level",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = percentText,
                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                if (snapshot.level != null && snapshot.scale != null) {
                    Text(
                        text = "Raw level: ${snapshot.level} / ${snapshot.scale}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.size(60.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (snapshot.isCharging) {
                            Icons.Rounded.BatteryChargingFull
                        } else {
                            Icons.Rounded.BatteryFull
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape),
            color = accent,
            trackColor = colors.borderSubtle.copy(alpha = 0.65f)
        )

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            StatusPill(
                icon = Icons.Rounded.Bolt,
                label = "Status",
                value = snapshot.chargingStatus.displayLabel(),
                tint = accent,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                icon = Icons.Rounded.Power,
                label = "Power Source",
                value = snapshot.powerSource.displayLabel(snapshot.isCharging),
                tint = colors.accentSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Text(
            text = "Last refreshed: ${formatTimeMillis(snapshot.refreshedAtMillis)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun StatusPill(
    icon: ImageVector,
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
        Row(
            modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(TejasSpacing.sm))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun BatteryConditionCard(snapshot: BatterySnapshot) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Battery Condition",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            StatusPill(
                icon = Icons.Rounded.Thermostat,
                label = "Temperature",
                value = snapshot.temperatureCelsius?.let {
                    String.format(Locale.US, "%.1f °C", it)
                } ?: "Not available",
                tint = colors.warning,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                icon = Icons.Rounded.Bolt,
                label = "Voltage",
                value = snapshot.voltageVolts?.let {
                    String.format(Locale.US, "%.2f V", it)
                } ?: "Not available",
                tint = colors.accentPrimary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            StatusPill(
                icon = Icons.Rounded.FavoriteBorder,
                label = "Health",
                value = snapshot.healthStatus.displayLabel(),
                tint = if (snapshot.healthStatus == BatteryHealthStatus.GOOD) colors.success else colors.warning,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                icon = Icons.Rounded.Memory,
                label = "Technology",
                value = snapshot.technology ?: "Not available",
                tint = colors.accentSecondary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BatteryAdvancedCard(
    snapshot: BatterySnapshot,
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
                    text = "Advanced Metrics",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Hardware telemetry from BatteryManager",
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
                MetricRow(
                    label = "Charge counter",
                    value = snapshot.chargeCounterMicroAh?.let { formatMicroAh(it) } ?: "Not available"
                )
                MetricRow(
                    label = "Current now (Instantaneous)",
                    value = snapshot.currentNowMicroA?.let { formatMicroAmps(it) } ?: "Not available"
                )
                MetricRow(
                    label = "Average current (Averaged)",
                    value = snapshot.currentAverageMicroA?.let { formatMicroAmps(it) } ?: "Not available"
                )
                MetricRow(
                    label = "Energy counter",
                    value = snapshot.energyCounterNwh?.let { formatNwh(it) } ?: "Not available"
                )
                MetricRow(
                    label = "System capacity reading",
                    value = snapshot.capacityPercent?.let { "$it%" } ?: "Not available"
                )
                MetricRow(
                    label = "Estimated time to full",
                    value = if (snapshot.isCharging && snapshot.chargeTimeRemainingMillis != null) {
                        formatDurationMillis(snapshot.chargeTimeRemainingMillis)
                    } else {
                        "Not available"
                    }
                )
                MetricRow(
                    label = "Battery present",
                    value = when (snapshot.isPresent) {
                        true -> "Yes"
                        false -> "No"
                        null -> "Not available"
                    }
                )
            }
        }
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String
) {
    val colors = TejasTheme.colors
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
            color = if (value == "Not available") colors.textSecondary else MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun BatteryChargingStatus.displayLabel(): String = when (this) {
    BatteryChargingStatus.CHARGING -> "Charging"
    BatteryChargingStatus.DISCHARGING -> "Discharging"
    BatteryChargingStatus.FULL -> "Full"
    BatteryChargingStatus.NOT_CHARGING -> "Not Charging"
    BatteryChargingStatus.UNKNOWN -> "Unknown"
}

private fun BatteryPowerSource.displayLabel(isCharging: Boolean): String = when (this) {
    BatteryPowerSource.AC -> "AC Charger"
    BatteryPowerSource.USB -> "USB"
    BatteryPowerSource.WIRELESS -> "Wireless"
    BatteryPowerSource.DOCK -> "Dock"
    BatteryPowerSource.UNKNOWN -> if (isCharging) "Unknown" else "Unplugged"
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

private fun formatMicroAh(microAh: Long): String {
    val mah = microAh / 1000.0
    return String.format(Locale.US, "%.0f mAh", mah)
}

private fun formatMicroAmps(microA: Long): String {
    val ma = microA / 1000.0
    return String.format(Locale.US, "%.0f mA", ma)
}

private fun formatNwh(nwh: Long): String {
    val mwh = nwh / 1_000_000.0
    return String.format(Locale.US, "%.0f mWh", mwh)
}

private fun formatDurationMillis(millis: Long): String {
    val totalMinutes = (millis / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
}

private fun formatTimeMillis(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(formatter)
}

