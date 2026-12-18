package com.photosync.desktop.smart

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.MediaSearchEngine
import com.photosync.desktop.data.MediaSearchFilter
import com.photosync.desktop.data.SmartMediaIndexRecord
import com.photosync.desktop.model.MediaItemRecord
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SmartGalleryCollectionsTest {

    private fun itemAt(id: String, name: String, date: LocalDate, favorite: Boolean = false): LibraryMediaItem {
        val ts = date.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return LibraryMediaItem(
            record = MediaItemRecord(
                id = id,
                fileName = name,
                relativePath = "${date.year}/$name",
                mimeType = "image/jpeg",
                sizeBytes = 1024L,
                sha256 = "sha_$id",
                takenAtMillis = ts,
                modifiedAtMillis = ts,
                deviceId = "phone-1",
                storedFilePath = "C:\\backup\\$name",
                createdAtMillis = ts,
            ),
            albumName = "Camera",
            isFavorite = favorite,
        )
    }

    private fun indexFor(
        mediaId: String,
        tags: List<String>,
        ocrText: String = "",
        pHash: String = "0000000000000001",
        blurScore: Float = 120f,
        isBlurry: Boolean = false,
        faceClusterId: String? = null,
        category: String = "General",
    ): SmartMediaIndexRecord = SmartMediaIndexRecord(
        mediaId = mediaId,
        contentSha256 = "sha_$mediaId",
        width = 800,
        height = 600,
        tags = tags,
        ocrText = ocrText,
        perceptualHash = pHash,
        blurScore = blurScore,
        isBlurry = isBlurry,
        faceCount = if (faceClusterId != null) 1 else 0,
        faceClusterId = faceClusterId,
        faceSignatureHex = if (faceClusterId != null) "a080a080a080a080" else null,
        autoCategory = category,
        indexedAtMillis = 1000L,
    )

    @Test
    fun `search filters across AI tags, OCR text, face clusters, smart categories, and blurry flags`() {
        val d = LocalDate.of(2026, 8, 10)
        val nature = itemAt("1", "IMG_001.jpg", d)
        val doc = itemAt("2", "IMG_002.jpg", d)
        val blurryPortrait = itemAt("3", "IMG_003.jpg", d)

        val idxMap = mapOf(
            "1" to indexFor("1", listOf("sunset", "sky", "outdoor"), pHash = "1111000011110000", category = "Nature"),
            "2" to indexFor("2", listOf("text", "document"), ocrText = "HOTEL RECEIPT 450", pHash = "aaaaaaaa00000000", category = "Documents"),
            "3" to indexFor("3", listOf("portrait", "blurry"), blurScore = 12f, isBlurry = true, faceClusterId = "person_1", category = "Portraits"),
        )

        val sunsetHits = MediaSearchEngine.filter(
            items = listOf(nature, doc, blurryPortrait),
            filter = MediaSearchFilter(query = "sunset"),
            smartIndexesById = idxMap,
        )
        assertEquals(listOf("1"), sunsetHits.map { it.record.id })

        val ocrHits = MediaSearchEngine.filter(
            items = listOf(nature, doc, blurryPortrait),
            filter = MediaSearchFilter(query = "RECEIPT"),
            smartIndexesById = idxMap,
        )
        assertEquals(listOf("2"), ocrHits.map { it.record.id })

        val blurryHits = MediaSearchEngine.filter(
            items = listOf(nature, doc, blurryPortrait),
            filter = MediaSearchFilter(onlyBlurry = true),
            smartIndexesById = idxMap,
        )
        assertEquals(listOf("3"), blurryHits.map { it.record.id })

        val faceHits = MediaSearchEngine.filter(
            items = listOf(nature, doc, blurryPortrait),
            filter = MediaSearchFilter(faceClusterId = "person_1"),
            smartIndexesById = idxMap,
        )
        assertEquals(listOf("3"), faceHits.map { it.record.id })
    }

    @Test
    fun `builds On This Day memories, year rewind, auto albums, duplicates, and blurry cleanup lists`() {
        val nowDate = LocalDate.of(2026, 12, 18)
        val nowMillis = nowDate.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val otd2024a = itemAt("1", "trip1.jpg", LocalDate.of(2024, 12, 18), favorite = true)
        val otd2024b = itemAt("2", "trip2.jpg", LocalDate.of(2024, 12, 18))
        val recentDup = itemAt("3", "trip1_dup.jpg", LocalDate.of(2026, 12, 10))
        val blurryShot = itemAt("4", "shaky.jpg", LocalDate.of(2026, 12, 11))

        val indexes = listOf(
            indexFor("1", listOf("outdoor", "sky"), pHash = "0f0f0f0f0f0f0f0f", blurScore = 180f, category = "Nature"),
            indexFor("2", listOf("portrait"), pHash = "ff00ff00ff00ff00", blurScore = 110f, faceClusterId = "person_1", category = "Portraits"),
            indexFor("3", listOf("outdoor", "sky"), pHash = "0f0f0f0f0f0f0f0e", blurScore = 90f, category = "Nature"),
            indexFor("4", listOf("blurry"), pHash = "123456789abcdef0", blurScore = 10f, isBlurry = true, category = "General"),
        )

        val snapshot = SmartGalleryCollections.buildSnapshot(
            items = listOf(otd2024a, otd2024b, recentDup, blurryShot),
            indexes = indexes,
            nowMillis = nowMillis,
            zoneId = ZoneOffset.UTC,
        )

        assertEquals(4, snapshot.indexedCount)
        assertTrue(snapshot.memories.any { it.id == "on_this_day_2024" && it.title.contains("2 Years Ago") })
        assertTrue(snapshot.memories.any { it.id == "highlights_sharp" })
        assertTrue(snapshot.memories.any { it.id == "year_review_2024" })
        assertEquals(1, snapshot.duplicateGroups.size)
        assertEquals("1", snapshot.duplicateGroups.single().keepMediaId)
        assertEquals(listOf("4"), snapshot.blurryItems.map { it.record.id })
        assertTrue(snapshot.autoAlbums.any { it.category == "Nature" && it.items.size == 2 })
        assertEquals(1, snapshot.faceGroups.size)
    }
}
