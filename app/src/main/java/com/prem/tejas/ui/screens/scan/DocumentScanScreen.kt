package com.prem.tejas.ui.screens.scan

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasTextField
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun DocumentScanScreen(
    onBack: () -> Unit,
    onSavedToDocuments: (Long) -> Unit,
    onSavedAndRunOcr: (Long) -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: DocumentScanViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val materialColors = MaterialTheme.colorScheme

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraPermissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        cameraPermissionRequested = true
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !cameraPermissionRequested) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is DocumentScanEvent.ShowMessage -> onShowMessage(event.message)
                is DocumentScanEvent.SavedToDocuments -> onSavedToDocuments(event.documentId)
                is DocumentScanEvent.SavedAndStartOcr -> onSavedAndRunOcr(event.documentId)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = TejasSpacing.md)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TejasSpacing.md, bottom = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                IconButton(
                    onClick = {
                        if (uiState.isReviewMode) {
                            viewModel.backToCamera()
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(materialColors.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = materialColors.onSurface
                    )
                }
                Column {
                    Text(
                        text = if (uiState.isReviewMode) "Review Scanned PDF" else "Scan Document",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = materialColors.onSurface
                    )
                    Text(
                        text = if (uiState.retakingPageIndex != null) {
                            "Retaking page ${uiState.retakingPageIndex!! + 1}"
                        } else {
                            "${uiState.pages.size} page${if (uiState.pages.size == 1) "" else "s"} captured"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = materialColors.onSurfaceVariant
                    )
                }
            }

            if (!uiState.isReviewMode && uiState.pages.isNotEmpty()) {
                Button(
                    onClick = viewModel::enterReviewMode,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Review (${uiState.pages.size})")
                }
            }
        }

        when {
            !hasCameraPermission -> {
                CameraPermissionRationaleCard(
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onBack = onBack
                )
            }

            uiState.isReviewMode && uiState.pages.isNotEmpty() -> {
                ScanReviewContent(
                    uiState = uiState,
                    onSelectPage = viewModel::selectPage,
                    onRotatePage = viewModel::rotatePage,
                    onToggleContrast = viewModel::toggleContrast,
                    onMoveLeft = viewModel::movePageLeft,
                    onMoveRight = viewModel::movePageRight,
                    onRetake = viewModel::startRetake,
                    onRemove = viewModel::removePage,
                    onAddMorePages = viewModel::backToCamera,
                    onTitleChanged = viewModel::onTitleChanged,
                    onCategorySelected = viewModel::onCategorySelected,
                    onSavePdf = { viewModel.saveScannedPdf(runOcrImmediately = false) },
                    onSaveAndRunOcr = { viewModel.saveScannedPdf(runOcrImmediately = true) }
                )
            }

            else -> {
                CameraCaptureContent(
                    uiState = uiState,
                    createOutputFile = viewModel::createCaptureOutputFile,
                    onCapturingChanged = viewModel::setCapturing,
                    onPhotoCaptured = viewModel::onPhotoCaptured,
                    onCaptureError = viewModel::onCaptureFailed,
                    onSelectThumbnail = { index ->
                        viewModel.selectPage(index)
                        viewModel.enterReviewMode()
                    }
                )
            }
        }
    }

    val error = uiState.errorMessage
    if (error != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            title = { Text("Scan Notice") },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissError) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun CameraPermissionRationaleCard(
    onRequestPermission: () -> Unit,
    onBack: () -> Unit
) {
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(TejasSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "Camera Permission Needed",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = materialColors.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "TEJAS uses your camera locally to scan pages into a private PDF on this device. Nothing is uploaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = materialColors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                    OutlinedButton(onClick = onBack) {
                        Text("Cancel")
                    }
                    Button(onClick = onRequestPermission) {
                        Text("Allow Camera")
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraCaptureContent(
    uiState: DocumentScanUiState,
    createOutputFile: () -> java.io.File,
    onCapturingChanged: (Boolean) -> Unit,
    onPhotoCaptured: (java.io.File) -> Unit,
    onCaptureError: (String) -> Unit,
    onSelectThumbnail: (Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black)
        ) {
            if (cameraError != null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cameraError.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(TejasSpacing.lg)
                    )
                }
            } else {
                val previewView = remember {
                    PreviewView(context).apply {
                        scaleType = PreviewView.ScaleType.FIT_CENTER
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    val executor = ContextCompat.getMainExecutor(context)
                    var provider: ProcessCameraProvider? = null
                    cameraProviderFuture.addListener({
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            provider = cameraProvider
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .build()
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                capture
                            )
                            imageCapture = capture
                            cameraError = null
                        } catch (t: Throwable) {
                            cameraError = t.message ?: "Back camera unavailable on this device."
                        }
                    }, executor)

                    onDispose {
                        runCatching { provider?.unbindAll() }
                    }
                }

                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (uiState.isCapturing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.accentPrimary)
                }
            }
        }

        if (uiState.pages.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
            ) {
                uiState.pages.forEachIndexed { index, page ->
                    val thumb = remember(page.filePath) {
                        BitmapFactory.decodeFile(
                            page.filePath,
                            BitmapFactory.Options().apply { inSampleSize = 4 }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = 1.5.dp,
                                color = colors.accentPrimary.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectThumbnail(index) }
                    ) {
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = "Page ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationZ = page.rotationDegrees.toFloat() }
                            )
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(bottomEnd = 8.dp)
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }

        // Shutter Controls
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = TejasSpacing.sm),
            contentAlignment = Alignment.Center
        ) {
            Button(
                onClick = {
                    val capture = imageCapture
                    if (capture == null) {
                        onCaptureError("Camera is not ready yet.")
                        return@Button
                    }
                    onCapturingChanged(true)
                    val outFile = createOutputFile()
                    val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                    capture.takePicture(
                        outputOptions,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                onPhotoCaptured(outFile)
                            }

                            override fun onError(exception: ImageCaptureException) {
                                runCatching { outFile.delete() }
                                onCaptureError(exception.message ?: "Photo capture failed.")
                            }
                        }
                    )
                },
                enabled = !uiState.isCapturing && imageCapture != null,
                shape = CircleShape,
                modifier = Modifier.height(54.dp)
            ) {
                Icon(imageVector = Icons.Rounded.CameraAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.retakingPageIndex != null) {
                        "Capture Replacement"
                    } else {
                        "Capture Page"
                    }
                )
            }
        }
    }
}

