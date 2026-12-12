package com.prem.tejas.data.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.repository.DocumentRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

data class ScanPageSpec(
    val imageFile: File,
    val rotationDegrees: Int = 0,
    val enhanceContrast: Boolean = false
)

sealed interface ScanPdfSaveResult {
    data class Success(val document: Document) : ScanPdfSaveResult
    data class Duplicate(val existingDocument: Document) : ScanPdfSaveResult
    data class Failure(val message: String) : ScanPdfSaveResult
}

@Singleton
class ScannedPdfGenerator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documentRepository: DocumentRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {

    suspend fun createAndSavePdf(
        pages: List<ScanPageSpec>,
        title: String,
        category: DocumentCategory
    ): ScanPdfSaveResult = withContext(ioDispatcher) {
        if (pages.isEmpty()) {
            return@withContext ScanPdfSaveResult.Failure("Capture at least one page before saving.")
        }

        val scanDir = File(context.cacheDir, "scan_work").apply { mkdirs() }
        val safeTitle = title.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { "Scanned_Document" }
        val tempPdfFile = File(scanDir, "$safeTitle.pdf")
        val tempProcessedFiles = ArrayList<File>(pages.size)

        val pdfDocument = PdfDocument()
        try {
            for ((index, pageSpec) in pages.withIndex()) {
                coroutineContext.ensureActive()
                if (!pageSpec.imageFile.exists() || pageSpec.imageFile.length() <= 0L) {
                    return@withContext ScanPdfSaveResult.Failure("Page ${index + 1} image is missing.")
                }

                val processedFile = File(scanDir, "rendered_${index}_${System.nanoTime()}.jpg")
                tempProcessedFiles.add(processedFile)
                ScanImageProcessor.processImageFile(
                    sourceFile = pageSpec.imageFile,
                    outputFile = processedFile,
                    rotationDegrees = pageSpec.rotationDegrees,
                    enhanceContrast = pageSpec.enhanceContrast
                )

                val bitmap = BitmapFactory.decodeFile(processedFile.absolutePath)
                    ?: throw IOException("Unable to decode page ${index + 1} for PDF.")
                try {
                    // Standard 72-dpi PDF page points preserving image aspect ratio (width <= 595 pt A4).
                    val pageWidthPts = 595
                    val pageHeightPts = ((bitmap.height.toFloat() / bitmap.width.toFloat()) * pageWidthPts)
                        .toInt()
                        .coerceIn(200, 1200)
                    val pageInfo = PdfDocument.PageInfo.Builder(
                        pageWidthPts,
                        pageHeightPts,
                        index + 1
                    ).create()
                    val page = pdfDocument.startPage(pageInfo)
                    try {
                        val canvas: Canvas = page.canvas
                        canvas.drawColor(Color.WHITE)
                        val destRect = Rect(0, 0, pageWidthPts, pageHeightPts)
                        canvas.drawBitmap(bitmap, null, destRect, null)
                    } finally {
                        pdfDocument.finishPage(page)
                    }
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }

            FileOutputStream(tempPdfFile).use { out ->
                pdfDocument.writeTo(out)
                out.flush()
            }
        } catch (t: Throwable) {
            return@withContext ScanPdfSaveResult.Failure(
                t.message ?: "Failed to generate PDF from scanned pages."
            )
        } finally {
            runCatching { pdfDocument.close() }
            tempProcessedFiles.forEach { runCatching { it.delete() } }
        }

        try {
            val outcomes = documentRepository.importDocuments(
                uris = listOf(Uri.fromFile(tempPdfFile)),
                defaultCategory = category
            )
            return@withContext when (val outcome = outcomes.firstOrNull()) {
                is DocumentImportOutcome.Imported -> {
                    val savedDoc = outcome.document
                    if (title.isNotBlank() && savedDoc.title != title.trim()) {
                        documentRepository.renameDocument(savedDoc.id, title.trim())
                        val refreshed = documentRepository.getDocumentById(savedDoc.id) ?: savedDoc
                        ScanPdfSaveResult.Success(refreshed)
                    } else {
                        ScanPdfSaveResult.Success(savedDoc)
                    }
                }
                is DocumentImportOutcome.Duplicate -> {
                    ScanPdfSaveResult.Duplicate(outcome.existingDocument)
                }
                is DocumentImportOutcome.UnsupportedFormat -> {
                    ScanPdfSaveResult.Failure("Generated PDF format was rejected.")
                }
                is DocumentImportOutcome.Failed -> {
                    ScanPdfSaveResult.Failure(outcome.reason)
                }
                null -> ScanPdfSaveResult.Failure("Document import produced no outcome.")
            }
        } catch (t: Throwable) {
            return@withContext ScanPdfSaveResult.Failure(
                t.message ?: "Failed to save scanned PDF into Documents."
            )
        } finally {
            runCatching { tempPdfFile.delete() }
        }
    }
}

