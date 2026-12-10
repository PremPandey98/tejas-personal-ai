package com.prem.tejas.ui.screens.memory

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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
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
import com.prem.tejas.data.memory.MemoryMapper
import com.prem.tejas.domain.model.AppMemoryInfo
import com.prem.tejas.domain.model.MemoryPressureLevel
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.SystemMemoryInfo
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
fun MemoryScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MemoryViewModel = hiltViewModel()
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
        MemoryTopBar(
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
                            text = "Memory information unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(TejasSpacing.xs))
                        Text(
                            text = "Unable to read memory telemetry from this device.",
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
                    item(key = "system_memory_hero") {
                        SystemMemoryCard(
                            system = snapshot.system,
                            refreshedAtMillis = snapshot.refreshedAtMillis
                        )
                    }

                    item(key = "app_memory_card") {
                        AppMemoryCard(app = snapshot.app)
                    }

                    item(key = "advanced_memory_card") {
                        AdvancedMemoryCard(
                            snapshot = snapshot,
                            expanded = uiState.isAdvancedExpanded,
                            onToggleExpand = viewModel::toggleAdvancedMetrics
                        )
                    }

                    item(key = "memory_note") {
                        Text(
                            text = "Android's available RAM includes reclaimable cache and is not identical to unused physical RAM. Pressure tiers are app-level indicators derived from ActivityManager.MemoryInfo.",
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
private fun MemoryTopBar(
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
                text = "Memory Intelligence",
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
                    contentDescription = "Refresh memory",
                    tint = colors.accentPrimary
                )
            }
        }
    }
}

@Composable
private fun SystemMemoryCard(
    system: SystemMemoryInfo,
    refreshedAtMillis: Long
) {
    val colors = TejasTheme.colors
    val pressureColor = when (system.pressureLevel) {
        MemoryPressureLevel.NORMAL -> colors.success
        MemoryPressureLevel.MODERATE -> colors.accentPrimary
        MemoryPressureLevel.HIGH -> colors.warning
        MemoryPressureLevel.CRITICAL -> MaterialTheme.colorScheme.error
        MemoryPressureLevel.UNKNOWN -> colors.textSecondary
    }
    val progress = ((system.usagePercent ?: 0) / 100f).coerceIn(0f, 1f)

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = system.pressureLevel == MemoryPressureLevel.CRITICAL
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "System Physical RAM",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = MemoryMapper.formatBytesReadable(system.totalBytes),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = system.usagePercent?.let { "$it% in use" } ?: "Usage unavailable",
                    style = MaterialTheme.typography.bodySmall,
                    color = pressureColor
                )
            }

            Surface(
                shape = CircleShape,
                color = pressureColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, pressureColor.copy(alpha = 0.35f)),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = pressureColor,
                        modifier = Modifier.size(28.dp)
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
            color = pressureColor,
            trackColor = colors.borderSubtle.copy(alpha = 0.65f)
        )

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            MemoryStatTile(
                label = "Used RAM",
                primaryValue = MemoryMapper.formatBytesReadable(system.usedBytes),
                secondaryValue = MemoryMapper.formatBytesAsMb(system.usedBytes),
                modifier = Modifier.weight(1f)
            )
            MemoryStatTile(
                label = "Available RAM",
                primaryValue = MemoryMapper.formatBytesReadable(system.availableBytes),
                secondaryValue = MemoryMapper.formatBytesAsMb(system.availableBytes),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            MemoryStatusPill(
                icon = Icons.Rounded.Speed,
                label = "Pressure",
                value = system.pressureLevel.displayLabel(),
                tint = pressureColor,
                modifier = Modifier.weight(1f)
            )
            MemoryStatusPill(
                icon = Icons.Rounded.WarningAmber,
                label = "Android Low Mem",
                value = when (system.isLowMemory) {
                    true -> "Low Memory"
                    false -> "Normal"
                    null -> "Not available"
                },
                tint = if (system.isLowMemory == true) MaterialTheme.colorScheme.error else colors.success,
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
private fun AppMemoryCard(app: AppMemoryInfo) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null,
                tint = colors.accentSecondary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = "TEJAS Process Memory",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "This app's own process footprint (distinct from system RAM)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            MemoryStatTile(
                label = "Total PSS",
                primaryValue = MemoryMapper.formatKbReadable(app.totalPssKb),
                secondaryValue = app.totalPssKb?.let { "$it KB" } ?: "Unavailable",
                modifier = Modifier.weight(1f)
            )
            MemoryStatTile(
                label = "Private Dirty",
                primaryValue = MemoryMapper.formatKbReadable(app.totalPrivateDirtyKb),
                secondaryValue = "Private Clean: ${MemoryMapper.formatKbReadable(app.totalPrivateCleanKb)}",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            MemoryStatTile(
                label = "Dalvik / ART Heap",
                primaryValue = MemoryMapper.formatBytesReadable(app.runtimeUsedBytes),
                secondaryValue = "Max: ${MemoryMapper.formatBytesReadable(app.runtimeMaxBytes)}",
                modifier = Modifier.weight(1f)
            )
            MemoryStatTile(
                label = "Native Heap",
                primaryValue = MemoryMapper.formatBytesReadable(app.nativeHeapAllocatedBytes),
                secondaryValue = "Size: ${MemoryMapper.formatBytesReadable(app.nativeHeapSizeBytes)}",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AdvancedMemoryCard(
    snapshot: MemorySnapshot,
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
                    text = "Advanced Memory Details",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Threshold & process PSS breakdown",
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
                MemoryMetricRow(
                    label = "Low-memory threshold",
                    value = MemoryMapper.formatBytesReadable(snapshot.system.thresholdBytes)
                )
                MemoryMetricRow(
                    label = "TEJAS Dalvik PSS",
                    value = MemoryMapper.formatKbReadable(snapshot.app.dalvikPssKb)
                )
                MemoryMetricRow(
                    label = "TEJAS Native PSS",
                    value = MemoryMapper.formatKbReadable(snapshot.app.nativePssKb)
                )
                MemoryMetricRow(
                    label = "TEJAS Other PSS",
                    value = MemoryMapper.formatKbReadable(snapshot.app.otherPssKb)
                )
                MemoryMetricRow(
                    label = "TEJAS Private Clean",
                    value = MemoryMapper.formatKbReadable(snapshot.app.totalPrivateCleanKb)
                )
            }
        }
    }
}

@Composable
private fun MemoryStatTile(
    label: String,
    primaryValue: String,
    secondaryValue: String,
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
                text = primaryValue,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = secondaryValue,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun MemoryStatusPill(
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
private fun MemoryMetricRow(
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

private fun MemoryPressureLevel.displayLabel(): String = when (this) {
    MemoryPressureLevel.NORMAL -> "Normal"
    MemoryPressureLevel.MODERATE -> "Moderate"
    MemoryPressureLevel.HIGH -> "High"
    MemoryPressureLevel.CRITICAL -> "Critical"
    MemoryPressureLevel.UNKNOWN -> "Unknown"
}

private fun formatTimeMillis(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(formatter)
}

