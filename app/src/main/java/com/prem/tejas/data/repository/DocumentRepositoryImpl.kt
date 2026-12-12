package com.prem.tejas.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.dao.DocumentDao
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.data.mapper.DocumentMapper
import com.prem.tejas.data.storage.PrivateDocumentStorageManager
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentFormatSupport
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.repository.DocumentRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

@Singleton
class DocumentRepositoryImpl internal constructor(
    private val documentDao: DocumentDao,
    private val storageManager: PrivateDocumentStorageManager,
    private val ioDispatcher: CoroutineDispatcher,
    private val metadataReader: (Uri?) -> UriMetadata,
    private val streamOpener: (Uri?) -> InputStream?
) : DocumentRepository {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        documentDao: DocumentDao,
        storageManager: PrivateDocumentStorageManager,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(
        documentDao = documentDao,
        storageManager = storageManager,
        ioDispatcher = ioDispatcher,
        metadataReader = { uri ->
            if (uri == null) UriMetadata(null, null, null)
            else readUriMetadataFromResolver(context.contentResolver, uri)
        },
        streamOpener = { uri -> uri?.let { context.contentResolver.openInputStream(it) } }
    )

    override fun observeDocuments(): Flow<List<Document>> =
        documentDao.observeAll()
            .map { entities -> entities.map(DocumentMapper::toDomain) }
            .flowOn(ioDispatcher)

    override suspend fun getDocumentById(id: Long): Document? = withContext(ioDispatcher) {
        documentDao.getById(id)?.let(DocumentMapper::toDomain)
    }

    override suspend fun findBySha256(sha256Hash: String): Document? = withContext(ioDispatcher) {
        documentDao.getBySha256(sha256Hash)?.let(DocumentMapper::toDomain)
    }

    override suspend fun importDocuments(
        uris: List<Uri>,
        defaultCategory: DocumentCategory,
        onProgress: (DocumentImportProgress) -> Unit
    ): List<DocumentImportOutcome> = withContext(ioDispatcher) {
        val outcomes = ArrayList<DocumentImportOutcome>(uris.size)
        val totalFiles = uris.size

        for ((index, uri) in uris.withIndex()) {
            coroutineContext.ensureActive()
            val metadata = metadataReader(uri)
            val displayName = DocumentFormatSupport.sanitizeDisplayName(
                metadata.displayName ?: runCatching { uri.lastPathSegment }.getOrNull()
            )
            val resolvedFormat = DocumentFormatSupport.resolveFormat(displayName, metadata.mimeType)

            onProgress(
                DocumentImportProgress(
                    totalFiles = totalFiles,
                    completedFiles = index,
                    currentFileName = displayName,
                    bytesCopied = 0L,
                    totalBytes = metadata.sizeBytes
                )
            )

            if (!resolvedFormat.isSupported) {
                outcomes.add(
                    DocumentImportOutcome.UnsupportedFormat(
                        fileName = displayName,
                        extension = resolvedFormat.extension
                    )
                )
                continue
            }

            var staged: PrivateDocumentStorageManager.StagedImport? = null
            var promotedFilePath: String? = null
            try {
                val inputStream = streamOpener(uri)
                    ?: throw IOException("Unable to open selected document")

                staged = inputStream.use { stream ->
                    storageManager.stageImport(stream) { copied ->
                        onProgress(
                            DocumentImportProgress(
                                totalFiles = totalFiles,
                                completedFiles = index,
                                currentFileName = displayName,
                                bytesCopied = copied,
                                totalBytes = metadata.sizeBytes
                            )
                        )
                    }
                }

                val existing = documentDao.getBySha256(staged.sha256Hash)
                if (existing != null) {
                    storageManager.discardTempFile(staged.tempFile)
                    outcomes.add(
                        DocumentImportOutcome.Duplicate(
                            existingDocument = DocumentMapper.toDomain(existing),
                            attemptedFileName = displayName
                        )
                    )
                    continue
                }

                val targetFile = storageManager.promoteTempFile(
                    tempFile = staged.tempFile,
                    sha256Hash = staged.sha256Hash,
                    fileExtension = resolvedFormat.extension
                )
                promotedFilePath = targetFile.absolutePath

                val now = System.currentTimeMillis()
                val entity = DocumentEntity(
                    title = DocumentFormatSupport.defaultTitleFromFileName(displayName),
                    originalFileName = displayName,
                    mimeType = resolvedFormat.mimeType,
                    fileExtension = resolvedFormat.extension,
                    category = defaultCategory,
                    fileSizeBytes = staged.bytesCopied,
                    sha256Hash = staged.sha256Hash,
                    localFilePath = promotedFilePath,
                    sourceDisplayName = metadata.displayName,
                    importedAtMillis = now,
                    updatedAtMillis = now,
                    isFileMissing = false
                )

                val insertedId = documentDao.insert(entity)
                val saved = entity.copy(id = insertedId)
                outcomes.add(DocumentImportOutcome.Imported(DocumentMapper.toDomain(saved)))
            } catch (t: Throwable) {
                storageManager.discardTempFile(staged?.tempFile)
                if (promotedFilePath != null) {
                    storageManager.deleteFile(promotedFilePath)
                }
                if (t is CancellationException) throw t
                outcomes.add(
                    DocumentImportOutcome.Failed(
                        fileName = displayName,
                        reason = t.message ?: "Failed to import document"
                    )
                )
            }
        }

        onProgress(
            DocumentImportProgress(
                totalFiles = totalFiles,
                completedFiles = totalFiles,
                currentFileName = "",
                bytesCopied = 0L,
                totalBytes = null
            )
        )
        outcomes
    }

    override suspend fun renameDocument(id: Long, newTitle: String, updatedAtMillis: Long) =
        withContext(ioDispatcher) {
            val trimmed = newTitle.trim()
            if (trimmed.isNotEmpty()) {
                documentDao.rename(id, trimmed, updatedAtMillis)
            }
        }

    override suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long) =
        withContext(ioDispatcher) {
            documentDao.updateCategory(id, category, updatedAtMillis)
        }

    override suspend fun deleteDocument(id: Long) = withContext(ioDispatcher) {
        val existing = documentDao.getById(id) ?: return@withContext
        documentDao.deleteById(id)
        val deleted = storageManager.deleteFile(existing.localFilePath)
        if (!deleted) {
            // Restore DB metadata so physical file is never left unmanaged on disk
            runCatching { documentDao.insert(existing) }
            throw IOException("Unable to delete stored file; document record preserved")
        }
    }

    override suspend fun verifyFileAvailability(): Int = withContext(ioDispatcher) {
        val all = documentDao.getAllOnce()
        var missingCount = 0
        for (entity in all) {
            val missing = !storageManager.fileExists(entity.localFilePath)
            if (missing) missingCount++
            if (entity.isFileMissing != missing) {
                documentDao.updateMissingStatus(entity.id, missing)
            }
        }
        missingCount
    }

    internal data class UriMetadata(
        val displayName: String?,
        val sizeBytes: Long?,
        val mimeType: String?
    )

    private companion object {
        fun readUriMetadataFromResolver(
            contentResolver: ContentResolver,
            uri: Uri
        ): UriMetadata {
            var displayName: String? = null
            var sizeBytes: Long? = null
            runCatching {
                contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            val size = cursor.getLong(sizeIdx)
                            if (size >= 0L) sizeBytes = size
                        }
                    }
                }
            }
            val mimeType = runCatching { contentResolver.getType(uri) }.getOrNull()
            return UriMetadata(displayName = displayName, sizeBytes = sizeBytes, mimeType = mimeType)
        }
    }
}

