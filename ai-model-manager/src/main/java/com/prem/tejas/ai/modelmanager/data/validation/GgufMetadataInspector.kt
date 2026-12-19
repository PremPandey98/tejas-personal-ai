package com.prem.tejas.ai.modelmanager.data.validation

import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import com.prem.tejas.ai.runtime.validation.ModelValidationResult
import java.io.EOFException
import java.io.File
import java.io.RandomAccessFile
import javax.inject.Inject
import javax.inject.Singleton

data class GgufInspectionResult(
    val isValid: Boolean,
    val canonicalPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val ggufVersion: Int = 0,
    val tensorCount: Long = 0L,
    val metadataKvCount: Long = 0L,
    val architecture: String? = null,
    val generalName: String? = null,
    val isRuntimeArchitectureSupported: Boolean = false,
    val failureReason: String? = null
)

/**
 * Validates GGUF structure using `:ai-runtime`'s [ModelFileValidator] and extracts
 * lightweight metadata (`general.architecture`, `general.name`) with strict read bounds.
 */
@Singleton
class GgufMetadataInspector @Inject constructor(
    private val modelFileValidator: ModelFileValidator
) {
    fun inspect(file: File): GgufInspectionResult {
        return when (val result = modelFileValidator.validate(file.absolutePath)) {
            is ModelValidationResult.Invalid -> {
                GgufInspectionResult(
                    isValid = false,
                    failureReason = result.error.message
                )
            }

            is ModelValidationResult.Valid -> {
                val validated = result.file
                val headerMeta = readSelectedHeaderMetadata(File(validated.canonicalPath))
                val arch = headerMeta["general.architecture"]
                val supported = arch == null || arch.lowercase() in SUPPORTED_ARCHITECTURES
                GgufInspectionResult(
                    isValid = true,
                    canonicalPath = validated.canonicalPath,
                    fileSizeBytes = validated.fileSizeBytes,
                    ggufVersion = validated.ggufVersion,
                    tensorCount = validated.tensorCount,
                    metadataKvCount = validated.metadataKvCount,
                    architecture = arch,
                    generalName = headerMeta["general.name"],
                    isRuntimeArchitectureSupported = supported,
                    failureReason = if (!supported) {
                        "Architecture '$arch' is not verified for TEJAS llama.cpp runtime."
                    } else null
                )
            }
        }
    }

    private fun readSelectedHeaderMetadata(file: File): Map<String, String> {
        val extracted = mutableMapOf<String, String>()
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 24L) return extracted
                // Magic (4) + version (4) + tensorCount (8) + kvCount (8)
                raf.seek(16L)
                val kvCount = readLeLong(raf).coerceAtMost(MAX_KV_SCAN)
                for (i in 0L until kvCount) {
                    val key = readGgufString(raf, MAX_KEY_BYTES) ?: break
                    val valueType = readLeInt(raf)
                    when (valueType) {
                        TYPE_STRING -> {
                            if (key == "general.architecture" || key == "general.name") {
                                val str = readGgufString(raf, MAX_VALUE_STRING_BYTES)
                                if (str != null) extracted[key] = str
                                if (extracted.size == 2) break
                            } else {
                                if (!skipGgufString(raf)) break
                            }
                        }

                        TYPE_ARRAY -> {
                            if (!skipGgufArray(raf)) break
                        }

                        else -> {
                            val scalarSize = scalarByteSize(valueType) ?: break
                            raf.seek(raf.filePointer + scalarSize)
                        }
                    }
                    if (raf.filePointer >= raf.length()) break
                }
            }
            extracted
        }.getOrElse { extracted }
    }

    private fun skipGgufArray(raf: RandomAccessFile): Boolean {
        val elemType = readLeInt(raf)
        val count = readLeLong(raf)
        if (count < 0L || count > MAX_ARRAY_SKIP_COUNT) return false
        if (elemType == TYPE_STRING) {
            for (j in 0L until count) {
                if (!skipGgufString(raf)) return false
            }
            return true
        }
        val elemSize = scalarByteSize(elemType) ?: return false
        val bytesToSkip = elemSize * count
        if (raf.filePointer + bytesToSkip > raf.length()) return false
        raf.seek(raf.filePointer + bytesToSkip)
        return true
    }

    private fun skipGgufString(raf: RandomAccessFile): Boolean {
        val len = readLeLong(raf)
        if (len < 0L || raf.filePointer + len > raf.length()) return false
        raf.seek(raf.filePointer + len)
        return true
    }

    private fun readGgufString(raf: RandomAccessFile, maxBytes: Int): String? {
        val len = readLeLong(raf)
        if (len < 0L || len > raf.length() - raf.filePointer) return null
        if (len > maxBytes) {
            raf.seek(raf.filePointer + len)
            return null
        }
        val bytes = ByteArray(len.toInt())
        raf.readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun readLeInt(raf: RandomAccessFile): Int {
        val b0 = raf.read()
        val b1 = raf.read()
        val b2 = raf.read()
        val b3 = raf.read()
        if ((b0 or b1 or b2 or b3) < 0) throw EOFException()
        return (b0 and 0xFF) or
            ((b1 and 0xFF) shl 8) or
            ((b2 and 0xFF) shl 16) or
            ((b3 and 0xFF) shl 24)
    }

    private fun readLeLong(raf: RandomAccessFile): Long {
        var result = 0L
        for (shift in 0 until 64 step 8) {
            val b = raf.read()
            if (b < 0) throw EOFException()
            result = result or ((b.toLong() and 0xFFL) shl shift)
        }
        return result
    }

    private fun scalarByteSize(type: Int): Long? = when (type) {
        0, 1, 7 -> 1L // UINT8, INT8, BOOL
        2, 3 -> 2L    // UINT16, INT16
        4, 5, 6 -> 4L // UINT32, INT32, FLOAT32
        10, 11, 12 -> 8L // UINT64, INT64, FLOAT64
        else -> null
    }

    companion object {
        private const val TYPE_ARRAY = 9
        private const val TYPE_STRING = 8
        private const val MAX_KV_SCAN = 24L
        private const val MAX_KEY_BYTES = 256
        private const val MAX_VALUE_STRING_BYTES = 512
        private const val MAX_ARRAY_SKIP_COUNT = 262_144L

        val SUPPORTED_ARCHITECTURES = setOf(
            "qwen2",
            "qwen2moe",
            "qwen3",
            "llama",
            "mistral",
            "gemma",
            "gemma2",
            "gemma3",
            "phi2",
            "phi3",
            "smollm",
            "starcoder2"
        )
    }
}

