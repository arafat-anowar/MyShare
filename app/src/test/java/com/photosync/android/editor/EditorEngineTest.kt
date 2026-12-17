package com.photosync.android.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorEngineTest {

    @Test
    fun `history commits, undoes, redoes, and clears redo branch on new edit`() {
        val history = EditorHistory(maxDepth = 3)
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)

        val s1 = PhotoEditState(rotationDegrees = 90)
        val s2 = s1.copy(flipHorizontal = true)
        val s3 = s2.copy(filter = EditorFilter.Vivid)
        val s4 = s3.copy(adjustments = EditorAdjustments(brightness = 0.25f))

        history.commit(s1)
        assertTrue(history.canUndo)
        history.commit(s2)
        history.commit(s3)
        history.commit(s4)

        // maxDepth = 3 evicts the oldest initial default state
        assertEquals(s4, history.current)
        assertEquals(s3, history.undo())
        assertTrue(history.canRedo)
        assertEquals(s4, history.redo())

        // Undoing twice then committing clears redo stack
        history.undo()
        val branched = s3.copy(filter = EditorFilter.Mono)
        history.commit(branched)
        assertFalse(history.canRedo)
        assertEquals(branched, history.current)

        // Depth is bounded to 3 undo steps
        assertEquals(s3, history.undo())
        assertEquals(s2, history.undo())
        assertEquals(s1, history.undo())
        assertFalse(history.canUndo)

        history.reset()
        assertEquals(PhotoEditState(), history.current)
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
    }

    @Test
    fun `rotations wrap cleanly across 360 degrees`() {
        assertEquals(90, EditorTransformMath.rotateClockwise90(0))
        assertEquals(0, EditorTransformMath.rotateClockwise90(270))
        assertEquals(270, EditorTransformMath.rotateCounterClockwise90(0))
        assertEquals(180, EditorTransformMath.rotateCounterClockwise90(270))
    }

    @Test
    fun `aspect ratio presets center valid crop bounds within oriented dimensions`() {
        val squareOnWide = EditorTransformMath.applyAspectRatioPreset(
            preset = AspectRatioPreset.Square,
            orientedWidth = 2000,
            orientedHeight = 1000,
        )
        assertEquals(0.25f, squareOnWide.left, 0.001f)
        assertEquals(0.75f, squareOnWide.right, 0.001f)
        assertEquals(0f, squareOnWide.top, 0.001f)
        assertEquals(1f, squareOnWide.bottom, 0.001f)

        val ratio16By9OnSquare = EditorTransformMath.applyAspectRatioPreset(
            preset = AspectRatioPreset.Ratio16_9,
            orientedWidth = 1000,
            orientedHeight = 1000,
        )
        val pixelAspect = (ratio16By9OnSquare.width * 1000f) / (ratio16By9OnSquare.height * 1000f)
        assertEquals(16f / 9f, pixelAspect, 0.01f)
    }

    @Test
    fun `dragging crop corner enforces minimum span and image bounds`() {
        val dragged = EditorTransformMath.dragCorner(
            current = CropRect(),
            corner = CropCorner.TopLeft,
            deltaX = 0.99f,
            deltaY = 0.99f,
            aspectPreset = AspectRatioPreset.Free,
            orientedWidth = 1200,
            orientedHeight = 900,
        )
        assertTrue(dragged.width >= EditorTransformMath.MIN_CROP_SPAN - 0.0001f)
        assertTrue(dragged.height >= EditorTransformMath.MIN_CROP_SPAN - 0.0001f)
        assertTrue(dragged.left >= 0f && dragged.right <= 1f)
        assertTrue(dragged.top >= 0f && dragged.bottom <= 1f)
    }

    @Test
    fun `color matrix produces identity for default state and monochrome equality for Mono filter`() {
        val neutral = EditorColorMatrix.buildCombinedMatrix(PhotoEditState())
        val identity = EditorColorMatrix.identity()
        assertEquals(20, neutral.size)
        for (i in 0 until 20) {
            assertEquals(identity[i], neutral[i], 0.0001f)
        }

        val mono = EditorColorMatrix.filterMatrix(EditorFilter.Mono)
        // Red, green, and blue channels have identical luminance weights on R/G/B rows
        assertEquals(mono[0], mono[5], 0.0001f)
        assertEquals(mono[5], mono[10], 0.0001f)
        assertEquals(mono[1], mono[6], 0.0001f)
        assertEquals(mono[2], mono[12], 0.0001f)

        val brightened = EditorColorMatrix.adjustmentMatrix(EditorAdjustments(brightness = 0.5f))
        assertTrue(brightened[4] > 0f)
        assertTrue(brightened[9] > 0f)
        assertTrue(brightened[14] > 0f)
    }

    @Test
    fun `edited display name never collides with original and strips repeated edit suffixes`() {
        val firstEdit = EditorImageExporter.buildEditedDisplayName("IMG_2026.png", 1700000000000L)
        assertEquals("IMG_2026_edit_1700000000000.jpg", firstEdit)

        val secondEdit = EditorImageExporter.buildEditedDisplayName(firstEdit, 1700000005000L)
        assertEquals("IMG_2026_edit_1700000005000.jpg", secondEdit)
    }

    @Test
    fun `computeInSampleSize scales down huge photos safely without going below 1`() {
        assertEquals(1, EditorImageExporter.computeInSampleSize(1080, 1440, 1440))
        assertEquals(4, EditorImageExporter.computeInSampleSize(6000, 4000, 1440))
        assertEquals(1, EditorImageExporter.computeInSampleSize(0, 0, 1440))
    }
}
