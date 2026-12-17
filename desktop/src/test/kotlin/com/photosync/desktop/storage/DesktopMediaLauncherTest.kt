package com.photosync.desktop.storage

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DesktopMediaLauncherTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `builds explorer select command with normalized path`() {
        val file = tempFolder.newFile("clip.mp4").toPath()
        val cmd = DesktopMediaLauncher.buildExplorerSelectCommand(file)
        assertEquals(2, cmd.size)
        assertEquals("explorer.exe", cmd[0])
        assertEquals("/select,${file.toAbsolutePath().normalize()}", cmd[1])
    }

    @Test
    fun `returns false safely when target media file does not exist`() {
        val missing = tempFolder.root.toPath().resolve("missing.mp4").toString()
        assertFalse(DesktopMediaLauncher.openInDefaultApp(missing))
        assertFalse(DesktopMediaLauncher.showInExplorer(missing))
    }
}
