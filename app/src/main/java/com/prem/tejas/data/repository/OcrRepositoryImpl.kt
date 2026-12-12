package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.dao.OcrDao
import com.prem.tejas.data.local.entity.DocumentOcrPageEntity
import com.prem.tejas.data.local.entity.DocumentOcrStatusEntity
import com.prem.tejas.data.mapper.OcrMapper
import com.prem.tejas.data.ocr.OcrEngine
import com.prem.tejas.data.ocr.OcrPdfOpener
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.OcrPageResult
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.domain.repository.DocumentRepository
import com.prem.tejas.domain.repository.OcrRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OcrRepositoryImpl internal constructor(
    private val documentRepository: DocumentRepository,
    private val ocrDao: OcrDao,
    private val pdfOpener: OcrPdfOpener,
    private val ocrEngine: OcrEngine,
    private val ioDispatcher: CoroutineDispatcher,
    private val processingScope: CoroutineScope
) : OcrRepository {

    @Inject
    constructor(
        documentRepository: DocumentRepository,
        ocrDao: OcrDao,
        pdfOpener: OcrPdfOpener,
        ocrEngine: OcrEngine,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(
        documentRepository = documentRepository,
        ocrDao = ocrDao,
        pdfOpener = pdfOpener,
        ocrEngine = ocrEngine,
        ioDispatcher = ioDispatcher,
        processingScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    )

    private val jobMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    override fun observeAllOcrStatuses(): Flow<List<OcrDocumentSummary>> =
        ocrDao.observeAllStatuses()
            .map { list -> list.map(OcrMapper::toDomain) }
            .flowOn(ioDispatcher)

    override fun observeOcrStatus(documentId: Long): Flow<OcrDocumentSummary?> =
        ocrDao.observeStatus(documentId)
            .map { entity -> entity?.let(OcrMapper::toDomain) }
            .flowOn(ioDispatcher)

    override fun observeOcrPages(documentId: Long): Flow<List<OcrPageResult>> =
        ocrDao.observePages(documentId)
            .map { list -> list.map(OcrMapper::toDomain) }
            .flowOn(ioDispatcher)

    override suspend fun startOcr(documentId: Long): Boolean =
        startOcrInternal(documentId, password = null)

    override suspend fun startOcrWithPassword(
        documentId: Long,
        password: CharArray
    ): Boolean {
        val copy = password.copyOf()
        password.fill('\u0000')
        return try {
            startOcrInternal(documentId, password = copy)
        } catch (t: Throwable) {
            copy.fill('\u0000')
            throw t
        }
    }

    private suspend fun startOcrInternal(
        documentId: Long,
        password: CharArray?
    ): Boolean = jobMutex.withLock {
        val existingJob = activeJobs[documentId]
        if (existingJob != null && existingJob.isActive) {
            return@withLock false
        }

        val doc = documentRepository.getDocumentById(documentId)
        if (doc == null || !isPdfDocument(doc)) {
            ocrDao.upsertStatus(
                DocumentOcrStatusEntity(
                    documentId = documentId,
                    status = OcrStatus.FAILED,
                    currentPage = 0,
                    totalPages = 0,
                    processedPages = 0,
                    errorMessage = if (doc == null) {
                        "Document record not found."
                    } else {
                        "OCR is supported for PDF documents only."
                    },
                    updatedAtMillis = System.currentTimeMillis(),
                    engineVersion = ocrEngine.engineVersion
                )
            )
            return@withLock false
        }

        ocrDao.upsertStatus(
            DocumentOcrStatusEntity(
                documentId = documentId,
                status = OcrStatus.QUEUED,
                currentPage = 0,
                totalPages = 0,
                processedPages = 0,
                errorMessage = null,
                updatedAtMillis = System.currentTimeMillis(),
                engineVersion = ocrEngine.engineVersion
            )
        )

        val job = processingScope.launch {
            runOcrJob(doc, password)
        }
        activeJobs[documentId] = job
        job.invokeOnCompletion {
            activeJobs.remove(documentId, job)
        }
        true
    }

    override suspend fun cancelOcr(documentId: Long) {
        val job = jobMutex.withLock { activeJobs[documentId] }
        job?.cancel()
        withContext(ioDispatcher) {
            val current = ocrDao.getStatus(documentId)
            if (current != null && current.status.isActive) {
                ocrDao.upsertStatus(
                    current.copy(
                        status = OcrStatus.CANCELLED,
                        errorMessage = null,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    override suspend fun retryOcr(documentId: Long): Boolean = startOcr(documentId)

    override suspend fun clearOcrResults(documentId: Long) = withContext(ioDispatcher) {
        cancelOcr(documentId)
        ocrDao.deletePagesForDocument(documentId)
        ocrDao.deleteStatusForDocument(documentId)
    }

    private suspend fun runOcrJob(document: Document, password: CharArray? = null) {
        var totalPages = 0
        var processedPages = 0
        try {
            val session = if (password != null) {
                pdfOpener.openWithPassword(document.localFilePath, password)
            } else {
                pdfOpener.open(document.localFilePath)
            }
            session.use { openedSession ->
                totalPages = openedSession.pageCount
                ocrDao.deletePagesForDocument(document.id)
                ocrDao.upsertStatus(
                    DocumentOcrStatusEntity(
                        documentId = document.id,
                        status = OcrStatus.PROCESSING,
                        currentPage = 1,
                        totalPages = totalPages,
                        processedPages = 0,
                        errorMessage = null,
                        updatedAtMillis = System.currentTimeMillis(),
                        engineVersion = ocrEngine.engineVersion
                    )
                )

                for (pageIndex in 0 until totalPages) {
                    processingScope.ensureActive()
                    val pageNumber = pageIndex + 1

                    ocrDao.upsertStatus(
                        DocumentOcrStatusEntity(
                            documentId = document.id,
                            status = OcrStatus.PROCESSING,
                            currentPage = pageNumber,
                            totalPages = totalPages,
                            processedPages = processedPages,
                            errorMessage = null,
                            updatedAtMillis = System.currentTimeMillis(),
                            engineVersion = ocrEngine.engineVersion
                        )
                    )

                    val bitmap = openedSession.renderPageBitmap(pageIndex, OCR_RENDER_WIDTH_PX)
                    val recognized = try {
                        ocrEngine.recognizeText(bitmap)
                    } finally {
                        if (bitmap != null && !bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }

                    val now = System.currentTimeMillis()
                    ocrDao.upsertPage(
                        DocumentOcrPageEntity(
                            documentId = document.id,
                            pageNumber = pageNumber,
                            recognizedText = recognized,
                            processedAtMillis = now,
                            engineVersion = ocrEngine.engineVersion
                        )
                    )

                    processedPages++
                    ocrDao.upsertStatus(
                        DocumentOcrStatusEntity(
                            documentId = document.id,
                            status = OcrStatus.PROCESSING,
                            currentPage = pageNumber,
                            totalPages = totalPages,
                            processedPages = processedPages,
                            errorMessage = null,
                            updatedAtMillis = now,
                            engineVersion = ocrEngine.engineVersion
                        )
                    )
                }

                ocrDao.upsertStatus(
                    DocumentOcrStatusEntity(
                        documentId = document.id,
                        status = OcrStatus.COMPLETED,
                        currentPage = totalPages,
                        totalPages = totalPages,
                        processedPages = processedPages,
                        errorMessage = null,
                        updatedAtMillis = System.currentTimeMillis(),
                        engineVersion = ocrEngine.engineVersion
                    )
                )
            }
        } catch (c: CancellationException) {
            ocrDao.upsertStatus(
                DocumentOcrStatusEntity(
                    documentId = document.id,
                    status = OcrStatus.CANCELLED,
                    currentPage = processedPages,
                    totalPages = totalPages,
                    processedPages = processedPages,
                    errorMessage = null,
                    updatedAtMillis = System.currentTimeMillis(),
                    engineVersion = ocrEngine.engineVersion
                )
            )
            throw c
        } catch (t: Throwable) {
            val message = when (t) {
                is com.prem.tejas.data.ocr.PdfPasswordRequiredException -> t.message!!
                is com.prem.tejas.data.ocr.PdfIncorrectPasswordException -> t.message!!
                is com.prem.tejas.data.ocr.PdfUnsupportedEncryptionException -> t.message!!
                is SecurityException -> "This PDF is password-protected. Enter the password to unlock and run OCR."
                else -> t.message ?: "OCR processing failed."
            }
            ocrDao.upsertStatus(
                DocumentOcrStatusEntity(
                    documentId = document.id,
                    status = OcrStatus.FAILED,
                    currentPage = processedPages,
                    totalPages = totalPages,
                    processedPages = processedPages,
                    errorMessage = message,
                    updatedAtMillis = System.currentTimeMillis(),
                    engineVersion = ocrEngine.engineVersion
                )
            )
        } finally {
            password?.fill('\u0000')
        }
    }

    private fun isPdfDocument(document: Document): Boolean =
        document.fileExtension.equals("pdf", ignoreCase = true) ||
            document.mimeType.equals("application/pdf", ignoreCase = true)

    companion object {
        private const val OCR_RENDER_WIDTH_PX = 1600
    }
}
