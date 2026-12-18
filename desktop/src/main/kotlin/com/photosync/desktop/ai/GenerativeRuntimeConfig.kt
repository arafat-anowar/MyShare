package com.photosync.desktop.ai

import com.photosync.desktop.ui.theme.AppDataPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties
import java.util.concurrent.TimeUnit

enum class GenerativeExecutionMode(val label: String) {
    LOCAL_AUTO("Local GPU / Hybrid"),
    LOCAL_PYTHON_BRIDGE("Local Diffusers Bridge"),
    CLOUD_OPT_IN("Cloud API (Opt-In)"),
}

data class GenerativeRuntimeSettings(
    val mode: GenerativeExecutionMode = GenerativeExecutionMode.LOCAL_AUTO,
    val cloudApiEnabled: Boolean = false,
    val cloudEndpointUrl: String = "",
    val cloudApiKey: String = "",
    val pythonCommand: String = "python",
    val localBridgeScriptPath: String = "",
) {
    val hasValidCloudOptIn: Boolean
        get() = cloudApiEnabled &&
            cloudEndpointUrl.trim().let { it.startsWith("https://") || it.startsWith("http://") }
}

data class PythonBridgeStatus(
    val pythonAvailable: Boolean,
    val versionLabel: String? = null,
    val diffusersInstalled: Boolean = false,
)

/**
 * Persists V5 generative runtime preferences with opt-in cloud strictly disabled by default.
 */
class GenerativeRuntimeSettingsStore(
    private val settingsFile: Path = AppDataPaths.appDataDir().resolve("generative-settings.properties"),
) {
    private val lock = Any()
    private val _settings = MutableStateFlow(loadFromDisk())
    val settings: StateFlow<GenerativeRuntimeSettings> = _settings.asStateFlow()

    fun update(transform: (GenerativeRuntimeSettings) -> GenerativeRuntimeSettings) {
        synchronized(lock) {
            val next = transform(_settings.value)
            saveToDisk(next)
            _settings.value = next
        }
    }

    private fun loadFromDisk(): GenerativeRuntimeSettings {
        if (!Files.exists(settingsFile)) return GenerativeRuntimeSettings()
        return runCatching {
            val props = Properties()
            Files.newInputStream(settingsFile).use { props.load(it) }
            val mode = runCatching {
                GenerativeExecutionMode.valueOf(props.getProperty(KEY_MODE).orEmpty())
            }.getOrDefault(GenerativeExecutionMode.LOCAL_AUTO)
            GenerativeRuntimeSettings(
                mode = mode,
                cloudApiEnabled = props.getProperty(KEY_CLOUD_ENABLED)?.toBooleanStrictOrNull() ?: false,
                cloudEndpointUrl = props.getProperty(KEY_CLOUD_URL).orEmpty(),
                cloudApiKey = props.getProperty(KEY_CLOUD_KEY).orEmpty(),
                pythonCommand = props.getProperty(KEY_PYTHON_CMD)?.takeIf { it.isNotBlank() } ?: "python",
                localBridgeScriptPath = props.getProperty(KEY_BRIDGE_SCRIPT).orEmpty(),
            )
        }.getOrDefault(GenerativeRuntimeSettings())
    }

    private fun saveToDisk(settings: GenerativeRuntimeSettings) {
        settingsFile.parent?.let { Files.createDirectories(it) }
        val props = Properties()
        props.setProperty(KEY_MODE, settings.mode.name)
        props.setProperty(KEY_CLOUD_ENABLED, settings.cloudApiEnabled.toString())
        props.setProperty(KEY_CLOUD_URL, settings.cloudEndpointUrl)
        props.setProperty(KEY_CLOUD_KEY, settings.cloudApiKey)
        props.setProperty(KEY_PYTHON_CMD, settings.pythonCommand)
        props.setProperty(KEY_BRIDGE_SCRIPT, settings.localBridgeScriptPath)
        Files.newOutputStream(settingsFile).use { out ->
            props.store(out, "PhotoSync V5 Generative AI Runtime")
        }
    }

    companion object {
        private const val KEY_MODE = "mode"
        private const val KEY_CLOUD_ENABLED = "cloud_enabled"
        private const val KEY_CLOUD_URL = "cloud_url"
        private const val KEY_CLOUD_KEY = "cloud_key"
        private const val KEY_PYTHON_CMD = "python_cmd"
        private const val KEY_BRIDGE_SCRIPT = "bridge_script"

        fun probePythonBridge(pythonCommand: String = "python"): PythonBridgeStatus {
            return runCatching {
                val p = ProcessBuilder(
                    pythonCommand,
                    "-c",
                    "import sys, importlib.util; print(f'{sys.version_info.major}.{sys.version_info.minor}', importlib.util.find_spec('diffusers') is not None)",
                )
                    .redirectErrorStream(true)
                    .start()
                if (!p.waitFor(2, TimeUnit.SECONDS)) {
                    p.destroyForcibly()
                    return PythonBridgeStatus(pythonAvailable = false)
                }
                if (p.exitValue() != 0) return PythonBridgeStatus(pythonAvailable = false)
                val line = p.inputStream.bufferedReader().readLine()?.trim().orEmpty()
                val parts = line.split(' ')
                PythonBridgeStatus(
                    pythonAvailable = true,
                    versionLabel = parts.getOrNull(0),
                    diffusersInstalled = parts.getOrNull(1)?.toBooleanStrictOrNull() ?: false,
                )
            }.getOrDefault(PythonBridgeStatus(pythonAvailable = false))
        }
    }
}
