package com.prem.tejas.ui.screens.pdfviewer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.data.pdf.PdfPageMath
import com.prem.tejas.domain.model.PdfFitMode
import com.prem.tejas.domain.model.PdfViewerError
import com.prem.tejas.ui.components.PdfPasswordDialog
import com.prem.tejas.ui.theme.TejasSpacing
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfViewerScreen(
    documentId: Long,
    onBack: () -> Unit,
    initialPageNumber: Int = 1,
    onOpenOcr: (() -> Unit)? = null,
    viewModel: PdfViewerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx().roundToInt() }

    LaunchedEffect(documentId, initialPageNumber) {
        viewModel.loadDocument(documentId, screenWidthPx, initialPageNumber)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        // Compact Viewer Toolbar
        Surface(
            color = colors.surface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TejasSpacing.sm, vertical = TejasSpacing.xs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceVariant.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.onSurface
                            )
                        }
                        Text(
                            text = uiState.documentTitle.ifEmpty { "PDF Viewer" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = colors.onSurface
                        )
                    }

                    if (uiState.pageCount > 0 && uiState.error == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = viewModel::zoomOut,
                                enabled = uiState.zoomScale > PdfPageMath.MIN_ZOOM
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomOut,
                                    contentDescription = "Zoom out"
                                )
                            }
                            Text(
                                text = "${(uiState.zoomScale * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { viewModel.resetZoom() }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                            IconButton(
                                onClick = viewModel::zoomIn,
                                enabled = uiState.zoomScale < PdfPageMath.MAX_ZOOM
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomIn,
                                    contentDescription = "Zoom in"
                                )
                            }
                            IconButton(
                                onClick = {
                                    val next = if (uiState.fitMode == PdfFitMode.FIT_PAGE) {
                                        PdfFitMode.FIT_WIDTH
                                    } else {
                                        PdfFitMode.FIT_PAGE
                                    }
                                    viewModel.setFitMode(next)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FitScreen,
                                    contentDescription = "Toggle fit mode",
                                    tint = if (uiState.fitMode == PdfFitMode.FIT_WIDTH) {
                                        colors.primary
                                    } else {
                                        colors.onSurfaceVariant
                                    }
                                )
                            }
                            if (onOpenOcr != null) {
                                IconButton(onClick = onOpenOcr) {
                                    Icon(
                                        imageVector = Icons.Rounded.DocumentScanner,
                                        contentDescription = "OCR text extraction",
                                        tint = colors.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Main PDF Viewport
        var viewportSize by remember { mutableStateOf(IntSize.Zero) }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { viewportSize = it },
            contentAlignment = Alignment.Center
        ) {
            val error = uiState.error
            val rendered = uiState.renderedPage

            when {
                uiState.isLoading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                    ) {
                        CircularProgressIndicator(color = colors.primary)
                        Text(
                            text = "Opening PDF...",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                error != null -> {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(TejasSpacing.lg)
                    ) {
                        Column(
                            modifier = Modifier.padding(TejasSpacing.xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = colors.error,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = error.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = error.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(TejasSpacing.xs))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(
                                    TejasSpacing.sm,
                                    Alignment.CenterHorizontally
                                ),
                                verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                            ) {
                                OutlinedButton(onClick = onBack) {
                                    Text("Back", maxLines = 1, softWrap = false)
                                }
                                if (error == PdfViewerError.EncryptedOrPasswordProtected ||
                                    error == PdfViewerError.IncorrectPassword
                                ) {
                                    Button(onClick = viewModel::showPasswordPrompt) {
                                        Text("Enter Password", maxLines = 1, softWrap = false)
                                    }
                                } else {
                                    Button(onClick = viewModel::retry) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }

                rendered != null -> {
                    val contentScale = if (uiState.fitMode == PdfFitMode.FIT_WIDTH) {
                        ContentScale.FillWidth
                    } else {
                        ContentScale.Fit
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(uiState.currentPageIndex, uiState.fitMode) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (uiState.zoomScale > 1.05f) {
                                            viewModel.resetZoom()
                                        } else {
                                            viewModel.zoomIn()
                                        }
                                    }
                                )
                            }
                            .pointerInput(uiState.currentPageIndex, uiState.fitMode) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    viewModel.onTransformGesture(
                                        zoomChange = zoom,
                                        panX = pan.x,
                                        panY = pan.y,
                                        viewportWidth = viewportSize.width.toFloat(),
                                        viewportHeight = viewportSize.height.toFloat()
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val pageBitmap = rendered.bitmap
                        if (pageBitmap != null) {
                            Surface(
                                color = Color.White,
                                shadowElevation = 4.dp,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier
                                    .padding(TejasSpacing.sm)
                                    .graphicsLayer {
                                        scaleX = uiState.zoomScale
                                        scaleY = uiState.zoomScale
                                        translationX = uiState.panOffsetX
                                        translationY = uiState.panOffsetY
                                    }
                            ) {
                                Image(
                                    bitmap = pageBitmap.asImageBitmap(),
                                    contentDescription = "PDF page ${uiState.currentPageNumber}",
                                    contentScale = contentScale,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        if (uiState.isPageRendering) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Page Navigation Bar
        if (uiState.pageCount > 0 && uiState.error == null) {
            Surface(
                color = colors.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = viewModel::goToPreviousPage,
                        enabled = uiState.canGoPrevious
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous page"
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = viewModel::openGoToPageDialog)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Page ${uiState.currentPageNumber} / ${uiState.pageCount}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurface
                            )
                            Text(
                                text = uiState.fitMode.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary
                            )
                        }
                    }

                    IconButton(
                        onClick = viewModel::goToNextPage,
                        enabled = uiState.canGoNext
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next page"
                        )
                    }
                }
            }
        }
    }

    if (uiState.showGoToPageDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissGoToPageDialog,
            title = { Text("Go to Page") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                    OutlinedTextField(
                        value = uiState.goToPageInput,
                        onValueChange = viewModel::onGoToPageInputChanged,
                        label = { Text("Page (1–${uiState.pageCount})") },
                        singleLine = true,
                        isError = uiState.goToPageError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (uiState.goToPageError != null) {
                        Text(
                            text = uiState.goToPageError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmGoToPage) {
                    Text("Go")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissGoToPageDialog) {
                    Text("Cancel")
                }
            }
        )
    }

    if (uiState.showPasswordDialog) {
        PdfPasswordDialog(
            documentTitle = uiState.documentTitle,
            isUnlocking = uiState.isUnlockingPassword,
            errorMessage = uiState.passwordError,
            onUnlock = viewModel::unlockWithPassword,
            onDismiss = viewModel::dismissPasswordPrompt
        )
    }
}
