package com.prem.tejas.ai.modelmanager.data.catalog

import com.prem.tejas.ai.modelmanager.ModelManagerTestFixtures
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelSource
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModelCatalogAndGgufInspectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `default catalog entries pass strict validation with verified Qwen25 default`() {
        val catalogDataSource = ModelCatalogDataSource()
        val issues = catalogDataSource.validateCatalog()
        assertTrue("Catalog validation issues: $issues", issues.isEmpty())

        val entries = catalogDataSource.getCatalog()
        assertTrue(entries.isNotEmpty())
        val defaultEntry = entries.singleOrNull { it.isRecommendedDefault }
        assertNotNull(defaultEntry)
        assertEquals(ModelCatalogDataSource.QWEN_2_5_1_5B_ID, defaultEntry!!.id)
        assertEquals("Apache-2.0", defaultEntry.license.name)
        assertTrue(defaultEntry.source is ModelSource.CatalogDownload)
        assertEquals(ModelCompatibilityStatus.VERIFIED_RECOMMENDED, defaultEntry.compatibility.status)

        val llamaOptional = entries.firstOrNull { it.id == ModelCatalogDataSource.LLAMA_3_2_1B_ID }
        assertNotNull(llamaOptional)
        assertFalse(llamaOptional!!.isRecommendedDefault)
        assertEquals(ModelCompatibilityStatus.OPTIONAL_PARTIAL_VERIFICATION, llamaOptional.compatibility.status)
    }

    @Test
    fun `catalog validation catches non-https URL and invalid SHA-256`() {
        val catalog = ModelCatalogDataSource()
        val broken = catalog.getCatalog().first().copy(
            expectedSha256 = "not-a-valid-sha",
            source = ModelSource.CatalogDownload("http://example.com/a.gguf", "https://example.com")
        )
        val issues = catalog.validateCatalog(listOf(broken))
        assertTrue(issues.any { it.contains("HTTPS") })
        assertTrue(issues.any { it.contains("SHA-256") })
    }

    @Test
    fun `gguf inspector parses architecture and rejects non-gguf files`() {
        val inspector = GgufMetadataInspector(ModelFileValidator(minFileSizeBytes = 64L))

        val validFile = File(tempFolder.root, "qwen.gguf")
        validFile.writeBytes(ModelManagerTestFixtures.buildValidGgufBytes(architecture = "qwen2", name = "Qwen-Test"))
        val valid = inspector.inspect(validFile)
        assertTrue(valid.isValid)
        assertTrue(valid.isRuntimeArchitectureSupported)
        assertEquals(3, valid.ggufVersion)
        assertEquals("qwen2", valid.architecture)
        assertEquals("Qwen-Test", valid.generalName)

        val nonGgufFile = File(tempFolder.root, "fake.gguf")
        nonGgufFile.writeBytes(ByteArray(128) { 0x42 })
        val invalid = inspector.inspect(nonGgufFile)
        assertFalse(invalid.isValid)

        val unsupportedArchFile = File(tempFolder.root, "exotic.gguf")
        unsupportedArchFile.writeBytes(ModelManagerTestFixtures.buildValidGgufBytes(architecture = "unknown_arch_xyz"))
        val exotic = inspector.inspect(unsupportedArchFile)
        assertTrue(exotic.isValid)
        assertFalse(exotic.isRuntimeArchitectureSupported)
    }
}

