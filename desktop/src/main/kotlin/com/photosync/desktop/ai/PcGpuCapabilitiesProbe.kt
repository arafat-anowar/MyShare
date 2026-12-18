package com.photosync.desktop.ai

import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiOperationType
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Probes local Windows GPU hardware once without blocking server startup,
 * exposing V5 generative operations when a capable local GPU or explicit
 * opt-in Cloud API runtime is active.
 */
object PcGpuCapabilitiesProbe {

    val V4_OPERATIONS: List<AiOperationType> = AiOperationType.entries.filterNot { it.isGenerativeV5 }
    val V5_OPERATIONS: List<AiOperationType> = AiOperationType.entries.toList()

    private val cachedHardwareGpu: Pair<String, Float>? by lazy {
        runCatching { queryWindowsVideoControllers() }.getOrNull()
    }

    fun probe(
        generativeSettings: GenerativeRuntimeSettings = GenerativeRuntimeSettings(),
    ): AiCapabilitiesResponse = resolveCapabilities(
        hardwareGpu = cachedHardwareGpu,
        generativeSettings = generativeSettings,
    )

    internal fun resolveCapabilities(
        hardwareGpu: Pair<String, Float>?,
        generativeSettings: GenerativeRuntimeSettings,
    ): AiCapabilitiesResponse {
        val useCloud = generativeSettings.hasValidCloudOptIn &&
            (generativeSettings.mode == GenerativeExecutionMode.CLOUD_OPT_IN || hardwareGpu == null)

        if (useCloud) {
            return AiCapabilitiesResponse(
                gpuAvailable = true,
                gpuName = hardwareGpu?.first ?: "Cloud Generative Worker",
                vramGb = hardwareGpu?.second ?: 0f,
                backendName = "Cloud API (Opt-In)",
                maxUpscaleFactor = 4,
                supportedOperations = V5_OPERATIONS,
            )
        }

        if (hardwareGpu != null) {
            val baseBackend = detectBackendName(hardwareGpu.first)
            val backend = if (generativeSettings.mode == GenerativeExecutionMode.LOCAL_PYTHON_BRIDGE) {
                "$baseBackend / Diffusers"
            } else {
                baseBackend
            }
            return AiCapabilitiesResponse(
                gpuAvailable = true,
                gpuName = hardwareGpu.first,
                vramGb = hardwareGpu.second,
                backendName = backend,
                maxUpscaleFactor = 4,
                supportedOperations = V5_OPERATIONS,
            )
        }

        return AiCapabilitiesResponse(
            gpuAvailable = false,
            gpuName = "CPU (${Runtime.getRuntime().availableProcessors()} threads)",
            vramGb = 0f,
            backendName = "JVM CPU",
            maxUpscaleFactor = 4,
            supportedOperations = V4_OPERATIONS,
            unavailableReason = "No capable GPU detected. Connect a GPU or enable Opt-In Cloud AI in Settings for V5 Generative editing.",
        )
    }

    internal fun detectBackendName(gpuName: String): String {
        val lower = gpuName.lowercase(Locale.US)
        return when {
            lower.contains("nvidia") || lower.contains("geforce") || lower.contains("rtx") -> "CUDA / DirectML"
            lower.contains("intel") && lower.contains("arc") -> "DirectML / OneAPI"
            lower.contains("amd") || lower.contains("radeon") -> "DirectML / ROCm"
            else -> "DirectML"
        }
    }

    private fun queryWindowsVideoControllers(): Pair<String, Float>? {
        if (!System.getProperty("os.name").orEmpty().lowercase(Locale.US).contains("windows")) {
            return null
        }
        val process = ProcessBuilder(
            "powershell.exe",
            "-NoProfile",
            "-NonInteractive",
            "-Command",
            "Get-CimInstance Win32_VideoController | Where-Object { \$_.Name -notlike '*Basic*' -and \$_.Name -notlike '*Virtual*' } | Select-Object Name, AdapterRAM | ConvertTo-Csv -NoTypeInformation",
        )
            .redirectErrorStream(true)
            .start()
        val finished = process.waitFor(3, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            return null
        }
        if (process.exitValue() != 0) return null
        val lines = process.inputStream.bufferedReader().readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("\"Name\"") }
        val parsed = lines.mapNotNull { line ->
            val parts = line.split("\",\"").map { it.trim('"') }
            val name = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val ramBytes = parts.getOrNull(1)?.toLongOrNull() ?: 0L
            val ramGb = (ramBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat().coerceAtLeast(0f)
            name to ramGb
        }
        return parsed.maxByOrNull { it.second }
    }
}
