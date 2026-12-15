package com.prem.tejas.ui.screens.storage

import android.Manifest
import android.app.AppOpsManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.data.storage.StorageMapper
import com.prem.tejas.domain.model.AppStorageInfo
import com.prem.tejas.domain.model.InternalStorageInfo
import com.prem.tejas.domain.model.StorageCategoryInfo
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.model.StorageMeasurementType
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.StorageVolumeInfo
import com.prem.tejas.domain.model.StorageVolumeState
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
fun StorageScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StorageViewModel = hiltViewModel()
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
        StorageTopBar(
            onBack = onBack,
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refresh() }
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
                            text = "Storage information unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(TejasSpacing.xs))
                        Text(
                            text = "Unable to read filesystem telemetry from this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(TejasSpacing.md))
                        TejasPrimaryButton(
                            text = "Retry",
                            onClick = { viewModel.refresh() }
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
                    item(key = "internal_storage_hero") {
                        InternalStorageCard(
                            internal = snapshot.internal,
                            refreshedAtMillis = snapshot.refreshedAtMillis
                        )
                    }

                    item(key = "storage_recommendations") {
                        StorageRecommendationsCard(
                            health = snapshot.internal.healthStatus,
                            recommendations = snapshot.recommendations
                        )
                    }

                    item(key = "storage_volumes") {
                        StorageVolumesCard(volumes = snapshot.volumes)
                    }

                    item(key = "storage_categories") {
                        StorageCategoriesCard(
                            categories = snapshot.categories,
                            onPermissionsUpdated = { viewModel.refresh() }
                        )
                    }

                    item(key = "tejas_app_storage") {
                        AppStorageCard(appStorage = snapshot.appStorage)
                    }

                    item(key = "advanced_storage") {
                        AdvancedStorageCard(
                            snapshot = snapshot,
                            expanded = uiState.isAdvancedExpanded,
                            onToggleExpand = viewModel::toggleAdvancedMetrics
                        )
                    }

                    item(key = "storage_note") {
                        Text(
                            text = "Reported sizes come from Android StatFs in binary GiB (1024³ bytes), which is smaller than base-10 marketed capacity and excludes OS/system partitions.",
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
private fun StorageTopBar(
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
                text = "Storage Intelligence",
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
                    contentDescription = "Refresh storage",
                    tint = colors.accentPrimary
                )
            }
        }
    }
}

@Composable
private fun InternalStorageCard(
    internal: InternalStorageInfo,
    refreshedAtMillis: Long
) {
    val colors = TejasTheme.colors
    val healthColor = healthColor(internal.healthStatus)
    val progress = ((internal.usagePercent ?: 0) / 100f).coerceIn(0f, 1f)

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = internal.healthStatus == StorageHealthStatus.CRITICAL
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Internal Data Partition",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = StorageMapper.formatBytesReadable(internal.totalBytes),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = internal.usagePercent?.let {
                        "$it% used · ${internal.healthStatus.displayLabel()}"
                    } ?: "Usage unavailable",
                    style = MaterialTheme.typography.bodySmall,
                    color = healthColor
                )
            }

            Surface(
                shape = CircleShape,
                color = healthColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, healthColor.copy(alpha = 0.35f)),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SdStorage,
                        contentDescription = null,
                        tint = healthColor,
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
            color = healthColor,
            trackColor = colors.borderSubtle.copy(alpha = 0.65f)
        )

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            StorageStatTile(
                label = "Used",
                primaryValue = StorageMapper.formatBytesReadable(internal.usedBytes),
                secondaryValue = StorageMapper.formatBytesAsMb(internal.usedBytes),
                modifier = Modifier.weight(1f)
            )
            StorageStatTile(
                label = "Available",
                primaryValue = StorageMapper.formatBytesReadable(internal.availableBytes),
                secondaryValue = StorageMapper.formatBytesAsMb(internal.availableBytes),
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
private fun StorageRecommendationsCard(
    health: StorageHealthStatus,
    recommendations: List<String>
) {
    val colors = TejasTheme.colors
    val statusColor = healthColor(health)
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Storage Health & Guidance",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = CircleShape,
                color = statusColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
            ) {
                Text(
                    text = health.displayLabel(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = TejasSpacing.sm, vertical = TejasSpacing.xxs)
                )
            }
        }
        Spacer(modifier = Modifier.height(TejasSpacing.sm))
        recommendations.forEach { tip ->
            Text(
                text = "• $tip",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(vertical = TejasSpacing.xxs)
            )
        }
    }
}

