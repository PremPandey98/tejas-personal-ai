package com.prem.tejas.data.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.pdf.PdfPageMath
import com.prem.tejas.data.storage.PrivateDocumentStorageManager
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

class PdfPasswordRequiredException :
    IOException("This PDF is password-protected. Enter the password to unlock and run OCR.")

class PdfIncorrectPasswordException :
    IOException("Incorrect PDF password. Please try again.")

class PdfUnsupportedEncryptionException :
    IOException("This PDF uses an unsupported encryption method.")

interface OcrPdfSession : Closeable {
    val pageCount: Int
    suspend fun renderPageBitmap(pageIndex: Int, targetWidthPx: Int): Bitmap?
}

interface OcrPdfOpener {
    suspend fun open(localFilePath: String): OcrPdfSession
    suspend fun openWithPassword(localFilePath: String, password: CharArray): OcrPdfSession =
        open(localFilePath)
}

@Singleton
class AndroidOcrPdfOpener @Inject constructor(
    private val storageManager: PrivateDocumentStorageManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : OcrPdfOpener {

    override suspend fun open(localFilePath: String): OcrPdfSession = withContext(ioDispatcher) {
        openInternal(localFilePath, password = null)
    }

    override suspend fun openWithPassword(
        localFilePath: String,
        password: CharArray
    ): OcrPdfSession = withContext(ioDispatcher) {
        try {
            openInternal(localFilePath, password = password)
        } finally {
            password.fill('\u0000')
        }
    }

    private fun openInternal(localFilePath: String, password: CharArray?): OcrPdfSession {
        if (!storageManager.fileExists(localFilePath)) {
            throw IOException("PDF file is missing from private storage.")
        }
        val file = File(localFilePath)
        if (file.length() <= 0L) {
            throw IOException("PDF file is empty.")
        }

        if (password == null) {
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                val renderer = PdfRenderer(descriptor)
                if (renderer.pageCount <= 0) {
                    runCatching { renderer.close() }
                    runCatching { descriptor.close() }
                    throw IOException("PDF contains zero pages.")
                }
                return NativeOcrPdfSession(descriptor, renderer, ioDispatcher)
            } catch (_: SecurityException) {
                runCatching { descriptor.close() }
                // Fall through to PdfBox to detect owner-locked vs password-protected PDF.
            } catch (t: Throwable) {
                runCatching { descriptor.close() }
                throw t
            }
        }

        return openWithPdfBox(file, password)
    }

    private fun openWithPdfBox(file: File, password: CharArray?): OcrPdfSession {
        val passStr = password?.let { String(it) } ?: ""
        var document: PDDocument? = null
        try {
            document = PDDocument.load(file, passStr)
            if (document.numberOfPages <= 0) {
                document.close()
                throw IOException("PDF contains zero pages.")
            }
            return PdfBoxOcrPdfSession(document, ioDispatcher)
        } catch (_: InvalidPasswordException) {
            runCatching { document?.close() }
            if (password == null) {
                throw PdfPasswordRequiredException()
            } else {
                throw PdfIncorrectPasswordException()
            }
        } catch (_: UnsupportedOperationException) {
            runCatching { document?.close() }
            throw PdfUnsupportedEncryptionException()
        } catch (t: Throwable) {
            runCatching { document?.close() }
            throw t
        }
    }

    private class NativeOcrPdfSession(
        private val descriptor: ParcelFileDescriptor,
        private val renderer: PdfRenderer,
        private val ioDispatcher: CoroutineDispatcher
    ) : OcrPdfSession {

        override val pageCount: Int = renderer.pageCount

        override suspend fun renderPageBitmap(pageIndex: Int, targetWidthPx: Int): Bitmap =
            withContext(ioDispatcher) {
                renderer.openPage(pageIndex).use { page ->
                    val dims = PdfPageMath.calculateBitmapSize(
                        pageWidthPts = page.width,
                        pageHeightPts = page.height,
                        targetWidthPx = targetWidthPx
                    )
                    val bitmap = Bitmap.createBitmap(
                        dims.widthPx,
                        dims.heightPx,
                        Bitmap.Config.ARGB_8888
                    )
                    try {
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(
                            bitmap,
                            null,
                            null,
                            PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                        )
                        bitmap
                    } catch (t: Throwable) {
                        bitmap.recycle()
                        throw t
                    }
                }
            }

        override fun close() {
            runCatching { renderer.close() }
            runCatching { descriptor.close() }
        }
    }

    private class PdfBoxOcrPdfSession(
        private val document: PDDocument,
        private val ioDispatcher: CoroutineDispatcher
    ) : OcrPdfSession {

        private val pdfRenderer = PDFRenderer(document)
        override val pageCount: Int = document.numberOfPages

        override suspend fun renderPageBitmap(pageIndex: Int, targetWidthPx: Int): Bitmap =
            withContext(ioDispatcher) {
                val page = document.getPage(pageIndex)
                val mediaBox = page.mediaBox ?: page.cropBox
                val pageWidthPts = mediaBox.width.toInt().coerceAtLeast(1)
                val pageHeightPts = mediaBox.height.toInt().coerceAtLeast(1)
                val dims = PdfPageMath.calculateBitmapSize(
                    pageWidthPts = pageWidthPts,
                    pageHeightPts = pageHeightPts,
                    targetWidthPx = targetWidthPx
                )
                val scale = (dims.widthPx.toFloat() / pageWidthPts.toFloat()).coerceIn(0.5f, 4f)
                val rendered = pdfRenderer.renderImage(pageIndex, scale, ImageType.ARGB)
                val whiteBacked = Bitmap.createBitmap(
                    rendered.width,
                    rendered.height,
                    Bitmap.Config.ARGB_8888
                )
                try {
                    val canvas = Canvas(whiteBacked)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(rendered, 0f, 0f, null)
                    whiteBacked
                } finally {
                    if (!rendered.isRecycled) rendered.recycle()
                }
            }

        override fun close() {
            runCatching { document.close() }
        }
    }
}