@Composable
private fun ScanReviewContent(
    uiState: DocumentScanUiState,
    onSelectPage: (Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onToggleContrast: (Int) -> Unit,
    onMoveLeft: (Int) -> Unit,
    onMoveRight: (Int) -> Unit,
    onRetake: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onAddMorePages: () -> Unit,
    onTitleChanged: (String) -> Unit,
    onCategorySelected: (DocumentCategory) -> Unit,
    onSavePdf: () -> Unit,
    onSaveAndRunOcr: () -> Unit
) {
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme
    val selectedIndex = uiState.selectedPageIndex.coerceIn(0, uiState.pages.lastIndex)
    val selectedPage = uiState.pages[selectedIndex]

    val previewBitmap = remember(selectedPage.filePath) {
        BitmapFactory.decodeFile(
            selectedPage.filePath,
            BitmapFactory.Options().apply { inSampleSize = 2 }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
    ) {
        // Page Preview
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.Black.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, materialColors.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Page ${selectedIndex + 1} preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(TejasSpacing.xs)
                        .graphicsLayer {
                            rotationZ = selectedPage.rotationDegrees.toFloat()
                        }
                )
            }
        }

        // Page editing toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { onRotatePage(selectedIndex) },
                enabled = !uiState.isSaving
            ) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Rotate")
            }

            FilterChip(
                selected = selectedPage.enhanceContrast,
                onClick = { onToggleContrast(selectedIndex) },
                enabled = !uiState.isSaving,
                label = { Text("Enhance Text") },
                leadingIcon = {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )

            IconButton(
                onClick = { onMoveLeft(selectedIndex) },
                enabled = !uiState.isSaving && selectedIndex > 0
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Move left")
            }
            IconButton(
                onClick = { onMoveRight(selectedIndex) },
                enabled = !uiState.isSaving && selectedIndex < uiState.pages.lastIndex
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Move right")
            }

            OutlinedButton(
                onClick = { onRetake(selectedIndex) },
                enabled = !uiState.isSaving
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Retake")
            }

            OutlinedButton(
                onClick = { onRemove(selectedIndex) },
                enabled = !uiState.isSaving
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Remove")
            }
        }

        // Page selector chips + Add page
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            uiState.pages.forEachIndexed { idx, _ ->
                FilterChip(
                    selected = idx == selectedIndex,
                    onClick = { onSelectPage(idx) },
                    label = { Text("Page ${idx + 1}") }
                )
            }
            OutlinedButton(
                onClick = onAddMorePages,
                enabled = !uiState.isSaving
            ) {
                Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Page")
            }
        }

        // Document title & Category
        TejasTextField(
            value = uiState.documentTitle,
            onValueChange = onTitleChanged,
            placeholder = "Document title",
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            DocumentCategory.entries.forEach { category ->
                FilterChip(
                    selected = uiState.selectedCategory == category,
                    onClick = { onCategorySelected(category) },
                    enabled = !uiState.isSaving,
                    label = { Text(category.label) }
                )
            }
        }

        // Save Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = TejasSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            OutlinedButton(
                onClick = onSavePdf,
                enabled = !uiState.isSaving,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Save PDF")
            }
            Button(
                onClick = onSaveAndRunOcr,
                enabled = !uiState.isSaving,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (uiState.isSaving) {
                    CircularProgressIndicator(
                        color = materialColors.onPrimary,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save & Run OCR")
                }
            }
        }
    }
}

