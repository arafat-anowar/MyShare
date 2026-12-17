package com.photosync.desktop.storage

import com.photosync.shared.protocol.UploadInitRequest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupPathOrganizerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `organizes uploads by YYYY and MM using takenAtMillis first`() {
        val root = tempFolder.newFolder("lib").toPath()
        val tempFile = tempFolder.newFile("staged.part").toPath()
        Files.write(tempFile, byteArrayOf(1, 2, 3))

        val takenMillis = ZonedDateTime.of(2025, 4, 17, 10, 0, 0, 0, ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        val modifiedMillis = ZonedDateTime.of(2026, 12, 1, 10, 0, 0, 0, ZoneOffset.UTC)
            .toInstant().toEpochMilli()

        val mover = YearMonthDestinationMover(zoneId = ZoneOffset.UTC)
        val (target, relative, _) = mover.finalizeToLibrary(
            tempFile = tempFile,
            backupRoot = root,
            init = UploadInitRequest(
                fileName = "IMG_2025.jpg",
                fileSize = 3L,
                sha256 = "a".repeat(64),
                mimeType = "image/jpeg",
                takenAtMillis = takenMillis,
                modifiedAtMillis = modifiedMillis,
            ),
        )

        assertEquals("2025/04/IMG_2025.jpg", relative)
        assertEquals(root.resolve("2025").resolve("04").resolve("IMG_2025.jpg"), target)
        assertTrue(Files.isRegularFile(target))
    }

    @Test
    fun `sanitizes path traversal and Windows reserved filenames`() {
        assertEquals("evil.jpg", BackupPathOrganizer.sanitizeFileName("../../etc/../../evil.jpg"))
        assertEquals("secret.txt", BackupPathOrganizer.sanitizeFileName("""C:\Windows\System32\..\secret.txt"""))
        assertEquals("_CON.jpg", BackupPathOrganizer.sanitizeFileName("CON.jpg"))
        assertEquals("a_b_c.jpg", BackupPathOrganizer.sanitizeFileName("a<b>c.jpg"))

        val dotOnly = BackupPathOrganizer.sanitizeFileName("..")
        assertFalse(dotOnly.contains(".."))
    }
}
