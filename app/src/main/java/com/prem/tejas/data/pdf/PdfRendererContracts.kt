package com.prem.tejas.data.pdf

import android.graphics.Bitmap
import com.prem.tejas.domain.model.PdfViewerError
import java.io.Closeable

data class PdfRenderedPage(
    val pageIndex: Int,
    val bitmap: Bitmap?,
    val pageWidthPts: Int,
    val pageHeightPts: Int
)

sealed interface PdfOpenResult {
    data class Success(val session: PdfDocumentSession) : PdfOpenResult
    data class Failure(val error: PdfViewerError) : PdfOpenResult
}

sealed interface PdfRenderResult {
    data class Success(val page: PdfRenderedPage) : PdfRenderResult
    data class Failure(val error: PdfViewerError) : PdfRenderResult
}

interface PdfDocumentSession : Closeable {
    val pageCount: Int
    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): PdfRenderResult
}

interface PdfRendererEngine {
    suspend fun open(localFilePath: String): PdfOpenResult
    suspend fun openWithPassword(localFilePath: String, password: CharArray): PdfOpenResult =
        open(localFilePath)
}
