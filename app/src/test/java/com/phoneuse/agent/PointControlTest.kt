package com.phoneuse.agent

import com.phoneuse.model.InputItem
import com.phoneuse.model.VisionProfile
import com.phoneuse.risk.RiskCategory
import com.phoneuse.screen.Bounds
import com.phoneuse.screen.CompressedScreen
import com.phoneuse.screen.ImageSize
import com.phoneuse.screen.ScreenSnapshot
import com.phoneuse.screen.UiNode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Tapping what the model sees: its coordinates become display pixels, and accessibility checks the point. */
class PointControlTest {
    private fun node(
        label: String?, b: Bounds, window: Int = 0, clickable: Boolean = true, hint: String? = null, focused: Boolean = false, viewId: String? = null,
    ) = UiNode(
        windowId = window, path = listOf(b.left, b.top), className = if (hint != null) "android.widget.EditText" else "android.widget.Button",
        text = label, contentDescription = null, hint = hint, viewId = viewId, bounds = b, clickable = clickable, editable = hint != null, focused = focused,
    )

    private val buy = node("구매", Bounds(400, 1900, 680, 2000))
    private val page = ScreenSnapshot("com.app", 1080, 2400, listOf(node("제목", Bounds(0, 100, 1080, 200)), buy), density = 2.75f)

    private class Rig(first: ScreenSnapshot, model: String? = null, images: Boolean = true) {
        val dev = FakeDeviceController(listOf(first))
        val gate = FakeUserGate()
        val ex = ToolExecutor(dev, gate, screenshots = images, vision = model?.let { VisionProfile.of(it) } ?: VisionProfile.UNSCALED)
        suspend fun seen(): CompressedScreen = checkNotNull(ex.observe().screen)
        suspend fun run(tool: String, args: String, on: CompressedScreen?) = ex.execute(InputItem.FunctionCall("c", tool, declared(tool, args)), on).output
        fun show(next: ScreenSnapshot) { dev.snapshots.clear(); dev.snapshots += next }
        val touches get() = dev.calls.filter { c -> listOf("tap(", "longPress(", "swipe(", "pinch(", "click(", "executeTwo").any(c::startsWith) }
    }

    private val models = listOf("claude-opus-4-8", "claude-sonnet-4-5", "gpt-5.5", "gpt-4o", "gemini-3-pro", "grok-4", "some-model")

    /** The centre the list shows is the point that lands on the element, for every family and shape of screen. */
    @Test fun theListsCentreLandsOnTheElementForEveryModelAndScreen() = runTest {
        for (model in models) for (size in listOf(1080 to 2400, 2400 to 1080, 1856 to 2160, 720 to 1280)) {
            val (w, h) = size
            val target = node("여기", Bounds(w * 6 / 10, h * 7 / 10, w * 6 / 10 + 120, h * 7 / 10 + 90))
            val r = Rig(ScreenSnapshot("com.app", w, h, listOf(node("제목", Bounds(0, 0, w, 60)), target), density = 2.75f), model)
            val screen = r.seen()
            val line = screen.shownText.lines().first { "여기" in it }
            val (x, y) = Regex("""\((\d+),(\d+)\)$""").find(line)!!.destructured
            val out = r.run("tap", """{"x":$x,"y":$y}""", screen)
            assertTrue("$model $size: $out", out.startsWith("OK"))
            val (tx, ty) = Regex("""tap\((\d+),(\d+)\)""").find(r.touches.single())!!.destructured
            assertTrue("$model $size $line -> ${r.touches}", abs(tx.toInt() - (target.bounds.left + 60)) <= 3 && abs(ty.toInt() - (target.bounds.top + 45)) <= 3)
        }
    }

    @Test fun theScreenSaysItsSizeInTheModelsOwnUnits() = runTest {
        assertTrue(Rig(page, "gpt-5.5").seen().shownText.contains("screen 576x1280 px (x 0-575, y 0-1279)"))
        val normalized = Rig(page, "gemini-3-pro").seen().shownText
        assertTrue(normalized, "screen coordinates 0-1000" in normalized && "1080" !in normalized)
    }

    @Test fun theSizeOfTheImageActuallySentIsWhatCounts() = runTest {
        val r = Rig(page, "gpt-5.5")
        r.dev.imageSize = ImageSize(540, 1200)
        r.run("tap", """{"x":270,"y":975}""", r.seen())
        assertEquals(listOf("tap(541,1951)"), r.touches)
    }

