package com.prem.tejas.ui.screens.scan

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.data.scan.ScanImageMath
import com.prem.tejas.data.scan.ScanImageProcessor
import com.prem.tejas.data.scan.ScanPageSpec
import com.prem.tejas.data.scan.ScanPdfSaveResult
import com.prem.tejas.data.scan.ScannedPdfGenerator
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.repository.OcrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class DocumentScanViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val pdfGenerator: ScannedPdfGenerator,
    private val ocrRepository: OcrRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DocumentScanUiState(
            documentTitle = defaultScanTitle()
        )
    )
    val uiState: StateFlow<DocumentScanUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<DocumentScanEvent>()
    val events: SharedFlow<DocumentScanEvent> = _events.asSharedFlow()

    private val scanSessionDir: File by lazy {
        File(context.cacheDir, "scan_pages_${UUID.randomUUID()}").apply { mkdirs() }
    }

    fun createCaptureOutputFile(): File =
        File(scanSessionDir, "raw_${System.nanoTime()}.jpg")

    fun setCapturing(capturing: Boolean) {
        _uiState.update { it.copy(isCapturing = capturing) }
    }

    fun onPhotoCaptured(rawFile: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true, errorMessage = null) }
            try {
                val normalizedFile = File(scanSessionDir, "page_${UUID.randomUUID()}.jpg")
                withContext(Dispatchers.IO) {
                    ScanImageProcessor.normalizeCapturedFile(
                        sourceFile = rawFile,
                        outputFile = normalizedFile,
                        enhanceContrast = false
                    )
                    runCatching { rawFile.delete() }
                }

                val newPage = ScannedPageItem(
                    id = UUID.randomUUID().toString(),
                    filePath = normalizedFile.absolutePath
                )

                _uiState.update { current ->
                    val retakeIdx = current.retakingPageIndex
                    if (retakeIdx != null && retakeIdx in current.pages.indices) {
                        val oldFile = File(current.pages[retakeIdx].filePath)
                        runCatching { oldFile.delete() }
                        val updated = current.pages.toMutableList().apply {
                            set(retakeIdx, newPage)
                        }
                        current.copy(
                            pages = updated,
                            selectedPageIndex = retakeIdx,
                            retakingPageIndex = null,
                            isReviewMode = true,
                            isCapturing = false
                        )
                    } else {
                        val updated = current.pages + newPage
                        current.copy(
                            pages = updated,
                            selectedPageIndex = updated.lastIndex,
                            isCapturing = false
                        )
                    }
                }
            } catch (t: Throwable) {
                runCatching { rawFile.delete() }
                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        errorMessage = t.message ?: "Failed to process captured page."
                    )
                }
            }
        }
    }

    fun onCaptureFailed(message: String) {
        _uiState.update {
            it.copy(
                isCapturing = false,
                errorMessage = message
            )
        }
    }

    fun enterReviewMode() {
        val current = _uiState.value
        if (current.pages.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Capture at least one page first.") }
            return
        }
        _uiState.update {
            it.copy(
                isReviewMode = true,
                retakingPageIndex = null,
                selectedPageIndex = current.selectedPageIndex.coerceIn(0, current.pages.lastIndex)
            )
        }
    }

    fun backToCamera() {
        _uiState.update {
            it.copy(isReviewMode = false, retakingPageIndex = null)
        }
    }

    fun selectPage(index: Int) {
        _uiState.update {
            if (index in it.pages.indices) it.copy(selectedPageIndex = index) else it
        }
    }

    fun startRetake(index: Int) {
        if (index !in _uiState.value.pages.indices) return
        _uiState.update {
            it.copy(
                isReviewMode = false,
                retakingPageIndex = index
            )
        }
    }

    fun rotatePage(index: Int) {
        _uiState.update { current ->
            if (index !in current.pages.indices) return@update current
            val updated = current.pages.toMutableList()
            val page = updated[index]
            updated[index] = page.copy(
                rotationDegrees = ScanImageMath.normalizeRotationDegrees(page.rotationDegrees + 90)
            )
            current.copy(pages = updated)
        }
    }

    fun toggleContrast(index: Int) {
        _uiState.update { current ->
            if (index !in current.pages.indices) return@update current
            val updated = current.pages.toMutableList()
            val page = updated[index]
            updated[index] = page.copy(enhanceContrast = !page.enhanceContrast)
            current.copy(pages = updated)
        }
    }

    fun movePageLeft(index: Int) {
        _uiState.update { current ->
            if (index <= 0 || index !in current.pages.indices) return@update current
            val updated = current.pages.toMutableList()
            val item = updated.removeAt(index)
            updated.add(index - 1, item)
            current.copy(pages = updated, selectedPageIndex = index - 1)
        }
    }

    fun movePageRight(index: Int) {
        _uiState.update { current ->
            if (index < 0 || index >= current.pages.lastIndex) return@update current
            val updated = current.pages.toMutableList()
            val item = updated.removeAt(index)
            updated.add(index + 1, item)
            current.copy(pages = updated, selectedPageIndex = index + 1)
        }
    }

    fun removePage(index: Int) {
        _uiState.update { current ->
            if (index !in current.pages.indices) return@update current
            val removed = current.pages[index]
            runCatching { File(removed.filePath).delete() }
            val updated = current.pages.toMutableList().apply { removeAt(index) }
            if (updated.isEmpty()) {
                current.copy(
                    pages = emptyList(),
                    selectedPageIndex = 0,
                    isReviewMode = false
                )
            } else {
                current.copy(
                    pages = updated,
                    selectedPageIndex = index.coerceAtMost(updated.lastIndex)
                )
            }
        }
    }

    fun onTitleChanged(title: String) {
        _uiState.update { it.copy(documentTitle = title) }
    }

    fun onCategorySelected(category: DocumentCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun saveScannedPdf(runOcrImmediately: Boolean) {
        val current = _uiState.value
        if (current.isSaving) return
        if (current.pages.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Capture at least one page before saving.") }
            return
        }

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            val specs = current.pages.map {
                ScanPageSpec(
                    imageFile = File(it.filePath),
                    rotationDegrees = it.rotationDegrees,
                    enhanceContrast = it.enhanceContrast
                )
            }
            when (
                val result = pdfGenerator.createAndSavePdf(
                    pages = specs,
                    title = current.documentTitle,
                    category = current.selectedCategory
                )
            ) {
                is ScanPdfSaveResult.Success -> {
                    _uiState.update { it.copy(isSaving = false) }
                    if (runOcrImmediately) {
                        runCatching { ocrRepository.startOcr(result.document.id) }
                        _events.emit(DocumentScanEvent.SavedAndStartOcr(result.document.id))
                    } else {
                        _events.emit(DocumentScanEvent.ShowMessage("Scanned PDF saved to Documents"))
                        _events.emit(DocumentScanEvent.SavedToDocuments(result.document.id))
                    }
                }
                is ScanPdfSaveResult.Duplicate -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = "An identical PDF (\"${result.existingDocument.title}\") already exists in Documents."
                        )
                    }
                }
                is ScanPdfSaveResult.Failure -> {
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { scanSessionDir.deleteRecursively() }
    }

    private fun defaultScanTitle(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.US)
        return "Scan ${formatter.format(Date())}"
    }
}

