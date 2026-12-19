package com.prem.tejas.ai.modelmanager.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.ai.modelmanager.domain.model.ActivationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelDownloadState
import com.prem.tejas.ai.modelmanager.domain.model.ModelInfo
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelStatus
import com.prem.tejas.ai.runtime.RuntimeState

@Composable
fun ModelManagerScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    palette: ModelManagerThemePalette = ModelManagerThemePalette(),
    viewModel: ModelManagerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    val openGgufLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importGgufUri(uri.toString())
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ModelManagerUiEvent.ShowMessage -> onShowMessage(event.message)
            }
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> viewModel.onForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        viewModel.onForegroundChanged(true)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    CompositionLocalProvider(
        LocalModelManagerPalette provides palette,
        LocalContentColor provides MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            ModelManagerHeader(
                residentCount = uiState.activeSnapshot.activeResidentModelCount,
                onBack = onBack,
                onRefresh = viewModel::refresh
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "overview_active") {
                    ActiveModelOverviewCard(
                        uiState = uiState,
                        onActivateModel = viewModel::activateModel,
                        onUnloadModel = viewModel::unloadActiveModel
                    )
                }

                item(key = "import_section") {
                    ImportModelSection(
                        importState = uiState.importState,
                        onLaunchPicker = { openGgufLauncher.launch(arrayOf("*/*")) },
                        onDismissStatus = viewModel::dismissImportStatus
                    )
                }

                item(key = "installed_header") {
                    SectionHeading(
                        title = "Installed Models",
                        subtitle = if (uiState.installedModels.isEmpty()) {
                            "No local GGUF weights installed yet."
                        } else {
                            "${uiState.installedModels.size} installed · max 1 resident in RAM"
                        }
                    )
                }

                if (uiState.installedModels.isEmpty()) {
                    item(key = "installed_empty") {
                        GlassCard {
                            Text(
                                text = "Download Qwen2.5 1.5B Instruct below or import an existing .gguf file from device storage.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.mutedLavender
                            )
                        }
                    }
                } else {
                    items(
                        items = uiState.installedModels,
                        key = { "installed_${it.id}" }
                    ) { model ->
                        InstalledModelCard(
                            model = model,
                            isSwitching = uiState.isSwitching,
                            onActivate = { viewModel.activateModel(model.id) },
                            onUnload = viewModel::unloadActiveModel,
                            onSetDefault = { viewModel.setDefaultModel(model.id) },
                            onVerify = { viewModel.verifyModel(model.id) },
                            onDetails = { viewModel.openDetails(model.id) },
                            onRequestDelete = { viewModel.requestDeleteConfirmation(model.id) }
                        )
                    }
                }

                if (uiState.availableCatalogModels.isNotEmpty()) {
                    item(key = "catalog_header") {
                        SectionHeading(
                            title = "Available Catalogue Models",
                            subtitle = "User-initiated HTTPS downloads from verified repositories."
                        )
                    }

                    items(
                        items = uiState.availableCatalogModels,
                        key = { "catalog_${it.id}" }
                    ) { model ->
                        CatalogModelCard(
                            model = model,
                            wifiOnlyEnabled = uiState.preferences.wifiOnlyDownloads,
                            onDownload = { viewModel.startDownload(model.id) },
                            onPause = { viewModel.pauseDownload(model.id) },
                            onResume = { viewModel.resumeDownload(model.id) },
                            onCancel = { viewModel.cancelDownload(model.id) },
                            onRetry = { viewModel.retryDownload(model.id) },
                            onDetails = { viewModel.openDetails(model.id) }
                        )
                    }
                }

                item(key = "storage_section") {
                    ModelStorageManagementSection(
                        uiState = uiState,
                        onCleanupPartials = viewModel::cleanupPartialDownloads
                    )
                }

                item(key = "settings_section") {
                    ModelSettingsSection(
                        uiState = uiState,
                        onOpenDefaultSelection = viewModel::openDefaultSelectionSheet,
                        onWifiOnlyChanged = viewModel::setWifiOnlyDownloads
                    )
                }
            }
        }

        uiState.selectedDetailsModel?.let { model ->
            ModelDetailsSheet(
                model = model,
                onDismiss = viewModel::closeDetails,
                onVerify = if (model.installedRecord != null) {
                    { viewModel.verifyModel(model.id) }
                } else null
            )
        }

        uiState.pendingDeleteModel?.let { model ->
            DeleteConfirmationDialog(
                model = model,
                onDismiss = viewModel::dismissDeleteConfirmation,
                onConfirm = viewModel::confirmDeleteModel
            )
        }

        if (uiState.showDefaultSelectionSheet) {
            ModelSelectionSheet(
                models = uiState.models,
                currentDefaultId = uiState.preferences.defaultModelId,
                onSelect = viewModel::setDefaultModel,
                onDismiss = viewModel::closeDefaultSelectionSheet
            )
        }
    }
}