    @Test fun everyCoordinateToolIsConvertedOnce() = runTest {
        val r = Rig(page, "gemini-3-pro")
        val s = r.seen()
        r.run("long_press", """{"x":500,"y":812}""", s)
        r.run("swipe", """{"x1":500,"y1":750,"x2":500,"y2":250}""", s)
        r.run("pinch", """{"x":500,"y":500,"zoom":"in"}""", s)
        r.run("batch", """{"actions":[{"tool":"swipe","args":{"x1":100,"y1":500,"x2":900,"y2":500}}]}""", s)
        assertEquals(listOf("longPress(540,1949)", "swipe(540,1800,540,600,300)", "pinch(540,1200,in)", "swipe(108,1200,972,1200,300)"), r.touches)
        val rotated = r.run("rotate", """{"x":500,"y":500,"direction":"clockwise","degrees":45,"spread_px":200}""", s)
        val plan = r.dev.gestures.last().first as TwoFingerGesture.Rotation
        assertEquals(TwoFingerGesture.Rotation(540, 1200, 108, 45), plan)
        // The result speaks the model's units too.
        assertTrue(rotated, rotated.startsWith("OK — pivot (500, 500), finger starts (400, 500) and (600, 500)"))
        r.run("two_finger_swipe", """{"x1":500,"y1":500,"x2":500,"y2":400}""", s)
        assertEquals(1200 to 960, (r.dev.gestures.last().first as TwoFingerGesture.Swipe).let { it.y1 to it.y2 })
    }

    @Test fun aValueOutOfRangeIsRefusedWithTheRangeAndNothingRuns() = runTest {
        for ((model, bad, range) in listOf(Triple("gpt-5.5", 576, "x goes from 0 to 575"), Triple("gemini-3-pro", 1001, "x goes from 0 to 1000"), Triple("gpt-5.5", -1, "x goes from 0 to 575"))) {
            val r = Rig(page, model)
            val s = r.seen()
            val single = r.run("tap", """{"x":$bad,"y":10}""", s)
            assertTrue(single, single.startsWith("ERROR: invalid arguments") && range in single)
            // In a batch the earlier steps do not run either.
            val batch = r.run("batch", """{"actions":[{"tool":"press_key","args":{"key":"back"}},{"tool":"tap","args":{"x":$bad,"y":10}}]}""", s)
            assertTrue(batch, range in batch)
            assertTrue(r.touches.isEmpty() && r.dev.calls.none { it.startsWith("globalAction") })
        }
    }

    // ---- the point is checked, never moved to something else ----------------------------------

    @Test fun aPointIsARealTouchWhereTheModelLookedAndNotAnAccessibilityClick() = runTest {
        val r = Rig(page)
        r.dev.clickWorks = true
        r.run("tap", """{"x":500,"y":1940}""", r.seen())
        assertEquals(listOf("tap(500,1940)"), r.touches)
    }

    @Test fun withNothingListedThereThePictureDecides() = runTest {
        val r = Rig(page)
        assertTrue(r.run("tap", """{"x":540,"y":1000}""", r.seen()).startsWith("OK"))
        assertEquals(listOf("tap(540,1000)"), r.touches)
        // A game or a map with no elements at all works the same.
        val bare = Rig(ScreenSnapshot("com.game", 1080, 2400, emptyList()))
        assertTrue(bare.run("tap", """{"x":300,"y":700}""", bare.seen()).startsWith("OK"))
        assertEquals(listOf("tap(300,700)"), bare.touches)
    }

    @Test fun aChangedPointStopsAndShowsTheNewScreen() = runTest {
        val changes = mapOf(
            "another control there" to page.copy(roots = listOf(page.roots[0], buy.copy(text = "삭제"))),
            "gone" to page.copy(roots = listOf(page.roots[0])),
            "moved away" to page.copy(roots = listOf(page.roots[0], buy.copy(bounds = Bounds(400, 1500, 680, 1600)))),
            "something on top" to page.copy(
                // The reader leaves out what a window above covers whole (see WindowReader).
                roots = listOf(page.roots[0], node("광고", Bounds(380, 1880, 700, 2020), window = 9)),
            ),
            "another app" to page.copy(packageName = "com.other"),
            "the phone turned" to page.copy(displayWidth = 2400, displayHeight = 1080),
        )
        for ((why, now) in changes) {
            val r = Rig(page)
            val s = r.seen()
            r.show(now)
            val out = r.run("tap", """{"x":540,"y":1950}""", s)
            assertTrue("$why: $out", out.startsWith("STOPPED"))
            assertTrue(why, r.touches.isEmpty())
        }
        // An empty spot that now holds a control, and an empty spot of a page that is no longer there.
        for (now in listOf(page.copy(roots = page.roots + node("결제", Bounds(400, 950, 680, 1050))), page.copy(roots = listOf(node("다른 화면", Bounds(0, 100, 1080, 200)))))) {
            val r = Rig(page)
            val s = r.seen()
            r.show(now)
            assertTrue(r.run("tap", """{"x":540,"y":1000}""", s).startsWith("STOPPED"))
            assertTrue(r.touches.isEmpty())
        }
    }

    @Test fun aRepeatedLabelMustStandInTheSameRow() = runTest {
        fun list(vararg names: String) = ScreenSnapshot(
            "com.app", 1080, 2400,
            names.flatMapIndexed { i, n ->
                listOf(node(n, Bounds(0, 300 + i * 200, 700, 400 + i * 200), clickable = false), node("삭제", Bounds(800, 300 + i * 200, 1000, 400 + i * 200)))
            },
        )
        val r = Rig(list("우유", "빵", "달걀"))
        val s = r.seen()
        r.show(list("빵", "달걀", "사과"))
        assertTrue(r.run("tap", """{"x":900,"y":350}""", s).startsWith("STOPPED"))
        assertTrue(r.touches.isEmpty())
    }

