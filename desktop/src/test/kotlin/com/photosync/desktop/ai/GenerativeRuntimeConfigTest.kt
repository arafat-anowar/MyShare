package com.photosync.desktop.ai

import com.photosync.shared.protocol.AiModelLicenseRegistry
import com.photosync.shared.protocol.AiOperationType
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GenerativeRuntimeConfigTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `defaults keep cloud opt-in disabled and persist explicit opt-in safely`() {
        val file = tempFolder.newFolder("gen-cfg").toPath().resolve("gen.properties")
        val store = GenerativeRuntimeSettingsStore(file)
        assertFalse(store.settings.value.cloudApiEnabled)
        assertFalse(store.settings.value.hasValidCloudOptIn)
        assertEquals(GenerativeExecutionMode.LOCAL_AUTO, store.settings.value.mode)

        store.update {
            it.copy(
                mode = GenerativeExecutionMode.CLOUD_OPT_IN,
                cloudApiEnabled = true,
                cloudEndpointUrl = "https://example.invalid/v1/edit",
                cloudApiKey = "secret-token",
            )
        }
        assertTrue(store.settings.value.hasValidCloudOptIn)

        val reloaded = GenerativeRuntimeSettingsStore(file)
        assertTrue(reloaded.settings.value.cloudApiEnabled)
        assertEquals(GenerativeExecutionMode.CLOUD_OPT_IN, reloaded.settings.value.mode)
        assertEquals("https://example.invalid/v1/edit", reloaded.settings.value.cloudEndpointUrl)
    }

    @Test
    fun `validates V5 generative model component SPDX licenses`() {
        AiModelLicenseRegistry.BUILTIN_V5_COMPONENTS.forEach { entry ->
            assertTrue(AiModelLicenseRegistry.isPermitted(entry))
        }
    }

    @Test
    fun `capabilities expose V5 ops when GPU is present or Cloud Opt-In is valid, and gate V5 on CPU-only opt-out`() {
        val cpuOnly = PcGpuCapabilitiesProbe.resolveCapabilities(
            hardwareGpu = null,
            generativeSettings = GenerativeRuntimeSettings(cloudApiEnabled = false),
        )
        assertFalse(cpuOnly.gpuAvailable)
        assertFalse(AiOperationType.GENERATIVE_ADD in cpuOnly.supportedOperations)
        assertFalse(AiOperationType.PROMPT_EDIT in cpuOnly.supportedOperations)
        assertTrue(AiOperationType.ENHANCE in cpuOnly.supportedOperations)
        assertTrue(!cpuOnly.unavailableReason.isNullOrBlank())

        val gpuCaps = PcGpuCapabilitiesProbe.resolveCapabilities(
            hardwareGpu = "Intel(R) Arc(TM) B580 Graphics" to 12f,
            generativeSettings = GenerativeRuntimeSettings(cloudApiEnabled = false),
        )
        assertTrue(gpuCaps.gpuAvailable)
        assertTrue(AiOperationType.GENERATIVE_ADD in gpuCaps.supportedOperations)
        assertTrue(AiOperationType.EXPAND_CANVAS in gpuCaps.supportedOperations)
        assertTrue(AiOperationType.SKY_REPLACE in gpuCaps.supportedOperations)
        assertTrue(AiOperationType.STYLE_TRANSFER in gpuCaps.supportedOperations)
        assertTrue(AiOperationType.PROMPT_EDIT in gpuCaps.supportedOperations)

        val cloudFallback = PcGpuCapabilitiesProbe.resolveCapabilities(
            hardwareGpu = null,
            generativeSettings = GenerativeRuntimeSettings(
                mode = GenerativeExecutionMode.CLOUD_OPT_IN,
                cloudApiEnabled = true,
                cloudEndpointUrl = "https://example.invalid/v1",
            ),
        )
        assertTrue(cloudFallback.gpuAvailable)
        assertEquals("Cloud API (Opt-In)", cloudFallback.backendName)
        assertTrue(AiOperationType.GENERATIVE_REPLACE in cloudFallback.supportedOperations)
    }
}
