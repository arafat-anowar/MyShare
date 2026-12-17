package com.photosync.desktop.storage

import java.awt.Desktop
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Opens backed-up videos/photos with the OS default player or reveals them in Windows Explorer.
 */
object DesktopMediaLauncher {

    fun buildExplorerSelectCommand(path: Path): List<String> =
        listOf("explorer.exe", "/select,${path.toAbsolutePath().normalize()}")

    fun openInDefaultApp(storedFilePath: String): Boolean {
        val path = Paths.get(storedFilePath)
        if (!Files.isRegularFile(path)) return false

        val desktopOpened = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(path.toFile())
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (desktopOpened) return true

        if (isWindows()) {
            return runCatching {
                ProcessBuilder("cmd", "/c", "start", "", path.toAbsolutePath().toString()).start()
                true
            }.getOrDefault(false)
        }
        return false
    }

    fun showInExplorer(storedFilePath: String): Boolean {
        val path = Paths.get(storedFilePath)
        if (!Files.exists(path)) return false

        if (isWindows()) {
            return runCatching {
                ProcessBuilder(buildExplorerSelectCommand(path)).start()
                true
            }.getOrDefault(false)
        }

        return runCatching {
            val targetDir = if (Files.isDirectory(path)) path else path.parent
            if (targetDir != null && Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(targetDir.toFile())
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)
}
