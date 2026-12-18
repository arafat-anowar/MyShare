package com.photosync.desktop.ai

import com.photosync.shared.protocol.AiModelLicenseRegistry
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
}
