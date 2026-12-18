package com.photosync.desktop.smart

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.data.MediaSearchEngine
import com.photosync.desktop.data.MediaSearchFilter
import com.photosync.desktop.data.SafeTrashManager
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.storage.FileHashing
import com.photosync.desktop.storage.ThumbnailGenerator
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneOffset
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class V6SmartGalleryEndToEndTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun landscape(withDetail: Boolean): BufferedImage {
        val img = BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = Color(80, 150, 235)
            g.fillRect(0, 0, 160, 58)
            g.color = Color(45, 145, 65)
            g.fillRect(0, 58, 160, 62)
            if (withDetail) {
                g.color = Color(25, 95, 35)
                for (x in 0 until 160 step 8) {
                    g.fillRect(x, 68, 3, 24)
                }
            }
        } finally {
            g.dispose()
        }
        return img
    }

    private fun faceShot(bgColor: Color): BufferedImage {
        val img = BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = bgColor
            g.fillRect(0, 0, 120, 120)
            g.color = Color(218, 168, 136)
            g.fillOval(38, 22, 44, 54)
        } finally {
            g.dispose()
        }
        return img
    }

    private fun receiptDoc(text: String): BufferedImage {
        val img = BufferedImage(260, 100, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF)
            g.color = Color.WHITE
            g.fillRect(0, 0, 260, 100)
            g.color = Color.BLACK
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 20)
            g.drawString(text, 14, 52)
        } finally {
            g.dispose()
        }
        return img
    }

    @Test
    fun `indexes library into Room, builds Smart Gallery collections, searches OCR and tags, and safely trashes duplicates and blurry items`() = runTest {
        val root = tempFolder.newFolder("v6-e2e").toPath()
        val backupRoot = root.resolve("backup")
        val yearDir = backupRoot.resolve("2024").resolve("12")
        Files.createDirectories(yearDir)

        fun writePng(name: String, img: BufferedImage): Pair<String, Long> {
            val path = yearDir.resolve(name)
            Files.newOutputStream(path).use { ImageIO.write(img, "png", it) }
            return path.toString() to Files.size(path)
        }

        val (sharpPath, sharpLen) = writePng("mountain.png", landscape(withDetail = true))
        val (blurDupPath, blurDupLen) = writePng("mountain_blur_dup.png", landscape(withDetail = false))
        val (face1Path, face1Len) = writePng("alice_1.png", faceShot(Color(35, 50, 70)))
        val (face2Path, face2Len) = writePng("alice_2.png", faceShot(Color(50, 75, 55)))
        val (docPath, docLen) = writePng("hotel_receipt.png", receiptDoc("HOTEL 2026"))

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val thumbs = ThumbnailGenerator(cacheDir = root.resolve("thumbs"))
        val trashMgr = SafeTrashManager(mediaRepository = repo, backupRootProvider = { backupRoot }, thumbnailGenerator = thumbs)

        val otdTs = LocalDate.of(2024, 12, 18).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val recentTs = LocalDate.of(2026, 12, 10).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        suspend fun save(id: String, name: String, path: String, len: Long, ts: Long) {
            repo.saveMedia(
                MediaItemRecord(
                    id = id,
                    fileName = name,
                    relativePath = "2024/12/$name",
                    mimeType = "image/png",
                    sizeBytes = len,
                    sha256 = FileHashing.sha256(java.nio.file.Paths.get(path)),
                    takenAtMillis = ts,
                    modifiedAtMillis = ts,
                    deviceId = "phone-v6",
                    storedFilePath = path,
                    createdAtMillis = ts,
                ),
                albumName = "Camera",
            )
        }

        save("m_sharp", "mountain.png", sharpPath, sharpLen, otdTs)
        save("m_dup_blur", "mountain_blur_dup.png", blurDupPath, blurDupLen, otdTs)
        save("m_face1", "alice_1.png", face1Path, face1Len, otdTs)
        save("m_face2", "alice_2.png", face2Path, face2Len, recentTs)
        save("m_doc", "hotel_receipt.png", docPath, docLen, recentTs)

        try {
            val library = repo.listLibraryMedia()
            val indexer = SmartGalleryIndexer(repo)
            val summary = indexer.indexLibrary(library)
            assertEquals(5, summary.totalPhotos)
            assertEquals(5, summary.newlyIndexed)

            val indexes = repo.listSmartIndex()
            val idxMap = indexes.associateBy { it.mediaId }
            val nowMillis = LocalDate.of(2026, 12, 18).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

            val snapshot = SmartGalleryCollections.buildSnapshot(
                items = library,
                indexes = indexes,
                nowMillis = nowMillis,
                zoneId = ZoneOffset.UTC,
            )

            assertEquals(5, snapshot.indexedCount)
            assertTrue(snapshot.memories.any { it.id == "on_this_day_2024" })
            assertTrue(snapshot.autoAlbums.any { it.category == "Nature" })
            assertTrue(snapshot.autoAlbums.any { it.category == "Documents" })
            assertEquals(1, snapshot.faceGroups.size)
            assertEquals(2, snapshot.faceGroups.single().mediaIds.size)
            assertTrue(snapshot.blurryItems.any { it.record.id == "m_dup_blur" })
            assertTrue(snapshot.duplicateGroups.isNotEmpty())
            val dupGroup = snapshot.duplicateGroups.first { "m_sharp" in it.memberIds && "m_dup_blur" in it.memberIds }
            assertEquals("m_sharp", dupGroup.keepMediaId)

            // Search across OCR + Smart tags + Face cluster
            val ocrMatches = MediaSearchEngine.filter(
                items = library,
                filter = MediaSearchFilter(query = "HOTEL"),
                smartIndexesById = idxMap,
            )
            assertEquals(listOf("m_doc"), ocrMatches.map { it.record.id })

            val faceMatches = MediaSearchEngine.filter(
                items = library,
                filter = MediaSearchFilter(faceClusterId = snapshot.faceGroups.single().clusterId),
                smartIndexesById = idxMap,
            )
            assertEquals(2, faceMatches.size)

            // Move duplicate/blurry shot to Safe Trash and confirm restore works too
            val trashedIds = dupGroup.memberIds.filter { it != dupGroup.keepMediaId }.toSet()
            trashMgr.moveToTrash(trashedIds)
            assertEquals(4, repo.listLibraryMedia().size)
            assertEquals(1, repo.listTrashedMedia().size)

            trashMgr.restoreFromTrash(trashedIds)
            assertEquals(5, repo.listLibraryMedia().size)
            assertEquals(0, repo.listTrashedMedia().size)
        } finally {
            repo.close()
        }
    }
}