@Composable
private fun ModelManagerHeader(
    residentCount: Int,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val palette = LocalModelManagerPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.width(4.dp))
            Column {
                Text(
                    text = "AI Model Manager",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Offline-first · $residentCount/1 resident in RAM",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.mutedLavender
                )
            }
        }
        IconButton(
            onClick = onRefresh,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Refresh model storage & integrity",
                tint = palette.accentPrimary
            )
        }
    }
}

@Composable
private fun ActiveModelOverviewCard(
    uiState: ModelManagerUiState,
    onActivateModel: (String) -> Unit,
    onUnloadModel: () -> Unit
) {
    val palette = LocalModelManagerPalette.current
    val snapshot = uiState.activeSnapshot
    val resident = snapshot.residentModel
    val preferred = snapshot.preferredModel
    val summary = uiState.storageSummary

    GlassCard(accentGlow = resident != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    palette.accentPrimary.copy(alpha = 0.22f),
                                    palette.electricPurple.copy(alpha = 0.28f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = palette.accentPrimary
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = resident?.displayName ?: "No model loaded in RAM",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = describeRuntimeState(snapshot.runtimeState),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (resident != null) palette.success else palette.mutedLavender
                    )
                }
            }
            StatusPill(
                text = "${snapshot.activeResidentModelCount}/1 RAM",
                tint = if (snapshot.activeResidentModelCount == 1) palette.success else palette.mutedLavender
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricTile(
                label = "Installed",
                value = "${summary.installedModelCount} model(s)",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Model Storage",
                value = formatBytesHuman(summary.totalInstalledBytes),
                modifier = Modifier.weight(1f)
            )
        }

        when (val activation = snapshot.activationState) {
            is ActivationState.Switching -> {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = activation.phase.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accentPrimary
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.accentPrimary
                )
            }

            is ActivationState.Failed -> {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = "${activation.error.title}: ${activation.error.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            is ActivationState.Idle -> Unit
        }

        if (resident != null) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onUnloadModel,
                enabled = !uiState.isSwitching,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                border = BorderStroke(1.dp, palette.borderSubtle)
            ) {
                Text("Unload Active Model (Release RAM)")
            }
        } else if (preferred != null && !uiState.isSwitching) {
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onActivateModel(preferred.modelId) },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accentPrimary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Load Saved Model: ${preferred.displayName}")
            }
        }
    }
}

