package com.prem.tejas.data.documents

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.prem.tejas.data.storage.PrivateDocumentStorageManager
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentFormatSupport
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ExternalOpenResult {
    data object Launched : ExternalOpenResult
    data object MissingFile : ExternalOpenResult
    data class NoCompatibleViewer(val extension: String, val mimeType: String) : ExternalOpenResult
    data class Failed(val reason: String) : ExternalOpenResult
}

interface DocumentExternalLauncher {
    fun openDocumentExternally(document: Document): ExternalOpenResult
}

@Singleton
class ExternalDocumentOpener @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val storageManager: PrivateDocumentStorageManager
) : DocumentExternalLauncher {

    override fun openDocumentExternally(document: Document): ExternalOpenResult {
        if (!storageManager.fileExists(document.localFilePath)) {
            return ExternalOpenResult.MissingFile
        }

        val resolved = DocumentFormatSupport.resolveFormat(
            displayName = document.originalFileName,
            rawMimeType = document.mimeType
        )
        val file = File(document.localFilePath)
        val authority = "${context.packageName}.fileprovider"

        val contentUri = try {
            FileProvider.getUriForFile(context, authority, file)
        } catch (t: Throwable) {
            return ExternalOpenResult.Failed(
                t.message ?: "Unable to create a secure content URI for this file."
            )
        }

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, resolved.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(viewIntent)
            ExternalOpenResult.Launched
        } catch (_: ActivityNotFoundException) {
            ExternalOpenResult.NoCompatibleViewer(
                extension = resolved.extension.ifBlank { document.fileExtension },
                mimeType = resolved.mimeType
            )
        } catch (_: SecurityException) {
            ExternalOpenResult.Failed("Permission error while handing off document to external viewer.")
        } catch (t: Throwable) {
            ExternalOpenResult.Failed(t.message ?: "Unable to open document in an external app.")
        }
    }
}
