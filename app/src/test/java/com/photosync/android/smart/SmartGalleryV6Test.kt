package com.photosync.android.smart

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.search.MediaSearchEngine
import com.photosync.android.search.MediaSearchQuery
import com.photosync.android.search.SmartCategoryFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class SmartGalleryV6Test {

    private fun sampleItem(
        id: Long,
        name: String = "IMG_$id.jpg",
        album: String = "Camera",
        sizeBytes: Long = 2_000_000L,
        sha256: String? = "sha_$id",
        perceptualHash: String? = null,
        blurScore: Float? = 65f,
        faceCount: Int = 0,
        sceneTags: String? = "photo",
        ocrText: String? = null,
        smartIndexed: Boolean = true,
        isFavorite: Boolean = false,
        isVideo: Boolean = false,
        takenAtMillis: Long = 1_734_400_000_000L,
    ) = SyncMediaEntity(
        mediaStoreId = id,
        contentUri = "content://media/external/images/media/$id",
        displayName = name,
        albumName = album,
        relativePath = "DCIM/$album",
        mimeType = if (isVideo) "video/mp4" else "image/jpeg",
        sizeBytes = sizeBytes,
        takenAtMillis = takenAtMillis,
        modifiedAtMillis = takenAtMillis,
        isVideo = isVideo,
        sha256 = sha256,
        syncStatus = SyncStatus.SYNCED,
        perceptualHash = perceptualHash,
        blurScore = blurScore,
        faceCount = faceCount,
        sceneTags = sceneTags,
        ocrText = ocrText,
        smartIndexed = smartIndexed,
        isFavorite = isFavorite,
    )

    @Test
    fun `perceptual dHash produces deterministic distance 0 for identical and high distance for inverted gradients`() {
        val leftToRightBright = IntArray(72) { idx ->
            val x = idx % 9
            240 - x * 25
        }
        val rightToLeftBright = IntArray(72) { idx ->
            val x = idx % 9
            x * 25
        }

        val h1 = SmartMediaAnalyzer.computeDHashFromLuma9x8(leftToRightBright)
        val h1Again = SmartMediaAnalyzer.computeDHashFromLuma9x8(leftToRightBright)
        val h2 = SmartMediaAnalyzer.computeDHashFromLuma9x8(rightToLeftBright)

        assertEquals(16, h1.length)
        assertEquals(0, SmartMediaAnalyzer.hammingDistanceHex(h1, h1Again))
        assertTrue(SmartMediaAnalyzer.hammingDistanceHex(h1, h2) >= 32)
    }

    @Test
    fun `Laplacian sharpness clearly separates crisp detail from uniform blur`() {
        val w = 24
        val h = 24
        val sharpGrid = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if ((x + y) % 2 == 0) 240 else 15
        }
        val flatBlurGrid = IntArray(w * h) { 128 }

        val sharpScore = SmartMediaAnalyzer.computeLaplacianSharpness(sharpGrid, w, h)
        val blurScore = SmartMediaAnalyzer.computeLaplacianSharpness(flatBlurGrid, w, h)

        assertTrue("Expected sharp score > 100, got $sharpScore", sharpScore > 100f)
        assertEquals(0f, blurScore, 0.001f)
    }

    @Test
    fun `scene tagger classifies people, sunset, documents, and blurry shots accurately`() {
        val sunsetGroup = SmartMediaAnalyzer.extractVisualSceneTags(
            width = 1600,
            height = 900,
            avgR = 200f,
            avgG = 135f,
            avgB = 90f,
            lumaStdDev = 45f,
            sharpness = 82f,
            displayName = "IMG_BEACH_ai_123.jpg",
            relativePath = "Pictures/PhotoSync Edits",
            albumName = "PhotoSync Edits",
            isVideo = false,
            timestampMillis = 1_734_454_800_000L,
            faceCount = 2,
            zoneId = ZoneId.of("UTC"),
        )
        assertTrue(sunsetGroup.containsAll(listOf("sunset", "people", "group", "studio edit", "warm")))

        val receipt = SmartMediaAnalyzer.extractVisualSceneTags(
            width = 1080,
            height = 2400,
            avgR = 220f,
            avgG = 220f,
            avgB = 218f,
            lumaStdDev = 30f,
            sharpness = 18f,
            displayName = "Screenshot_2026.png",
            relativePath = "Pictures/Screenshots",
            albumName = "Screenshots",
            isVideo = false,
            timestampMillis = 1_734_454_800_000L,
            highContrastDocumentHint = true,
            zoneId = ZoneId.of("UTC"),
        )
        assertTrue(receipt.containsAll(listOf("screenshot", "document", "text", "monochrome", "blurry")))
    }

    @Test
    fun `cleanup engine groups exact and near duplicates keeping sharpest or favorite item`() {
        val exact1 = sampleItem(1, sizeBytes = 3_000_000L, sha256 = "samehash", blurScore = 45f)
        val exact2 = sampleItem(2, sizeBytes = 3_000_000L, sha256 = "samehash", blurScore = 95f, isFavorite = true)

        // Near duplicate perceptual hashes (Hamming distance 1)
        val near1 = sampleItem(3, sizeBytes = 2_200_000L, sha256 = "uniq3", perceptualHash = "ffffffffffffffff", blurScore = 88f)
        val near2 = sampleItem(4, sizeBytes = 2_100_000L, sha256 = "uniq4", perceptualHash = "fffffffffffffffe", blurScore = 22f)
        val distinctSharp = sampleItem(5, sizeBytes = 2_500_000L, sha256 = "uniq5", perceptualHash = "0000000000000000", blurScore = 92f)

        val groups = SmartCleanupEngine.findDuplicateGroups(listOf(exact1, exact2, near1, near2, distinctSharp))
        assertEquals(2, groups.size)

        val exactGroup = groups.first { it.reason.startsWith("Exact") }
        assertEquals(2L, exactGroup.suggestedKeepId)
        assertEquals(3_000_000L, exactGroup.potentialSavingsBytes)

        val similarGroup = groups.first { it.reason.startsWith("Similar") }
        assertEquals(3L, similarGroup.suggestedKeepId)
        assertEquals(2_100_000L, similarGroup.potentialSavingsBytes)

        val blurry = SmartCleanupEngine.findBlurryPhotos(listOf(exact1, exact2, near1, near2, distinctSharp))
        assertEquals(listOf(4L), blurry.map { it.mediaStoreId })
    }

    @Test
    fun `cleanup engine prefers higher resolution and higher quality size over recompressed copies`() {
        val originalFullRes = sampleItem(
            id = 20,
            sizeBytes = 4_200_000L,
            perceptualHash = "aaaaaaaaaaaaaaaa",
            blurScore = 62f,
        )
        val compressedThumb = sampleItem(
            id = 21,
            sizeBytes = 190_000L,
            perceptualHash = "aaaaaaaaaaaaaaab",
            blurScore = 95f,
        )
        val qualityMap = mapOf(
            20L to PhotoQualityInfo(width = 4000, height = 3000),
            21L to PhotoQualityInfo(width = 1280, height = 960),
        )

        val groups = SmartCleanupEngine.findDuplicateGroups(
            items = listOf(compressedThumb, originalFullRes),
            qualityByMediaId = qualityMap,
        )
        assertEquals(1, groups.size)
        assertEquals(20L, groups.first().suggestedKeepId)
        assertEquals(190_000L, groups.first().potentialSavingsBytes)
    }

    @Test
    fun `semantic search matches OCR text, scene tags, named people, and smart categories`() {
        val docShot = sampleItem(
            id = 10,
            name = "scan_01.jpg",
            sceneTags = "photo, document, text",
            ocrText = "Flight boarding pass JFK Gate B22",
        )
        val momPortrait = sampleItem(
            id = 11,
            name = "dinner.jpg",
            faceCount = 1,
            sceneTags = "photo, people, warm, night",
        )
        val skyShot = sampleItem(
            id = 12,
            name = "hills.jpg",
            sceneTags = "photo, sky, nature, sunset",
        )
        val blurryShot = sampleItem(
            id = 13,
            name = "shake.jpg",
            blurScore = 14f,
            sceneTags = "photo, blurry",
        )

        val all = listOf(docShot, momPortrait, skyShot, blurryShot)
        val labelsMap = mapOf(11L to listOf("Mom"))

        // OCR token match
        assertEquals(
            listOf(10L),
            MediaSearchEngine.filter(all, MediaSearchQuery(text = "boarding JFK"), personLabelsByMediaId = labelsMap)
                .map { it.mediaStoreId },
        )

        // Named face cluster match
        assertEquals(
            listOf(11L),
            MediaSearchEngine.filter(all, MediaSearchQuery(text = "mom"), personLabelsByMediaId = labelsMap)
                .map { it.mediaStoreId },
        )

        // Scene tag match
        assertEquals(
            listOf(12L),
            MediaSearchEngine.filter(all, MediaSearchQuery(text = "sunset"), personLabelsByMediaId = labelsMap)
                .map { it.mediaStoreId },
        )

        // Smart categories
        assertEquals(listOf(10L), MediaSearchEngine.filter(all, MediaSearchQuery(smartCategory = SmartCategoryFilter.DOCUMENTS)).map { it.mediaStoreId })
        assertEquals(listOf(11L), MediaSearchEngine.filter(all, MediaSearchQuery(smartCategory = SmartCategoryFilter.PEOPLE)).map { it.mediaStoreId })
        assertEquals(listOf(12L), MediaSearchEngine.filter(all, MediaSearchQuery(smartCategory = SmartCategoryFilter.SCENIC)).map { it.mediaStoreId })
        assertEquals(listOf(13L), MediaSearchEngine.filter(all, MediaSearchQuery(smartCategory = SmartCategoryFilter.BLURRY)).map { it.mediaStoreId })
    }

    @Test
    fun `memories and auto albums organize library into highlights and thematic groups`() {
        val now = 1_734_500_000_000L
        val items = listOf(
            sampleItem(1, name = "a_edit_1.jpg", faceCount = 1, sceneTags = "photo, people, studio edit", ocrText = "Invoice 9021", takenAtMillis = now - 86_400_000L),
            sampleItem(2, name = "b.jpg", faceCount = 2, sceneTags = "photo, people, sky", takenAtMillis = now - 172_800_000L),
            sampleItem(3, name = "c.jpg", sceneTags = "photo, nature, sunset, night", takenAtMillis = now - 259_200_000L),
        )

        val memories = MemoriesGenerator.generateMemories(items, nowMillis = now)
        assertTrue(memories.any { it.title == "Recent Highlights" })
        assertTrue(memories.any { it.title == "Faces & Portraits" })

        val autoAlbums = MemoriesGenerator.generateAutoAlbums(items)
        val titles = autoAlbums.map { it.title }
        assertTrue(titles.contains("Documents & Text"))
        assertTrue(titles.contains("People & Portraits"))
        assertTrue(titles.contains("Nature & Skies"))
        assertTrue(titles.contains("Night & Warm Glow"))
        assertTrue(titles.contains("Studio Edits & AI"))
        assertFalse(autoAlbums.isEmpty())
    }
}