@Composable
private fun ImportModelSection(
    importState: ModelInstallationState,
    onLaunchPicker: () -> Unit,
    onDismissStatus: () -> Unit
) {
    val palette = LocalModelManagerPalette.current
    val isBusy = importState is ModelInstallationState.Inspecting ||
        importState is ModelInstallationState.Copying ||
        importState is ModelInstallationState.Validating

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Manual GGUF Import",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "Copy a compatible .gguf file into TEJAS storage and verify its SHA-256 checksum.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedLavender
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onLaunchPicker,
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            border = BorderStroke(1.dp, palette.accentPrimary.copy(alpha = 0.65f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accentPrimary)
        ) {
            Icon(Icons.Rounded.FileOpen, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isBusy) "Importing..." else "Import .gguf Model via Files")
        }

        when (importState) {
            ModelInstallationState.Idle -> Unit

            is ModelInstallationState.Inspecting -> {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Inspecting ${importState.fileName}...",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accentPrimary
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            is ModelInstallationState.Copying -> {
                Spacer(Modifier.height(10.dp))
                val totalText = importState.totalBytes?.let { " / ${formatBytesHuman(it)}" }.orEmpty()
                Text(
                    text = "Copying ${importState.fileName}: ${formatBytesHuman(importState.bytesCopied)}$totalText",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accentPrimary
                )
                Spacer(Modifier.height(6.dp))
                val total = importState.totalBytes
                if (total != null && total > 0L) {
                    LinearProgressIndicator(
                        progress = { (importState.bytesCopied.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            is ModelInstallationState.Validating -> {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "${importState.fileName}: ${importState.stage.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accentPrimary
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            is ModelInstallationState.Success -> {
                Spacer(Modifier.height(10.dp))
                ImportResultBanner(
                    text = "Imported ${importState.model.displayName} (Local SHA-256 verified)",
                    tint = palette.success,
                    onDismiss = onDismissStatus
                )
            }

            is ModelInstallationState.DuplicateDetected -> {
                Spacer(Modifier.height(10.dp))
                ImportResultBanner(
                    text = "Duplicate skipped: identical SHA-256 already installed as ${importState.existingModel.displayName}.",
                    tint = palette.warning,
                    onDismiss = onDismissStatus
                )
            }

            is ModelInstallationState.Failed -> {
                Spacer(Modifier.height(10.dp))
                ImportResultBanner(
                    text = "${importState.title}: ${importState.message}",
                    tint = MaterialTheme.colorScheme.error,
                    onDismiss = onDismissStatus
                )
            }
        }
    }
}

@Composable
private fun ImportResultBanner(
    text: String,
    tint: Color,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledModelCard(
    model: ModelInfo,
    isSwitching: Boolean,
    onActivate: () -> Unit,
    onUnload: () -> Unit,
    onSetDefault: () -> Unit,
    onVerify: () -> Unit,
    onDetails: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val palette = LocalModelManagerPalette.current
    val record = model.installedRecord ?: return

    GlassCard(accentGlow = model.isResidentInMemory) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "${record.parameterSize} · ${record.quantization} · ${formatBytesHuman(record.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedLavender
                )
            }
            IconButton(
                onClick = onDetails,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = "Model details")
            }
        }

        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusPill(
                text = model.status.label,
                tint = when (model.status) {
                    ModelStatus.ACTIVE_READY, ModelStatus.ACTIVE_GENERATING -> palette.success
                    ModelStatus.FILE_MISSING, ModelStatus.CORRUPT, ModelStatus.ERROR -> MaterialTheme.colorScheme.error
                    else -> palette.accentPrimary
                }
            )
            if (model.isDefault) {
                StatusPill(text = "Default", tint = palette.accentSecondary)
            }
            StatusPill(
                text = record.verificationStatus.label,
                tint = palette.mutedLavender
            )
        }

        Spacer(Modifier.height(12.dp))
        if (model.isDefault) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (model.isResidentInMemory) {
                    OutlinedButton(
                        onClick = onUnload,
                        enabled = !isSwitching,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = "Unload",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Button(
                        onClick = onActivate,
                        enabled = !isSwitching &&
                            model.status != ModelStatus.FILE_MISSING &&
                            model.status != ModelStatus.CORRUPT,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Activate",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onVerify,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = "Verify integrity",
                        tint = palette.accentPrimary
                    )
                }

                IconButton(
                    onClick = onRequestDelete,
                    enabled = model.canDelete && !isSwitching,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete model",
                        tint = if (model.canDelete) MaterialTheme.colorScheme.error else palette.mutedLavender.copy(alpha = 0.4f)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (model.isResidentInMemory) {
                        OutlinedButton(
                            onClick = onUnload,
                            enabled = !isSwitching,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = "Unload",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Button(
                            onClick = onActivate,
                            enabled = !isSwitching &&
                                model.status != ModelStatus.FILE_MISSING &&
                                model.status != ModelStatus.CORRUPT,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accentPrimary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Activate",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onSetDefault,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Default",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onVerify,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = "Verify integrity",
                            tint = palette.accentPrimary
                        )
                    }

                    IconButton(
                        onClick = onRequestDelete,
                        enabled = model.canDelete && !isSwitching,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete model",
                            tint = if (model.canDelete) MaterialTheme.colorScheme.error else palette.mutedLavender.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }

        if (model.isResidentInMemory) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Protected from deletion while active in RAM.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedLavender
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogModelCard(
    model: ModelInfo,
    wifiOnlyEnabled: Boolean,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDetails: () -> Unit
) {
    val palette = LocalModelManagerPalette.current
    val meta = model.metadata
    val dl = model.downloadState

    GlassCard(accentGlow = meta.isRecommendedDefault) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = meta.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "${meta.parameterSize} · ${meta.quantization} · ${formatBytesHuman(meta.approximateSizeBytes)} · ${meta.license.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedLavender
                )
            }
            IconButton(
                onClick = onDetails,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = "View model details")
            }
        }

        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusPill(
                text = meta.compatibility.status.label,
                tint = if (meta.compatibility.status == ModelCompatibilityStatus.VERIFIED_RECOMMENDED) {
                    palette.success
                } else {
                    palette.warning
                }
            )
            if (meta.isRecommendedDefault) {
                StatusPill(text = "Recommended", tint = palette.accentPrimary)
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = meta.compatibility.notes,
            style = MaterialTheme.typography.bodySmall,
            color = palette.mutedLavender
        )

        Spacer(Modifier.height(12.dp))
        when (dl) {
            is ModelDownloadState.Idle,
            is ModelDownloadState.Cancelled,
            is ModelDownloadState.Completed -> {
                Button(
                    onClick = onDownload,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentPrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (wifiOnlyEnabled) "Download (Wi-Fi Only)" else "Download Model")
                }
            }

            is ModelDownloadState.Queued -> {
                Text(
                    text = "Preparing download...",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accentPrimary
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Cancel")
                }
            }

            is ModelDownloadState.Downloading -> {
                val pct = (dl.progressFraction * 100f).toInt()
                val speed = formatSpeedHuman(dl.speedBytesPerSec)
                val eta = formatEtaHuman(dl.etaSeconds)
                val metaLine = buildString {
                    append("$pct% · ${formatBytesHuman(dl.downloadedBytes)} / ${formatBytesHuman(dl.totalBytes)}")
                    speed?.let { append(" · $it") }
                    eta?.let { append(" · $it") }
                }
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accentPrimary
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { dl.progressFraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.accentPrimary
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onPause,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Pause")
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
            }

            is ModelDownloadState.Paused -> {
                val pct = (dl.progressFraction * 100f).toInt()
                Text(
                    text = "${dl.reason} · $pct% (${formatBytesHuman(dl.downloadedBytes)} / ${formatBytesHuman(dl.totalBytes)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.warning
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { dl.progressFraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.warning
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onResume,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Resume")
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                }
            }

            is ModelDownloadState.Verifying -> {
                Text(
                    text = "${dl.stage.label}...",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accentPrimary
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            is ModelDownloadState.Failed -> {
                Text(
                    text = dl.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dl.canRetry) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Retry")
                        }
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Discard")
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelStorageManagementSection(
    uiState: ModelManagerUiState,
    onCleanupPartials: () -> Unit
) {
    val palette = LocalModelManagerPalette.current
    val summary = uiState.storageSummary

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeading(
            title = "Model Storage",
            subtitle = "Manage downloaded weights and temporary staging files."
        )
        Spacer(Modifier.height(8.dp))
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricTile(
                    label = "Models Occupied",
                    value = formatBytesHuman(summary.totalInstalledBytes),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Free Device Space",
                    value = formatBytesHuman(summary.availableDeviceStorageBytes),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Incomplete staging files: ${summary.partialDownloads.size} (${formatBytesHuman(summary.totalPartialDownloadBytes)})",
                style = MaterialTheme.typography.bodySmall,
                color = palette.mutedLavender
            )
            if (summary.partialDownloads.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onCleanupPartials,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Clean Up Incomplete Downloads")
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Directory: ${summary.managedDirectoryPath}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedLavender,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Deleting a model never deletes conversations, notes, documents, OCR pages, or personal memories.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedLavender
            )
        }
    }
}

@Composable
private fun ModelSettingsSection(
    uiState: ModelManagerUiState,
    onOpenDefaultSelection: () -> Unit,
    onWifiOnlyChanged: (Boolean) -> Unit
) {
    val palette = LocalModelManagerPalette.current
    val defaultModelName = uiState.models.firstOrNull { it.isDefault }?.metadata?.displayName
        ?: "Qwen2.5 1.5B Instruct (Recommended)"

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeading(
            title = "Model Settings & Privacy",
            subtitle = "Offline-first defaults and download controls."
        )
        Spacer(Modifier.height(8.dp))
        GlassCard {
            Surface(
                onClick = onOpenDefaultSelection,
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsSuggest,
                            contentDescription = null,
                            tint = palette.accentPrimary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Default Model Preference",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = defaultModelName,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedLavender
                            )
                        }
                    }
                    Text(
                        text = "Change",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accentPrimary
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = palette.borderSubtle.copy(alpha = 0.4f)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = palette.accentPrimary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Wi-Fi Only Downloads",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Prevent multi-hundred MB downloads on cellular data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedLavender
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = uiState.preferences.wifiOnlyDownloads,
                    onCheckedChange = onWifiOnlyChanged
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = palette.borderSubtle.copy(alpha = 0.4f)
            )

            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = palette.success,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Local inference works 100% offline. Internet is accessed only during user-initiated model downloads from the selected repository. TEJAS never uploads personal documents or conversations during downloads and never falls back to cloud inference.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedLavender
                )
            }
        }
    }
}

