package com.photosync.desktop.ui.theme

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Properties

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light");

    companion object {
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SYSTEM
    }
}

fun resolveIsDarkTheme(mode: ThemeMode, systemIsDark: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> systemIsDark
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
}

object AppDataPaths {
    fun appDataDir(): Path {
        val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
        val base = if (localAppData != null) {
            Paths.get(localAppData, "PhotoSync")
        } else {
            Paths.get(System.getProperty("user.home"), ".photosync")
        }
        return base
    }
}

class ThemePreferencesStore(
    private val settingsFile: Path = AppDataPaths.appDataDir().resolve("ui-preferences.properties"),
) {
    fun loadThemeMode(): ThemeMode {
        if (!Files.exists(settingsFile)) return ThemeMode.SYSTEM
        return runCatching {
            val props = Properties()
            Files.newInputStream(settingsFile).use { props.load(it) }
            ThemeMode.fromStored(props.getProperty(KEY_THEME_MODE))
        }.getOrDefault(ThemeMode.SYSTEM)
    }

    fun saveThemeMode(mode: ThemeMode) {
        val parent = settingsFile.parent
        if (parent != null) {
            Files.createDirectories(parent)
        }
        val props = Properties()
        if (Files.exists(settingsFile)) {
            runCatching {
                Files.newInputStream(settingsFile).use { props.load(it) }
            }
        }
        props.setProperty(KEY_THEME_MODE, mode.name)
        Files.newOutputStream(settingsFile).use { out ->
            props.store(out, "PhotoSync Desktop UI preferences")
        }
    }

    private companion object {
        const val KEY_THEME_MODE = "theme_mode"
    }
}
