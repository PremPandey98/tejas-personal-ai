package com.prem.tejas.data.documents

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.storage.PrivateDocumentStorageManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

sealed interface TextPreviewReadResult {
    data class Success(
        val formatKind: TextFormatKind,
        val rawText: String,
        val csvRows: List<List<String>> = emptyList(),
        val totalBytes: Long,
        val previewBytes: Int,
        val isTruncated: Boolean,
        val encodingLabel: String
    ) : TextPreviewReadResult

    data class Failure(val error: TextPreviewError) : TextPreviewReadResult
}

enum class TextFormatKind {
    PLAIN_TEXT,
    CSV,
    RTF
}

sealed interface TextPreviewError {
    val title: String
    val message: String

    data object MissingFile : TextPreviewError {
        override val title = "File missing"
        override val message = "The stored file could not be found in TEJAS private storage."
    }

    data object EmptyFile : TextPreviewError {
        override val title = "Empty document"
        override val message = "This document contains no text content."
    }

    data object UnsupportedOrBinary : TextPreviewError {
        override val title = "Cannot preview file"
        override val message = "This file appears to be binary or uses an unsupported character encoding."
    }

    data class ReadFailed(
        override val message: String = "Unable to read document content."
    ) : TextPreviewError {
        override val title = "Preview failed"
    }
}

