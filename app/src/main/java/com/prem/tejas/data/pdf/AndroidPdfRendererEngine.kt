package com.prem.tejas.data.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.storage.PrivateDocumentStorageManager
import com.prem.tejas.domain.model.PdfViewerError
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Native Android PdfRenderer-backed engine with offline PdfBox fallback for
 * encrypted / password-protected PDFs.
 * Password buffers are kept in memory only during open and zeroed immediately.
 */
@Singleton
class AndroidPdfRendererEngine @Inject constructor(
    private val storageManager: PrivateDocumentStorageManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : PdfRendererEngine {

    override suspend fun open(localFilePath: String): PdfOpenResult = withContext(ioDispatcher) {
        openInternal(localFilePath, password = null)
    }

    override suspend fun openWithPassword(
        localFilePath: String,
        password: CharArray
    ): PdfOpenResult = withContext(ioDispatcher) {
        try {
            openInternal(localFilePath, password = password)
        } finally {
            password.fill('\u0000')
        }
    }

    private fun openInternal(localFilePath: String, password: CharArray?): PdfOpenResult {
        if (!storageManager.fileExists(localFilePath)) {
            return PdfOpenResult.Failure(PdfViewerError.MissingFile)
        }
        val file = File(localFilePath)
        if (file.length() <= 0L) {
            return PdfOpenResult.Failure(PdfViewerError.EmptyDocument)
        }

        if (password == null) {
            var descriptor: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(descriptor)
                if (renderer.pageCount <= 0) {
                    renderer.close()
                    descriptor.close()
                    return PdfOpenResult.Failure(PdfViewerError.EmptyDocument)
                }
                return PdfOpenResult.Success(
                    NativePdfDocumentSession(
                        descriptor = descriptor,
                        renderer = renderer,
                        ioDispatcher = ioDispatcher
                    )
                )
            } catch (_: SecurityException) {
                runCatching { renderer?.close() }
                runCatching { descriptor?.close() }
                // Fall through to PdfBox to handle owner-locked or user-password-protected PDFs.
            } catch (_: IOException) {
                runCatching { renderer?.close() }
                runCatching { descriptor?.close() }
                return PdfOpenResult.Failure(PdfViewerError.CorruptedOrInvalid())
            } catch (_: Throwable) {
                runCatching { renderer?.close() }
                runCatching { descriptor?.close() }
                return PdfOpenResult.Failure(PdfViewerError.CorruptedOrInvalid())
            }
        }

        return openWithPdfBox(file, password)
    }

    private fun openWithPdfBox(file: File, password: CharArray?): PdfOpenResult {
        val passStr = password?.let { String(it) } ?: ""
        var document: PDDocument? = null
        return try {
            document = PDDocument.load(file, passStr)
            if (document.numberOfPages <= 0) {
                document.close()
                PdfOpenResult.Failure(PdfViewerError.EmptyDocument)
            } else {
                PdfOpenResult.Success(
                    PdfBoxDocumentSession(
                        document = document,
                        ioDispatcher = ioDispatcher
                    )
                )
            }
        } catch (_: InvalidPasswordException) {
            runCatching { document?.close() }
            if (password == null) {
                PdfOpenResult.Failure(PdfViewerError.EncryptedOrPasswordProtected)
            } else {
                PdfOpenResult.Failure(PdfViewerError.IncorrectPassword)
            }
        } catch (_: UnsupportedOperationException) {
            runCatching { document?.close() }
            PdfOpenResult.Failure(PdfViewerError.UnsupportedEncryption)
        } catch (_: IOException) {
            runCatching { document?.close() }
            PdfOpenResult.Failure(PdfViewerError.CorruptedOrInvalid())
        } catch (_: OutOfMemoryError) {
            runCatching { document?.close() }
            PdfOpenResult.Failure(PdfViewerError.RenderFailed("Insufficient memory to open this PDF."))
        } catch (_: Throwable) {
            runCatching { document?.close() }
            PdfOpenResult.Failure(PdfViewerError.CorruptedOrInvalid())
        }
    }

    private class NativePdfDocumentSession(
        private val descriptor: ParcelFileDescriptor,
        private val renderer: PdfRenderer,
        private val ioDispatcher: CoroutineDispatcher
    ) : PdfDocumentSession {

        private val mutex = Mutex()
        private var closed = false
        private val cache = object : LruCache<Int, PdfRenderedPage>(MAX_CACHED_PAGES) {}

        override val pageCount: Int = renderer.pageCount

        override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): PdfRenderResult =
            withContext(ioDispatcher) {
                if (pageIndex !in 0 until pageCount) {
                    return@withContext PdfRenderResult.Failure(
                        PdfViewerError.RenderFailed("Page ${pageIndex + 1} is out of range.")
                    )
                }

                mutex.withLock {
                    coroutineContext.ensureActive()
                    if (closed) {
                        return@withContext PdfRenderResult.Failure(
                            PdfViewerError.RenderFailed("PDF session is closed.")
                        )
                    }

                    cache.get(pageIndex)?.let { cached ->
                        if (cached.bitmap != null && !cached.bitmap.isRecycled) {
                            return@withContext PdfRenderResult.Success(cached)
                        } else {
                            cache.remove(pageIndex)
                        }
                    }

                    try {
                        renderer.openPage(pageIndex).use { page ->
                            coroutineContext.ensureActive()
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
                            } catch (t: Throwable) {
                                bitmap.recycle()
                                throw t
                            }

                            val rendered = PdfRenderedPage(
                                pageIndex = pageIndex,
                                bitmap = bitmap,
                                pageWidthPts = page.width,
                                pageHeightPts = page.height
                            )
                            cache.put(pageIndex, rendered)
                            PdfRenderResult.Success(rendered)
                        }
                    } catch (_: OutOfMemoryError) {
                        cache.evictAll()
                        PdfRenderResult.Failure(
                            PdfViewerError.RenderFailed("Insufficient memory to render page ${pageIndex + 1}.")
                        )
                    } catch (t: Throwable) {
                        PdfRenderResult.Failure(
                            PdfViewerError.RenderFailed(
                                t.message ?: "Unable to render page ${pageIndex + 1}."
                            )
                        )
                    }
                }
            }

        override fun close() {
            if (closed) return
            closed = true
            cache.evictAll()
            runCatching { renderer.close() }
            runCatching { descriptor.close() }
        }
    }

    private class PdfBoxDocumentSession(
        private val document: PDDocument,
        private val ioDispatcher: CoroutineDispatcher
    ) : PdfDocumentSession {

        private val mutex = Mutex()
        private val pdfRenderer = PDFRenderer(document)
        private var closed = false
        private val cache = object : LruCache<Int, PdfRenderedPage>(MAX_CACHED_PAGES) {}

        override val pageCount: Int = document.numberOfPages

        override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): PdfRenderResult =
            withContext(ioDispatcher) {
                if (pageIndex !in 0 until pageCount) {
                    return@withContext PdfRenderResult.Failure(
                        PdfViewerError.RenderFailed("Page ${pageIndex + 1} is out of range.")
                    )
                }

                mutex.withLock {
                    coroutineContext.ensureActive()
                    if (closed) {
                        return@withContext PdfRenderResult.Failure(
                            PdfViewerError.RenderFailed("PDF session is closed.")
                        )
                    }

                    cache.get(pageIndex)?.let { cached ->
                        if (cached.bitmap != null && !cached.bitmap.isRecycled) {
                            return@withContext PdfRenderResult.Success(cached)
                        } else {
                            cache.remove(pageIndex)
                        }
                    }

                    try {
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
                        val bitmap = pdfRenderer.renderImage(pageIndex, scale, ImageType.ARGB)
                        val rendered = PdfRenderedPage(
                            pageIndex = pageIndex,
                            bitmap = bitmap,
                            pageWidthPts = pageWidthPts,
                            pageHeightPts = pageHeightPts
                        )
                        cache.put(pageIndex, rendered)
                        PdfRenderResult.Success(rendered)
                    } catch (_: OutOfMemoryError) {
                        cache.evictAll()
                        PdfRenderResult.Failure(
                            PdfViewerError.RenderFailed("Insufficient memory to render page ${pageIndex + 1}.")
                        )
                    } catch (t: Throwable) {
                        PdfRenderResult.Failure(
                            PdfViewerError.RenderFailed(
                                t.message ?: "Unable to render page ${pageIndex + 1}."
                            )
                        )
                    }
                }
            }

        override fun close() {
            if (closed) return
            closed = true
            cache.evictAll()
            runCatching { document.close() }
        }
    }

    companion object {
        private const val MAX_CACHED_PAGES = 3
    }
}
