package com.photosync.desktop.storage

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WindowsAutoStartTest {

    @Test
    fun `builds HKCU Run add, delete, and query commands with minimized flag`() {
        val exe = """C:\Program Files\PhotoSync\PhotoSync.exe"""
        assertEquals(
            """"C:\Program Files\PhotoSync\PhotoSync.exe" --minimized""",
            WindowsAutoStartManager.buildLaunchValue(exe),
        )
        assertEquals(
            listOf(
                "reg", "add", WindowsAutoStartManager.RUN_KEY,
                "/v", "PhotoSync",
                "/t", "REG_SZ",
                "/d", """"C:\Program Files\PhotoSync\PhotoSync.exe" --minimized""",
                "/f",
            ),
            WindowsAutoStartManager.buildAddCommand(exe),
        )
        assertEquals(
            listOf("reg", "delete", WindowsAutoStartManager.RUN_KEY, "/v", "PhotoSync", "/f"),
            WindowsAutoStartManager.buildDeleteCommand(),
        )
    }

    @Test
    fun `enables, queries, and disables auto-start via command executor`() {
        val commands = mutableListOf<List<String>>()
        var regPresent = false
        val manager = WindowsAutoStartManager(
            executor = { cmd ->
                commands.add(cmd)
                when (cmd.getOrNull(1)) {
                    "add" -> {
                        regPresent = true
                        CommandExecutionResult(0)
                    }
                    "delete" -> {
                        regPresent = false
                        CommandExecutionResult(0)
                    }
                    "query" -> if (regPresent) {
                        CommandExecutionResult(0, "    PhotoSync    REG_SZ    \"C:\\PhotoSync.exe\" --minimized")
                    } else {
                        CommandExecutionResult(1, "ERROR: The system was unable to find the specified registry key.")
                    }
                    else -> CommandExecutionResult(1)
                }
            },
            isWindowsProvider = { true },
            executablePathProvider = { """C:\PhotoSync\PhotoSync.exe""" },
        )

        assertFalse(manager.isEnabled())
        assertTrue(manager.setEnabled(true).getOrThrow())
        assertTrue(manager.isEnabled())
        assertFalse(manager.setEnabled(false).getOrThrow())
        assertFalse(manager.isEnabled())
        assertEquals(5, commands.size)
    }
}
