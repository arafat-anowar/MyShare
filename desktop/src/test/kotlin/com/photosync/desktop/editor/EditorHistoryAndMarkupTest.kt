package com.photosync.desktop.editor

import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class EditorHistoryAndMarkupTest {

    @Test
    fun `history stack pushes, undoes, redoes, and clears redo future on new edit`() {
        var history = EditorHistoryStack()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)

        val step1 = history.current.copy(filterPreset = PhotoFilterPreset.VIVID)
        history = history.push(step1)
        val step2 = step1.copy(adjustments = ColorAdjustments(brightness = 0.25f))
        history = history.push(step2)

        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals(step2, history.current)

        history = history.undo()
        assertEquals(step1, history.current)
        assertTrue(history.canRedo)

        history = history.undo()
        assertEquals(PhotoEditRecipe(), history.current)
        assertFalse(history.canUndo)

        history = history.redo()
        assertEquals(step1, history.current)

        // New edit discards redo branch
        val branched = step1.copy(filterPreset = PhotoFilterPreset.MONO)
        history = history.push(branched)
        assertFalse(history.canRedo)
        assertEquals(branched, history.current)
    }

    @Test
    fun `renders strokes, text overlays, and vector stickers without mutating source canvas`() {
        val blank = BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB).apply {
            val g = createGraphics()
            g.color = Color.BLACK
            g.fillRect(0, 0, 200, 200)
            g.dispose()
        }

        val recipe = PhotoEditRecipe(
            strokes = listOf(
                DrawStrokeLayer(
                    id = "s1",
                    points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.3f, 0.1f)),
                    colorArgb = Color.RED.rgb,
                    widthFraction = 0.04f,
                ),
            ),
            stickerOverlays = listOf(
                StickerOverlayLayer(
                    id = "st1",
                    kind = StickerKind.STAR,
                    x = 0.5f,
                    y = 0.5f,
                    sizeFraction = 0.25f,
                    colorArgb = Color.YELLOW.rgb,
                ),
            ),
            textOverlays = listOf(
                TextOverlayLayer(
                    id = "t1",
                    text = "HELLO",
                    x = 0.5f,
                    y = 0.85f,
                    colorArgb = Color.WHITE.rgb,
                ),
            ),
        )
        assertTrue(recipe.hasChanges)

        val rendered = PhotoEditEngine.applyRecipe(blank, recipe)

        // Source remained completely untouched
        assertEquals(Color.BLACK.rgb, blank.getRGB(40, 20))
        // Red stroke drawn around (40, 20)
        val strokePixel = Color(rendered.getRGB(40, 20))
        assertTrue(strokePixel.red > 200 && strokePixel.green < 50)
        // Yellow star drawn at center (100, 100)
        val stickerPixel = Color(rendered.getRGB(100, 100))
        assertTrue(stickerPixel.red > 200 && stickerPixel.green > 200)
        // Text region near (100, 170) has non-black pixels
        val textRegionChanged = (70..130).any { x ->
            (155..185).any { y -> rendered.getRGB(x, y) != Color.BLACK.rgb }
        }
        assertTrue(textRegionChanged)
        // Untouched corner remains black
        assertNotEquals(rendered.getRGB(100, 100), rendered.getRGB(195, 5))
        assertEquals(Color.BLACK.rgb, rendered.getRGB(195, 5))
    }
}