@Composable
private fun DeleteConfirmationDialog(
    model: ModelInfo,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val sizeText = formatBytesHuman(model.installedRecord?.fileSizeBytes ?: model.metadata.approximateSizeBytes)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${model.metadata.displayName}?") },
        text = {
            Text(
                "This removes the local GGUF weights ($sizeText) from TEJAS storage and reclaims space. Notes, documents, and conversations are not affected."
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSelectionSheet(
    models: List<ModelInfo>,
    currentDefaultId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalModelManagerPalette.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Select Default Model",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            models.forEach { model ->
                val isSelected = model.isDefault || (currentDefaultId == model.id)
                Surface(
                    onClick = { onSelect(model.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) palette.accentPrimary.copy(alpha = 0.14f) else Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) palette.accentPrimary else palette.borderSubtle
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(model.metadata.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${model.metadata.quantization} · ${model.status.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedLavender
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = palette.accentPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassCard(
    accentGlow: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalModelManagerPalette.current
    val backgroundBrush = Brush.verticalGradient(
        listOf(palette.glassFillTop, palette.glassFillBottom)
    )
    val borderBrush = Brush.linearGradient(
        if (accentGlow) {
            listOf(
                palette.accentPrimary.copy(alpha = 0.55f),
                palette.electricPurple.copy(alpha = 0.42f),
                palette.accentSecondary.copy(alpha = 0.28f)
            )
        } else {
            listOf(
                palette.glassBorderCyan.copy(alpha = 0.24f),
                palette.borderSubtle
            )
        }
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderBrush),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(backgroundBrush)
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    val palette = LocalModelManagerPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = palette.mutedLavender
        )
    }
}

@Composable
private fun StatusPill(text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalModelManagerPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.surfaceElevated.copy(alpha = 0.6f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedLavender
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    }
}

private fun describeRuntimeState(state: RuntimeState): String = when (state) {
    RuntimeState.Uninitialized -> "Runtime idle · no model loaded"
    is RuntimeState.Initializing -> "Initializing native llama.cpp model..."
    is RuntimeState.Ready ->
        "Ready · ${state.modelInfo.contextLength} ctx · ${state.modelInfo.threadCount} threads · ${state.modelInfo.loadDurationMs} ms load"
    is RuntimeState.Generating -> "Generating tokens locally"
    is RuntimeState.Cancelling -> "Stopping active generation..."
    is RuntimeState.Error -> "Runtime error: ${state.error.message}"
    RuntimeState.Closed -> "Unloaded · native memory released"
}

