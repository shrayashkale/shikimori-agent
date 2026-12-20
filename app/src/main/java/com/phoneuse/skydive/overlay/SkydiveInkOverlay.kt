package com.phoneuse.skydive.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.phoneuse.overlay.TouchMark
import com.phoneuse.overlay.TouchMarks
import com.phoneuse.skydive.InputVisual
import com.phoneuse.skydive.ScreenDetail
import com.phoneuse.skydive.SkydiveDisplay
import com.phoneuse.skydive.SkydiveInk
import com.phoneuse.skydive.control.ScreenPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The window Skydive draws on: full screen, never touchable. It holds the [InkScene] and the agent's touches.
 * Main thread only.
 */
internal class SkydiveInkOverlay(
    private val service: AccessibilityService,
    private val display: SkydiveDisplay,
    /** The last frame, to keep words off busy parts of the app. */
    private val detail: () -> ScreenDetail?,
    /** Where the bubble is. */
    private val bubble: () -> Rect?,
    /** Something the user reads is open over the app. */
    private val hidden: StateFlow<Boolean>,
) {
    private val manager = service.getSystemService(WindowManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var window: OverlayComposeView? = null
    private var scene by mutableStateOf(InkScene())
    private var leaving by mutableStateOf(false)
    private var clearing: Job? = null
    private val touches = mutableStateListOf<TouchMark>()
    private val boxes = mutableMapOf<Long, Box>()
    private var touchId = 0L

    /** False when Android refuses the window. */
    fun draw(ink: SkydiveInk): Boolean {
        if (leaving || ink == SkydiveInk.Clear) clear()
        val mark = ink as? SkydiveInk.Mark ?: return true
        if (!open()) return false
        scene = scene.add(mark, display, MIN_LINE_DP * service.resources.displayMetrics.density, boxes)
        return true
    }

    /** The page has moved, so what was drawn points at the wrong place. */
    fun fadeOut() {
        if (scene.isEmpty || leaving) return
        leaving = true
        clearing = scope.launch {
            delay(LEAVE_MS.toLong())
            clear()
        }
    }

    private fun clear() {
        clearing?.cancel()
        scene = scene.cleared()
        boxes.clear()
        leaving = false
    }

    /** Hidden by alpha, so nothing draws itself in again when it comes back. */
    private fun follow(view: View) {
        scope.launch { hidden.collect { view.alpha = if (it) 0f else 1f } }
    }

    fun show(visual: InputVisual) {
        if (!open()) return
        when (visual) {
            is InputVisual.Tap -> touch(visual.at, null, visual.longPress)
            is InputVisual.Swipe -> touch(visual.start, visual.end, false)
            is InputVisual.Pinch -> {
                touch(visual.startA, visual.endA, false)
                touch(visual.startB, visual.endB, false)
            }
        }
    }

    private fun touch(from: ScreenPoint, to: ScreenPoint?, long: Boolean) {
        val mark = TouchMark(touchId++, from.x, from.y, to?.x, to?.y, long)
        touches += mark
        scope.launch {
            delay(TOUCH_MS)
            touches -= mark
        }
    }

    private fun open(): Boolean {
        if (window != null) return true
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "Skydive drawing"
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        val view = OverlayComposeView(service) {
            InkLayer(
                scene, leaving,
                taken = { bubble()?.let { Box(it.left, it.top, it.right, it.bottom) } },
                busyness = { detail()?.count(it.left, it.top, it.right, it.bottom) ?: 0 },
                onPlaced = { id, box -> boxes[id] = box },
            )
            TouchMarks(touches)
        }
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        if (!view.attach(manager, params)) return false
        window = view
        follow(view)
        return true
    }

    fun close() {
        scope.cancel()
        window?.detach(manager)
        window = null
    }

    private companion object {
        const val MIN_LINE_DP = 3f
        const val TOUCH_MS = 1_000L
    }
}
