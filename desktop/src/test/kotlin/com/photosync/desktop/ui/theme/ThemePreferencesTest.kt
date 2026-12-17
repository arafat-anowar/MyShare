package com.photosync.desktop.ui.theme

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemePreferencesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `resolveIsDarkTheme honors system, dark, and light modes`() {
        assertTrue(resolveIsDarkTheme(ThemeMode.SYSTEM, systemIsDark = true))
        assertFalse(resolveIsDarkTheme(ThemeMode.SYSTEM, systemIsDark = false))
        assertTrue(resolveIsDarkTheme(ThemeMode.DARK, systemIsDark = false))
        assertFalse(resolveIsDarkTheme(ThemeMode.LIGHT, systemIsDark = true))
    }

    @Test
    fun `theme preferences store persists and reloads mode`() {
        val file = tempFolder.newFolder("prefs").toPath().resolve("ui-preferences.properties")
        val store = ThemePreferencesStore(file)

        assertEquals(ThemeMode.SYSTEM, store.loadThemeMode())

        store.saveThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, store.loadThemeMode())

        store.saveThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, store.loadThemeMode())
    }
}
