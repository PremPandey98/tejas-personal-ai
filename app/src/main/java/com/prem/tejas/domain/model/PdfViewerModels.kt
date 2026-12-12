package com.prem.tejas.domain.model

enum class PdfFitMode(val label: String) {
    FIT_PAGE("Fit Page"),
    FIT_WIDTH("Fit Width")
}

sealed interface PdfViewerError {
    val title: String
    val message: String

    data object DocumentNotFound : PdfViewerError {
        override val title = "Document not found"
        override val message = "This document record no longer exists."
    }

    data object NotAPdf : PdfViewerError {
        override val title = "Unsupported file"
        override val message = "Only PDF documents can be opened in the PDF Viewer."
    }

    data object MissingFile : PdfViewerError {
        override val title = "PDF file missing"
        override val message = "The stored PDF file could not be found in private storage."
    }

    data object EncryptedOrPasswordProtected : PdfViewerError {
        override val title = "Password-protected PDF"
        override val message = "This PDF is encrypted. Enter its password to unlock and view it."
    }

    data object IncorrectPassword : PdfViewerError {
        override val title = "Incorrect password"
        override val message = "The password you entered is incorrect. Please try again."
    }

    data object UnsupportedEncryption : PdfViewerError {
        override val title = "Unsupported encryption"
        override val message = "This PDF uses an encryption method that cannot be unlocked offline on this device."
    }

    data object EmptyDocument : PdfViewerError {
        override val title = "Empty PDF"
        override val message = "This PDF document contains zero pages."
    }

    data class CorruptedOrInvalid(
        override val message: String = "This file is corrupted or not a valid PDF document."
    ) : PdfViewerError {
        override val title = "Unable to open PDF"
    }

    data class RenderFailed(
        override val message: String = "Unable to render this PDF page."
    ) : PdfViewerError {
        override val title = "Page render error"
    }
}

