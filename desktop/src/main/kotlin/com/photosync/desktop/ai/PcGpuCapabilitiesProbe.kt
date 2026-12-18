package com.photosync.desktop.ai

import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiOperationType
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Probes local Windows GPU hardware once without blocking server startup,
 * falling back to JVM CPU execution if no discrete GPU is reported.
 */
object PcGpuCapabilitiesProbe {

    val V4_OPERATIONS: List<AiOperationType> = AiOperationType.entries.filterNot { it.isGenerativeV5 }

    fun probe(supportedOperations: List<AiOperationType> = V4_OPERATIONS): AiCapabilitiesResponse {
        val detected = runCatching { queryWindowsVideoControllers() }.getOrNull()
        return if (detected != null) {
            AiCapabilitiesResponse(
                gpuAvailable = true,
                gpuName = detected.first,
                vramGb = detected.second,
                backendName = detectBackendName(detected.first),
                maxUpscaleFactor = 4,
                supportedOperations = supportedOperations,
            )
        } else {
            AiCapabilitiesResponse(
                gpuAvailable = false,
                gpuName = "CPU (${Runtime.getRuntime().availableProcessors()} threads)",
                vramGb = 0f,
                backendName = "JVM CPU",
                maxUpscaleFactor = 4,
                supportedOperations = supportedOperations,
            )
        }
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