    @Test fun aTickingNumberIsIgnoredOnlyWhenTheStepIsHarmless() = runTest {
        fun timer(t: String) = ScreenSnapshot("com.app", 1080, 2400, listOf(node("남은 시간 $t", Bounds(100, 500, 900, 600))))
        val r = Rig(timer("0:59"))
        val s = r.seen()
        r.show(timer("0:58"))
        assertTrue(r.run("tap", """{"x":500,"y":550}""", s).startsWith("OK"))
        val paying = Rig(timer("0:59"))
        val p = paying.seen()
        paying.show(timer("0:58"))
        assertTrue(paying.run("tap", """{"x":500,"y":550,"risk":"money"}""", p).startsWith("STOPPED"))
        assertTrue(paying.gate.confirms.isEmpty())
    }

    @Test fun aPointOnTheVeryEdgeIsPulledInsideTheSameControl() = runTest {
        val r = Rig(page)
        // 8 dp at density 2.75 is 22 px.
        r.run("tap", """{"x":400,"y":1999}""", r.seen())
        assertEquals(listOf("tap(422,1977)"), r.touches)
        // Just outside it is not pulled in: that would be choosing another target.
        val out = Rig(page)
        out.run("tap", """{"x":399,"y":1950}""", out.seen())
        assertEquals(listOf("tap(399,1950)"), out.touches)
        // A small control keeps at least its middle half.
        val small = Rig(ScreenSnapshot("com.app", 1080, 2400, listOf(node("x", Bounds(100, 100, 120, 120))), density = 2.75f))
        small.run("tap", """{"x":100,"y":100}""", small.seen())
        assertEquals(listOf("tap(105,105)"), small.touches)
    }

    @Test fun aBatchsLaterPointIsCheckedAgainstWhatTheModelSaw() = runTest {
        val r = Rig(page)
        val s = r.seen()
        r.dev.snapshotHook = { if (r.dev.calls.any { c -> c.startsWith("tap(") }) page.copy(roots = listOf(node("다음 화면", Bounds(0, 0, 1080, 2400)))) else it }
        val out = r.run("batch", """{"actions":[{"tool":"tap","args":{"x":540,"y":150}},{"tool":"tap","args":{"x":540,"y":1950}}]}""", s)
        assertTrue(out, "1. tap: OK" in out && "2. tap: STOPPED" in out)
        assertEquals(1, r.touches.size)
    }

    @Test fun aPinTypedOnTheKeyboardIsLeftToTheUser() = runTest {
        val form = ScreenSnapshot(
            "com.app", 1080, 2400, listOf(node("", Bounds(100, 300, 900, 400), hint = "비밀번호", focused = true), node("다음", Bounds(100, 500, 900, 600))),
            keyboardVisible = true,
        )
        val r = Rig(form)
        val out = r.run("tap", """{"x":300,"y":1900}""", r.seen())
        assertTrue(out, "hand_to_user" in out)
        assertTrue(r.touches.isEmpty())
        assertTrue(r.run("tap", """{"x":500,"y":550}""", r.seen()).startsWith("OK"))
    }

    @Test fun ourOwnScreenIsNotOperatedByPoint() = runTest {
        val r = Rig(page.copy(ownAppInFront = true))
        assertTrue(r.run("tap", """{"x":540,"y":1950}""", r.seen()).startsWith("ERROR"))
        assertTrue(r.touches.isEmpty())
    }

    @Test fun aPictureTakenWhileThePhoneTurnedIsNotShown() = runTest {
        val r = Rig(page, "gpt-5.5")
        r.dev.imageSize = ImageSize(1280, 576)
        val result = r.ex.observe()
        assertFalse("구매" in result.output)
        assertEquals(null, result.screenshot)
    }

    @Test fun textOnlyModeStillTakesPointsInTheSameUnits() = runTest {
        val r = Rig(page, "gemini-3-pro", images = false)
        val s = r.seen()
        assertTrue(s.shownText, "(500,812)" in s.shownText || "(500,813)" in s.shownText)
        assertTrue(r.run("tap", """{"x":500,"y":812}""", s).startsWith("OK"))
        assertEquals(listOf("tap(540,1949)"), r.touches)
    }

    @Test fun aConfirmedPointIsTouchedOnceAndOnlyIfItIsStillThere() = runTest {
        val r = Rig(page)
        assertTrue(r.run("tap", """{"x":540,"y":1950,"risk":"money","effect":"구매"}""", r.seen()).startsWith("OK"))
        assertEquals(listOf(RiskCategory.MONEY), r.gate.confirms.map { it.first })
        assertEquals(1, r.touches.size)
        val changed = Rig(page)
        val s = changed.seen()
        changed.dev.snapshotHook = { if (changed.gate.confirms.isEmpty()) it else page.copy(roots = listOf(page.roots[0], buy.copy(text = "정기 구독"))) }
        assertTrue(changed.run("tap", """{"x":540,"y":1950,"risk":"money"}""", s).startsWith("STOPPED"))
        assertTrue(changed.touches.isEmpty())
    }
}
