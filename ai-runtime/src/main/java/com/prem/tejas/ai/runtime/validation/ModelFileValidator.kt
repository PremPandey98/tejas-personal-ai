package com.prem.tejas.ai.runtime.validation

import com.prem.tejas.ai.runtime.RuntimeError
import com.prem.tejas.ai.runtime.RuntimeErrorCode
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Metadata parsed cleanly from a local GGUF file header before touching JNI. */
data class ValidatedModelFile(
    val canonicalPath: String,
    val fileSizeBytes: Long,
    val ggufVersion: Int,
    val tensorCount: Long,
    val metadataKvCount: Long
)

/** Outcome of [ModelFileValidator.validate]. */
sealed interface ModelValidationResult {
    data class Valid(val file: ValidatedModelFile) : ModelValidationResult
    data class Invalid(val error: RuntimeError) : ModelValidationResult
}

/**
 * Validates that a local path points to an existing, readable, structurally plausible GGUF file.
 *
 * Reads only the 24-byte GGUF header (`magic`, `version`, `tensor_count`, `metadata_kv_count`)
 * so invalid or corrupted files are rejected safely before native allocation.
 */
class ModelFileValidator(
    private val minFileSizeBytes: Long = DEFAULT_MIN_GGUF_SIZE_BYTES
) {

    fun validate(rawPath: String): ModelValidationResult {
        if (rawPath.isBlank()) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.INVALID_MODEL_FILE,
                    message = "Model path must not be blank."
                )
            )
        }

        val file = File(rawPath)
        if (!file.exists()) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.MODEL_NOT_FOUND,
                    message = "Model file does not exist: $rawPath"
                )
            )
        }
        if (!file.isFile) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.INVALID_MODEL_FILE,
                    message = "Model path is not a regular file: $rawPath"
                )
            )
        }
        if (!file.canRead()) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.MODEL_UNREADABLE,
                    message = "Model file is not readable: $rawPath"
                )
            )
        }

        val fileSize = file.length()
        if (fileSize < minFileSizeBytes || fileSize < GGUF_HEADER_BYTES) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.INVALID_MODEL_FILE,
                    message = "Model file is too small ($fileSize bytes) to be a valid GGUF model."
                )
            )
        }

        val headerBytes = ByteArray(GGUF_HEADER_BYTES)
        val readCount = try {
            RandomAccessFile(file, "r").use { raf ->
                raf.read(headerBytes)
            }
        } catch (t: Throwable) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.MODEL_UNREADABLE,
                    message = "Failed reading model header: ${t.message}",
                    causeClassName = t::class.java.name
                )
            )
        }

        if (readCount < GGUF_HEADER_BYTES) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.INVALID_MODEL_FILE,
                    message = "Incomplete GGUF header ($readCount bytes read)."
                )
            )
        }

        if (headerBytes[0] != MAGIC_G ||
            headerBytes[1] != MAGIC_G ||
            headerBytes[2] != MAGIC_U ||
            headerBytes[3] != MAGIC_F
        ) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.INVALID_MODEL_FILE,
                    message = "Invalid file magic; expected GGUF header."
                )
            )
        }

        val buf = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4)
        val version = buf.int
        val tensorCount = buf.long
        val metadataKvCount = buf.long

        if (version !in SUPPORTED_GGUF_VERSIONS) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.INVALID_MODEL_FILE,
                    message = "Unsupported GGUF version: $version (expected 1..3)."
                )
            )
        }
        if (tensorCount <= 0L) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.INVALID_MODEL_FILE,
                    message = "Invalid GGUF tensor count: $tensorCount."
                )
            )
        }
        if (metadataKvCount < 0L) {
            return ModelValidationResult.Invalid(
                RuntimeError(
                    code = RuntimeErrorCode.INVALID_MODEL_FILE,
                    message = "Corrupt GGUF metadata KV count: $metadataKvCount."
                )
            )
        }

        val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        return ModelValidationResult.Valid(
            ValidatedModelFile(
                canonicalPath = canonical,
                fileSizeBytes = fileSize,
                ggufVersion = version,
                tensorCount = tensorCount,
                metadataKvCount = metadataKvCount
            )
        )
    }

    companion object {
        const val GGUF_HEADER_BYTES: Int = 24
        const val DEFAULT_MIN_GGUF_SIZE_BYTES: Long = 64L
        private const val MAGIC_G: Byte = 'G'.code.toByte()
        private const val MAGIC_U: Byte = 'U'.code.toByte()
        private const val MAGIC_F: Byte = 'F'.code.toByte()
        private val SUPPORTED_GGUF_VERSIONS = 1..3
    }
}