@Singleton
class TextDocumentReader @Inject constructor(
    private val storageManager: PrivateDocumentStorageManager,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {

    suspend fun readPreview(
        localFilePath: String,
        fileExtension: String,
        mimeType: String,
        maxPreviewBytes: Int = DEFAULT_MAX_PREVIEW_BYTES
    ): TextPreviewReadResult = withContext(ioDispatcher) {
        if (!storageManager.fileExists(localFilePath)) {
            return@withContext TextPreviewReadResult.Failure(TextPreviewError.MissingFile)
        }

        val file = File(localFilePath)
        val totalBytes = file.length()
        if (totalBytes <= 0L) {
            return@withContext TextPreviewReadResult.Failure(TextPreviewError.EmptyFile)
        }

        val safeLimit = maxPreviewBytes.coerceIn(1024, HARD_CAP_PREVIEW_BYTES)
        val bytes: ByteArray
        val isTruncated: Boolean
        try {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var remaining = safeLimit
            FileInputStream(file).use { input ->
                while (remaining > 0) {
                    val toRead = minOf(buffer.size, remaining)
                    val read = input.read(buffer, 0, toRead)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }
            bytes = out.toByteArray()
            isTruncated = totalBytes > bytes.size.toLong()
        } catch (t: Throwable) {
            return@withContext TextPreviewReadResult.Failure(
                TextPreviewError.ReadFailed(t.message ?: "Unable to read document.")
            )
        }

        if (bytes.isEmpty()) {
            return@withContext TextPreviewReadResult.Failure(TextPreviewError.EmptyFile)
        }

        val decoded = decodeBytes(bytes)
            ?: return@withContext TextPreviewReadResult.Failure(TextPreviewError.UnsupportedOrBinary)

        val formatKind = resolveFormatKind(fileExtension, mimeType)
        val normalizedText = when (formatKind) {
            TextFormatKind.RTF -> extractReadableRtfText(decoded.text)
            TextFormatKind.CSV, TextFormatKind.PLAIN_TEXT ->
                decoded.text.replace("\r\n", "\n").replace('\r', '\n')
        }

        if (normalizedText.isBlank()) {
            return@withContext TextPreviewReadResult.Failure(TextPreviewError.EmptyFile)
        }

        val csvRows = if (formatKind == TextFormatKind.CSV) {
            parseCsvRows(normalizedText)
        } else {
            emptyList()
        }

        TextPreviewReadResult.Success(
            formatKind = formatKind,
            rawText = normalizedText,
            csvRows = csvRows,
            totalBytes = totalBytes,
            previewBytes = bytes.size,
            isTruncated = isTruncated,
            encodingLabel = decoded.encodingLabel
        )
    }

    internal data class DecodedText(
        val text: String,
        val encodingLabel: String
    )

    internal fun decodeBytes(bytes: ByteArray): DecodedText? {
        if (bytes.isEmpty()) return DecodedText("", "UTF-8")

        // Detect BOM
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            val text = String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
            return if (looksLikeBinary(text)) null else DecodedText(text, "UTF-8 BOM")
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            val text = String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
            return if (looksLikeBinary(text)) null else DecodedText(text, "UTF-16 BE")
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            val text = String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
            return if (looksLikeBinary(text)) null else DecodedText(text, "UTF-16 LE")
        }

        // Reject raw NUL bytes early (likely binary file).
        if (bytes.any { it == 0.toByte() }) {
            return null
        }

        // Try strict UTF-8 first, then fall back to ISO-8859-1.
        val utf8Text = try {
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            null
        }

        if (utf8Text != null) {
            return if (looksLikeBinary(utf8Text)) null else DecodedText(utf8Text, "UTF-8")
        }

        val latin1Text = String(bytes, StandardCharsets.ISO_8859_1)
        return if (looksLikeBinary(latin1Text)) null else DecodedText(latin1Text, "ISO-8859-1")
    }

    private fun looksLikeBinary(text: String): Boolean {
        if (text.isEmpty()) return false
        var suspicious = 0
        val sampleLen = minOf(text.length, 4096)
        for (i in 0 until sampleLen) {
            val c = text[i]
            if (c < ' ' && c != '\n' && c != '\r' && c != '\t') {
                suspicious++
            }
        }
        return suspicious * 20 > sampleLen // > 5% control chars
    }

    private fun resolveFormatKind(extension: String, mimeType: String): TextFormatKind {
        val ext = extension.trim().lowercase()
        val mime = mimeType.trim().lowercase()
        return when {
            ext == "csv" || mime == "text/csv" ||
                mime == "text/comma-separated-values" || mime == "application/csv" -> TextFormatKind.CSV
            ext == "rtf" || mime == "application/rtf" || mime == "text/rtf" -> TextFormatKind.RTF
            else -> TextFormatKind.PLAIN_TEXT
        }
    }

    companion object {
        const val DEFAULT_MAX_PREVIEW_BYTES = 512 * 1024
        private const val HARD_CAP_PREVIEW_BYTES = 1024 * 1024

        /**
         * Parses bounded CSV content into structured rows/columns, supporting RFC-4180 quotes.
         */
        fun parseCsvRows(text: String, maxRows: Int = 500): List<List<String>> {
            if (text.isBlank()) return emptyList()
            val rows = ArrayList<List<String>>()
            var currentRow = ArrayList<String>()
            val cell = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < text.length && rows.size < maxRows) {
                val ch = text[i]
                when {
                    inQuotes -> {
                        if (ch == '"') {
                            if (i + 1 < text.length && text[i + 1] == '"') {
                                cell.append('"')
                                i++
                            } else {
                                inQuotes = false
                            }
                        } else {
                            cell.append(ch)
                        }
                    }
                    ch == '"' -> {
                        inQuotes = true
                    }
                    ch == ',' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                    }
                    ch == '\n' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow)
                        }
                        currentRow = ArrayList()
                    }
                    ch == '\r' -> {
                        // Normalized earlier, skip if present
                    }
                    else -> {
                        cell.append(ch)
                    }
                }
                i++
            }
            if (rows.size < maxRows && (cell.isNotEmpty() || currentRow.isNotEmpty())) {
                currentRow.add(cell.toString().trim())
                if (currentRow.any { it.isNotEmpty() }) {
                    rows.add(currentRow)
                }
            }
            return rows
        }

        /**
         * Lightweight offline RTF-to-plain-text extractor skipping header/style groups
         * and converting `\par`, `\line`, `\tab`, and `\'hh` escapes cleanly.
         */
        fun extractReadableRtfText(rtf: String): String {
            val out = StringBuilder()
            val skipDestinations = setOf(
                "fonttbl", "colortbl", "stylesheet", "info", "pict", "object",
                "header", "footer", "headerl", "headerr", "headerf", "footerl",
                "footerr", "footerf", "footnote", "fldinst", "datastore", "themedata",
                "colorschememapping", "latentstyles"
            )
            var depth = 0
            var skipAtDepth = Int.MAX_VALUE
            var i = 0
            while (i < rtf.length) {
                val ch = rtf[i]
                when (ch) {
                    '{' -> {
                        depth++
                        i++
                    }
                    '}' -> {
                        if (depth <= skipAtDepth) {
                            skipAtDepth = Int.MAX_VALUE
                        }
                        depth = (depth - 1).coerceAtLeast(0)
                        i++
                    }
                    '\\' -> {
                        if (i + 1 >= rtf.length) break
                        val next = rtf[i + 1]
                        when {
                            next == '\\' || next == '{' || next == '}' -> {
                                if (depth < skipAtDepth) out.append(next)
                                i += 2
                            }
                            next == '\'' && i + 3 < rtf.length -> {
                                val hex = rtf.substring(i + 2, i + 4)
                                val code = hex.toIntOrNull(16)
                                if (code != null && depth < skipAtDepth) {
                                    out.append(code.toChar())
                                }
                                i += 4
                            }
                            next == '*' -> {
                                if (skipAtDepth == Int.MAX_VALUE) {
                                    skipAtDepth = depth
                                }
                                i += 2
                            }
                            next == '\r' || next == '\n' -> {
                                i += 2
                            }
                            next.isLetter() -> {
                                var end = i + 1
                                while (end < rtf.length && rtf[end].isLetter()) end++
                                val word = rtf.substring(i + 1, end)
                                // Skip optional numeric parameter (including negative sign)
                                var paramEnd = end
                                if (paramEnd < rtf.length && rtf[paramEnd] == '-') paramEnd++
                                while (paramEnd < rtf.length && rtf[paramEnd].isDigit()) paramEnd++
                                val afterWord = if (paramEnd < rtf.length && rtf[paramEnd] == ' ') paramEnd + 1 else paramEnd

                                if (word in skipDestinations && skipAtDepth == Int.MAX_VALUE) {
                                    skipAtDepth = depth
                                } else if (depth < skipAtDepth) {
                                    when (word) {
                                        "par", "line" -> out.append('\n')
                                        "tab" -> out.append('\t')
                                        "emdash" -> out.append('—')
                                        "endash" -> out.append('–')
                                        "lquote" -> out.append('‘')
                                        "rquote" -> out.append('’')
                                        "ldblquote" -> out.append('“')
                                        "rdblquote" -> out.append('”')
                                        "bullet" -> out.append('•')
                                    }
                                }
                                i = afterWord
                            }
                            else -> {
                                i += 2
                            }
                        }
                    }
                    '\r', '\n' -> i++
                    else -> {
                        if (depth < skipAtDepth) {
                            out.append(ch)
                        }
                        i++
                    }
                }
            }
            return out.toString()
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
        }
    }
}

