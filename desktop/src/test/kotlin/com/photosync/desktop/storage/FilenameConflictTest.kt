package com.photosync.desktop.storage

import com.photosync.shared.protocol.UploadInitRequest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class FilenameConflictTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `renames conflicting filenames with numeric suffixes without overwriting originals`() {
        val root = tempFolder.newFolder("conflicts").toPath()
        val takenMillis = ZonedDateTime.of(2026, 12, 17, 12, 0, 0, 0, ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        val mover = YearMonthDestinationMover(zoneId = ZoneOffset.UTC)

        val firstBytes = "first photo".toByteArray()
        val secondBytes = "second photo".toByteArray()
        val thirdBytes = "third photo".toByteArray()

        val p1 = tempFolder.newFile("p1.part").toPath().also { Files.write(it, firstBytes) }
        val p2 = tempFolder.newFile("p2.part").toPath().also { Files.write(it, secondBytes) }
        val p3 = tempFolder.newFile("p3.part").toPath().also { Files.write(it, thirdBytes) }

        val baseReq = UploadInitRequest(
            fileName = "IMG_001.jpg",
            fileSize = 10L,
            sha256 = "a".repeat(64),
            mimeType = "image/jpeg",
            takenAtMillis = takenMillis,
            modifiedAtMillis = takenMillis,
        )

        val (t1, rel1, _) = mover.finalizeToLibrary(p1, root, baseReq)
        val (t2, rel2, _) = mover.finalizeToLibrary(p2, root, baseReq)
        val (t3, rel3, _) = mover.finalizeToLibrary(p3, root, baseReq)

        assertEquals("2026/12/IMG_001.jpg", rel1)
        assertEquals("2026/12/IMG_001 (1).jpg", rel2)
        assertEquals("2026/12/IMG_001 (2).jpg", rel3)

        assertContentEquals(firstBytes, Files.readAllBytes(t1))
        assertContentEquals(secondBytes, Files.readAllBytes(t2))
        assertContentEquals(thirdBytes, Files.readAllBytes(t3))
    }

    @Test
    fun `handles extensionless filename conflicts cleanly`() {
        val root = tempFolder.newFolder("noext").toPath()
        val takenMillis = ZonedDateTime.of(2026, 1, 5, 9, 0, 0, 0, ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        val mover = YearMonthDestinationMover(zoneId = ZoneOffset.UTC)

        val f1 = tempFolder.newFile("f1.part").toPath().also { Files.write(it, byteArrayOf(1)) }
        val f2 = tempFolder.newFile("f2.part").toPath().also { Files.write(it, byteArrayOf(2)) }

        val req = UploadInitRequest(
            fileName = "SNAPSHOT",
            fileSize = 1L,
            sha256 = "b".repeat(64),
            mimeType = "application/octet-stream",
            takenAtMillis = takenMillis,
            modifiedAtMillis = takenMillis,
        )

        val (_, rel1, _) = mover.finalizeToLibrary(f1, root, req)
        val (_, rel2, _) = mover.finalizeToLibrary(f2, root, req)

        assertEquals("2026/01/SNAPSHOT", rel1)
        assertEquals("2026/01/SNAPSHOT (1)", rel2)
    }
}
