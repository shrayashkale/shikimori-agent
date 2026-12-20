package com.phoneuse.screen

import com.phoneuse.model.VisionProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CoordinateSpaceTest {
    /** Portrait, landscape, the near-square inside of a foldable in both turns, its narrow cover, a small phone. */
    private val displays = listOf(
        ImageSize(1080, 2400), ImageSize(2400, 1080), ImageSize(1856, 2160), ImageSize(2160, 1856), ImageSize(904, 2316), ImageSize(720, 1280),
    )
    private val models = listOf("claude-opus-4-8", "claude-sonnet-4-5", "gpt-5.5", "gpt-4o", "gemini-3-pro", "grok-4", "qwen3-vl")

    @Test fun aPointSurvivesTheRoundTripToWithinOneUnitOfTheModelsSpace() {
        for (id in models) for (display in displays) {
            val vision = VisionProfile.of(id)
            val image = vision.limits.fit(display.width, display.height)
            val space = CoordinateSpace(vision.format, image, display)
            val unitX = if (vision.format == CoordinateFormat.IMAGE_PIXELS) display.width / image.width.toDouble() else display.width / 1000.0
            val unitY = if (vision.format == CoordinateFormat.IMAGE_PIXELS) display.height / image.height.toDouble() else display.height / 1000.0
            for (x in 0 until display.width step 37) {
                val back = space.xToDisplay(space.xFromDisplay(x))
                assertTrue("$id $display x=$x back=$back", abs(back - x) <= unitX + 1)
            }
            for (y in 0 until display.height step 37) {
                val back = space.yToDisplay(space.yFromDisplay(y))
                assertTrue("$id $display y=$y back=$back", abs(back - y) <= unitY + 1)
            }
            // And the model's own numbers come back exactly, so a centre in the list is the point it can tap.
            for (v in 0 until image.width step 41) {
                if (vision.format == CoordinateFormat.IMAGE_PIXELS) assertEquals(v, space.xFromDisplay(space.xToDisplay(v)))
            }
        }
    }

    @Test fun pixelsScaleByTheImageAndNormalizedByTheDisplay() {
        val px = CoordinateSpace(CoordinateFormat.IMAGE_PIXELS, ImageSize(576, 1280), ImageSize(1080, 2400))
        assertEquals(540, px.xToDisplay(288))
        assertEquals(1200, px.yToDisplay(640))
        assertEquals(1079, px.xToDisplay(575))
        val norm = CoordinateSpace(CoordinateFormat.NORMALIZED_1000, ImageSize(576, 1280), ImageSize(1080, 2400))
        assertEquals(540, norm.xToDisplay(500))
        assertEquals(1200, norm.yToDisplay(500))
        assertEquals(0, norm.xToDisplay(0))
        // 1000 is the far edge, still on the display.
        assertEquals(1079, norm.xToDisplay(1000))
        assertEquals(2399, norm.yToDisplay(1000))
        assertEquals(187, px.spanToDisplay(100))
        assertEquals(108, norm.spanToDisplay(100))
        assertEquals(1, norm.spanToDisplay(0))
    }

    @Test fun aValueOutsideTheImageIsAnErrorThatNamesTheRange() {
        val px = CoordinateSpace(CoordinateFormat.IMAGE_PIXELS, ImageSize(576, 1280), ImageSize(1080, 2400))
        val e = assertThrows(CoordinateRangeException::class.java) { px.xToDisplay(576, "x1") }
        assertEquals("x1=576 is outside the screenshot; x1 goes from 0 to 575", e.message)
        assertThrows(CoordinateRangeException::class.java) { px.yToDisplay(-1) }
        val norm = px.copy(format = CoordinateFormat.NORMALIZED_1000)
        assertThrows(CoordinateRangeException::class.java) { norm.yToDisplay(1001) }
    }

    @Test fun noProviderHasToResizeTheImageAgain() {
        for (display in displays) {
            fun tokens(s: ImageSize, patch: Int) = ((s.width + patch - 1) / patch) * ((s.height + patch - 1) / patch)
            val standard = VisionProfile.of("claude-sonnet-4-5").limits.fit(display.width, display.height)
            assertTrue("$display $standard", tokens(standard, 28) <= 1568 && maxOf(standard.width, standard.height) <= 1568)
            val high = VisionProfile.of("claude-opus-4-8").limits.fit(display.width, display.height)
            assertTrue(tokens(high, 28) <= 4784 && maxOf(high.width, high.height) <= 2576)
            val gpt = VisionProfile.of("gpt-5.5").limits.fit(display.width, display.height)
            assertTrue(tokens(gpt, 32) <= 2500)
            val tiled = VisionProfile.of("gpt-4o").limits.fit(display.width, display.height)
            assertTrue(minOf(tiled.width, tiled.height) <= 768 && maxOf(tiled.width, tiled.height) <= 2048)
            for (s in listOf(standard, high, gpt, tiled)) {
                val drift = s.width * display.height.toDouble() / (s.height * display.width)
                assertTrue("$display $s keeps its shape", abs(drift - 1) < 0.01)
            }
        }
        // The near-square foldable is over the standard token limit at the app's own 1280 px.
        val fold = VisionProfile.of("claude-sonnet-4-5").limits.fit(1856, 2160)
        assertTrue(fold.toString(), fold.height < 1280)
        // A small screen is never enlarged.
        assertEquals(ImageSize(720, 1280), ImageLimits().fit(720, 1280))
        assertEquals(ImageSize(320, 640), ImageLimits().fit(320, 640))
    }
}