@Composable
private fun StorageVolumesCard(volumes: List<StorageVolumeInfo>) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Storage,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Storage Volumes",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        if (volumes.isEmpty()) {
            Text(
                text = "No storage volumes reported by StorageManager",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                volumes.forEach { volume ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = TejasShapeTokens.InputShape,
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Column(modifier = Modifier.padding(TejasSpacing.md)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = volume.description,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = volume.state.displayLabel(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (volume.isReadable) colors.success else colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                            val flags = buildList {
                                add(if (volume.isPrimary) "Primary" else "Secondary")
                                add(if (volume.isRemovable) "Removable" else "Internal")
                                add(
                                    when {
                                        volume.isWritable -> "Read/Write"
                                        volume.isReadable -> "Read-only"
                                        else -> "Unavailable"
                                    }
                                )
                            }.joinToString(" · ")
                            Text(
                                text = flags,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            if (volume.totalBytes != null && volume.availableBytes != null) {
                                Text(
                                    text = "${StorageMapper.formatBytesReadable(volume.availableBytes)} free of ${StorageMapper.formatBytesReadable(volume.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accentPrimary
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
private fun StorageCategoriesCard(
    categories: List<StorageCategoryInfo>,
    onPermissionsUpdated: () -> Unit
) {
    val colors = TejasTheme.colors
    val context = LocalContext.current

    val mediaPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    val hasMediaAccess = mediaPermissions.all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
    val hasAllFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        hasMediaAccess
    }
    val hasUsageAccess = runCatching {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        appOps?.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    val mediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionsUpdated()
    }

    val allPermissionsGranted = hasMediaAccess && hasAllFilesAccess && hasUsageAccess
    var showWithoutFullPermissions by rememberSaveable { mutableStateOf(false) }
    val showCategoryList = allPermissionsGranted || showWithoutFullPermissions

    fun launchNextMissingPermission() {
        when {
            !hasMediaAccess -> mediaLauncher.launch(mediaPermissions)
            !hasAllFilesAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                runCatching { context.startActivity(intent) }.onFailure {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
            !hasUsageAccess -> {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }
    }

    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = colors.accentSecondary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Storage Categories",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        allPermissionsGranted -> "All storage & app usage permissions granted"
                        showCategoryList -> "Showing currently accessible categories"
                        else -> "Permissions required to view all categories"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            if (showCategoryList && !allPermissionsGranted) {
                TextButton(onClick = { showWithoutFullPermissions = false }) {
                    Text("Permissions")
                }
            }
        }
        Spacer(modifier = Modifier.height(TejasSpacing.md))

        if (!showCategoryList) {
            Text(
                text = "To view all storage categories (Applications, Images, Videos, Audio, Downloads, Documents, and Other files), grant the permissions below:",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(TejasSpacing.sm))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
            ) {
                FilterChip(
                    selected = hasMediaAccess,
                    onClick = {
                        if (!hasMediaAccess) mediaLauncher.launch(mediaPermissions)
                    },
                    label = { Text(if (hasMediaAccess) "Media: Granted" else "Media Access") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accentPrimary.copy(alpha = 0.16f),
                        selectedLabelColor = colors.accentPrimary
                    )
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    FilterChip(
                        selected = hasAllFilesAccess,
                        onClick = {
                            if (!hasAllFilesAccess) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                runCatching { context.startActivity(intent) }.onFailure {
                                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                                }
                            }
                        },
                        label = { Text(if (hasAllFilesAccess) "All Files: Granted" else "All Files Access") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentPrimary.copy(alpha = 0.16f),
                            selectedLabelColor = colors.accentPrimary
                        )
                    )
                }
                FilterChip(
                    selected = hasUsageAccess,
                    onClick = {
                        if (!hasUsageAccess) {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }
                    },
                    label = { Text(if (hasUsageAccess) "Usage: Granted" else "Usage Access") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accentPrimary.copy(alpha = 0.16f),
                        selectedLabelColor = colors.accentPrimary
                    )
                )
            }

            Spacer(modifier = Modifier.height(TejasSpacing.md))

            TejasPrimaryButton(
                text = "Grant Permissions",
                onClick = ::launchNextMissingPermission,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            OutlinedButton(
                onClick = { showWithoutFullPermissions = true },
                shape = TejasShapeTokens.ButtonShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = TejasSpacing.minTouchTarget)
            ) {
                Text("Show Available Data Now")
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                categories.forEach { category ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = category.note,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(TejasSpacing.sm))
                        val valueText = when (category.measurementType) {
                            StorageMeasurementType.MEASURED,
                            StorageMeasurementType.PARTIAL_OR_ESTIMATED -> {
                                val size = StorageMapper.formatBytesReadable(category.sizeBytes)
                                val count = category.itemCount
                                if (count != null) "$size ($count)" else size
                            }
                            StorageMeasurementType.NOT_AVAILABLE -> "Not available"
                        }
                        Text(
                            text = valueText,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (category.measurementType == StorageMeasurementType.NOT_AVAILABLE) {
                                colors.textSecondary
                            } else {
                                colors.accentPrimary
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppStorageCard(appStorage: AppStorageInfo) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = "TEJAS App Storage",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Measured inside TEJAS sandbox directories",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
            StorageMetricRow(
                label = "Total measurable app data",
                value = StorageMapper.formatBytesReadable(appStorage.totalMeasurableBytes)
            )
            StorageMetricRow(
                label = "Internal files",
                value = StorageMapper.formatBytesReadable(appStorage.internalFilesBytes)
            )
            StorageMetricRow(
                label = "Database files",
                value = StorageMapper.formatBytesReadable(appStorage.databaseBytes)
            )
            StorageMetricRow(
                label = "Cache",
                value = StorageMapper.formatBytesReadable(appStorage.cacheBytes)
            )
            StorageMetricRow(
                label = "Code cache",
                value = StorageMapper.formatBytesReadable(appStorage.codeCacheBytes)
            )
            StorageMetricRow(
                label = "App-specific external files",
                value = StorageMapper.formatBytesReadable(appStorage.externalFilesBytes)
            )
        }
    }
}

@Composable
private fun AdvancedStorageCard(
    snapshot: StorageSnapshot,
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
                    text = "Advanced Filesystem Details",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "StatFs block geometry & free vs available space",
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
                StorageMetricRow(
                    label = "Total free blocks space",
                    value = StorageMapper.formatBytesReadable(snapshot.internal.freeBytes)
                )
                StorageMetricRow(
                    label = "Block size",
                    value = snapshot.internal.blockSizeBytes?.let { "$it B" } ?: "Not available"
                )
                StorageMetricRow(
                    label = "Total blocks",
                    value = snapshot.internal.totalBlocks?.toString() ?: "Not available"
                )
                StorageMetricRow(
                    label = "Available blocks",
                    value = snapshot.internal.availableBlocks?.toString() ?: "Not available"
                )
            }
        }
    }
}

@Composable
private fun StorageStatTile(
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
private fun StorageMetricRow(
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

@Composable
private fun healthColor(health: StorageHealthStatus): Color {
    val colors = TejasTheme.colors
    return when (health) {
        StorageHealthStatus.HEALTHY -> colors.success
        StorageHealthStatus.MODERATE -> colors.accentPrimary
        StorageHealthStatus.LOW -> colors.warning
        StorageHealthStatus.CRITICAL -> MaterialTheme.colorScheme.error
        StorageHealthStatus.UNKNOWN -> colors.textSecondary
    }
}

private fun StorageHealthStatus.displayLabel(): String = when (this) {
    StorageHealthStatus.HEALTHY -> "Healthy"
    StorageHealthStatus.MODERATE -> "Moderate"
    StorageHealthStatus.LOW -> "Low"
    StorageHealthStatus.CRITICAL -> "Critical"
    StorageHealthStatus.UNKNOWN -> "Unknown"
}

private fun StorageVolumeState.displayLabel(): String = when (this) {
    StorageVolumeState.MOUNTED -> "Mounted"
    StorageVolumeState.MOUNTED_READ_ONLY -> "Read-only"
    StorageVolumeState.UNMOUNTED -> "Unmounted"
    StorageVolumeState.UNAVAILABLE -> "Unavailable"
    StorageVolumeState.UNKNOWN -> "Unknown"
}

private fun formatTimeMillis(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(formatter)
}

