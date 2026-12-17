package com.photosync.desktop.storage

import com.photosync.desktop.ui.theme.AppDataPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Properties
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.UIManager

data class DesktopSettings(
    val backupFolder: Path = BackupFolderDefaults.defaultBackupRoot(),
    val minimizeToTrayOnClose: Boolean = true,
    val autoStartEnabled: Boolean = false,
)

/**
 * Persists desktop backup folder, tray, and auto-start preferences in `%LOCALAPPDATA%\PhotoSync`.
 */
class DesktopSettingsStore(
    private val settingsFile: Path = AppDataPaths.appDataDir().resolve("desktop-settings.properties"),
) {
    private val lock = Any()
    private val _settings = MutableStateFlow(loadFromDisk())
    val settings: StateFlow<DesktopSettings> = _settings.asStateFlow()

    fun updateBackupFolder(folder: Path) {
        val normalized = folder.toAbsolutePath().normalize()
        Files.createDirectories(normalized)
        update { it.copy(backupFolder = normalized) }
    }

    fun updateMinimizeToTray(enabled: Boolean) {
        update { it.copy(minimizeToTrayOnClose = enabled) }
    }

    fun updateAutoStart(enabled: Boolean) {
        update { it.copy(autoStartEnabled = enabled) }
    }

    private fun update(transform: (DesktopSettings) -> DesktopSettings) {
        synchronized(lock) {
            val next = transform(_settings.value)
            saveToDisk(next)
            _settings.value = next
        }
    }

    private fun loadFromDisk(): DesktopSettings {
        if (!Files.exists(settingsFile)) return DesktopSettings()
        return runCatching {
            val props = Properties()
            Files.newInputStream(settingsFile).use { props.load(it) }
            val folder = props.getProperty(KEY_BACKUP_FOLDER)
                ?.takeIf { it.isNotBlank() }
                ?.let { Paths.get(it) }
                ?: BackupFolderDefaults.defaultBackupRoot()
            val minimizeToTray = props.getProperty(KEY_MINIMIZE_TO_TRAY)?.toBooleanStrictOrNull() ?: true
            val autoStart = props.getProperty(KEY_AUTO_START)?.toBooleanStrictOrNull() ?: false
            DesktopSettings(
                backupFolder = folder,
                minimizeToTrayOnClose = minimizeToTray,
                autoStartEnabled = autoStart,
            )
        }.getOrDefault(DesktopSettings())
    }

    private fun saveToDisk(settings: DesktopSettings) {
        settingsFile.parent?.let { Files.createDirectories(it) }
        val props = Properties()
        props.setProperty(KEY_BACKUP_FOLDER, settings.backupFolder.toAbsolutePath().toString())
        props.setProperty(KEY_MINIMIZE_TO_TRAY, settings.minimizeToTrayOnClose.toString())
        props.setProperty(KEY_AUTO_START, settings.autoStartEnabled.toString())
        Files.newOutputStream(settingsFile).use { out ->
            props.store(out, "PhotoSync Desktop settings")
        }
    }

    companion object {
        private const val KEY_BACKUP_FOLDER = "backup_folder"
        private const val KEY_MINIMIZE_TO_TRAY = "minimize_to_tray"
        private const val KEY_AUTO_START = "auto_start"

        fun pickFolderDialog(initialDir: Path): Path? {
            var chosen: Path? = null
            val runnable = Runnable {
                runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
                val startDir = if (Files.isDirectory(initialDir)) initialDir.toFile() else initialDir.parent?.toFile()
                val chooser = JFileChooser(startDir).apply {
                    dialogTitle = "Select PhotoSync Backup Folder"
                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                    isAcceptAllFileFilterUsed = false
                }
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    chosen = chooser.selectedFile?.toPath()
                }
            }
            if (SwingUtilities.isEventDispatchThread()) {
                runnable.run()
            } else {
                SwingUtilities.invokeAndWait(runnable)
            }
            return chosen
        }
    }
}
