package com.photosync.desktop.storage

import java.nio.file.Files
import java.nio.file.Paths

data class CommandExecutionResult(
    val exitCode: Int,
    val output: String = "",
)

fun interface CommandExecutor {
    fun run(command: List<String>): CommandExecutionResult
}

object DefaultCommandExecutor : CommandExecutor {
    override fun run(command: List<String>): CommandExecutionResult = runCatching {
        val process = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        val out = process.inputStream.bufferedReader().readText()
        val code = process.waitFor()
        CommandExecutionResult(exitCode = code, output = out)
    }.getOrElse { err ->
        CommandExecutionResult(exitCode = -1, output = err.message.orEmpty())
    }
}

/**
 * Configures Windows per-user auto-start via `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`.
 */
class WindowsAutoStartManager(
    private val executor: CommandExecutor = DefaultCommandExecutor,
    private val isWindowsProvider: () -> Boolean = {
        System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)
    },
    private val executablePathProvider: () -> String? = { resolvePackagedExecutablePath() },
) {
    fun isEnabled(): Boolean {
        if (!isWindowsProvider()) return false
        val result = executor.run(buildQueryCommand())
        return result.exitCode == 0 && result.output.contains(VALUE_NAME)
    }

    fun setEnabled(enabled: Boolean): Result<Boolean> = runCatching {
        check(isWindowsProvider()) { "Auto-start is only supported on Windows" }
        val command = if (enabled) {
            val exePath = executablePathProvider()
                ?: error("Launch PhotoSync.exe to register Windows auto-start.")
            buildAddCommand(exePath)
        } else {
            buildDeleteCommand()
        }
        val result = executor.run(command)
        // Deleting a non-existent value returns exitCode 1; treat as already disabled
        if (!enabled && result.exitCode != 0 && result.output.contains("unable to find", ignoreCase = true)) {
            return@runCatching false
        }
        check(result.exitCode == 0) {
            result.output.ifBlank { "Registry command failed with exit code ${result.exitCode}" }
        }
        enabled
    }

    companion object {
        const val RUN_KEY = """HKCU\Software\Microsoft\Windows\CurrentVersion\Run"""
        const val VALUE_NAME = "PhotoSync"

        fun buildLaunchValue(executablePath: String): String =
            "\"$executablePath\" --minimized"

        fun buildAddCommand(executablePath: String): List<String> = listOf(
            "reg", "add", RUN_KEY,
            "/v", VALUE_NAME,
            "/t", "REG_SZ",
            "/d", buildLaunchValue(executablePath),
            "/f",
        )

        fun buildDeleteCommand(): List<String> = listOf(
            "reg", "delete", RUN_KEY,
            "/v", VALUE_NAME,
            "/f",
        )

        fun buildQueryCommand(): List<String> = listOf(
            "reg", "query", RUN_KEY,
            "/v", VALUE_NAME,
        )

        fun resolvePackagedExecutablePath(): String? {
            val cmd = ProcessHandle.current().info().command().orElse(null) ?: return null
            val path = Paths.get(cmd)
            val fileName = path.fileName?.toString()?.lowercase() ?: return null
            if (fileName == "java.exe" || fileName == "javaw.exe") return null
            return if (Files.isRegularFile(path)) path.toAbsolutePath().toString() else null
        }
    }
}
