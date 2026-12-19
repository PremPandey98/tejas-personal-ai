package com.prem.tejas.ai.runtime.validation

import com.prem.tejas.ai.runtime.RuntimeErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ModelFileValidatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val validator = ModelFileValidator()

    @Test
    fun `blank path fails cleanly`() {
        val result = validator.validate("   ")
        assertTrue(result is ModelValidationResult.Invalid)
        assertEquals(RuntimeErrorCode.INVALID_MODEL_FILE, (result as ModelValidationResult.Invalid).error.code)
    }

    @Test
    fun `missing file returns MODEL_NOT_FOUND`() {
        val missing = File(tempFolder.root, "missing.gguf").absolutePath
        val result = validator.validate(missing)
        assertTrue(result is ModelValidationResult.Invalid)
        assertEquals(RuntimeErrorCode.MODEL_NOT_FOUND, (result as ModelValidationResult.Invalid).error.code)
    }

    @Test
    fun `directory path is rejected`() {
        val dir = tempFolder.newFolder("subdir")
        val result = validator.validate(dir.absolutePath)
        assertTrue(result is ModelValidationResult.Invalid)
        assertEquals(RuntimeErrorCode.INVALID_MODEL_FILE, (result as ModelValidationResult.Invalid).error.code)
    }

    @Test
    fun `non-gguf file header is rejected`() {
        val file = tempFolder.newFile("fake.gguf")
        file.writeBytes(ByteArray(128) { 0x41 })
        val result = validator.validate(file.absolutePath)
        assertTrue(result is ModelValidationResult.Invalid)
        assertEquals(RuntimeErrorCode.INVALID_MODEL_FILE, (result as ModelValidationResult.Invalid).error.code)
    }

    @Test
    fun `unsupported gguf version is rejected`() {
        val file = tempFolder.newFile("v99.gguf")
        file.writeBytes(buildGgufStub(version = 99, tensorCount = 4, kvCount = 2))
        val result = validator.validate(file.absolutePath)
        assertTrue(result is ModelValidationResult.Invalid)
        assertEquals(RuntimeErrorCode.INVALID_MODEL_FILE, (result as ModelValidationResult.Invalid).error.code)
    }

    @Test
    fun `valid gguf v3 header passes validation`() {
        val file = tempFolder.newFile("valid.gguf")
        file.writeBytes(buildGgufStub(version = 3, tensorCount = 128, kvCount = 16))
        val result = validator.validate(file.absolutePath)
        assertTrue(result is ModelValidationResult.Valid)
        val valid = (result as ModelValidationResult.Valid).file
        assertEquals(3, valid.ggufVersion)
        assertEquals(128L, valid.tensorCount)
        assertEquals(16L, valid.metadataKvCount)
    }

    companion object {
        fun buildGgufStub(
            version: Int = 3,
            tensorCount: Long = 10L,
            kvCount: Long = 4L,
            totalSize: Int = 128
        ): ByteArray {
            val bytes = ByteArray(totalSize)
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            buf.put('G'.code.toByte())
            buf.put('G'.code.toByte())
            buf.put('U'.code.toByte())
            buf.put('F'.code.toByte())
            buf.putInt(version)
            buf.putLong(tensorCount)
            buf.putLong(kvCount)
            return bytes
        }
    }
}

