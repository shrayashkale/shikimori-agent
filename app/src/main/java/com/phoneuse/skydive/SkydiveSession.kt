// Ported from freefall (https://github.com/colonelpanic8/freefall, 96edb63), MIT, Copyright (c) 2026 Ivan Malison.
// See app/src/main/java/com/phoneuse/skydive/LICENSE-freefall.
package com.phoneuse.skydive

import com.phoneuse.skydive.control.PortalCommand
import com.phoneuse.skydive.control.ScreenPoint
import kotlinx.coroutines.channels.ReceiveChannel

/**
 * How the phone's screen sits in the video Skydive sees: the video is [width] x [height] for the whole session, and
 * the screen fills the part from ([left], [top]), [contentWidth] x [contentHeight]. That is all of it, until the
 * phone turns or folds: the video keeps its size (Skydive was told it when the session began) and the new screen is
 * fitted inside it with bars around ([fitting]), so the session goes on.
 */
data class SkydiveDisplay(
    val width: Int,
    val height: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val left: Int = 0,
    val top: Int = 0,
    val contentWidth: Int = width,
    val contentHeight: Int = height,
) {
    init {
        require(width > 0 && height > 0 && screenWidth > 0 && screenHeight > 0 && contentWidth > 0 && contentHeight > 0)
        require(left >= 0 && top >= 0 && left + contentWidth <= width && top + contentHeight <= height)
    }

    /** Screen pixels per video pixel. */
    val scaleX get() = screenWidth.toFloat() / contentWidth
    val scaleY get() = screenHeight.toFloat() / contentHeight

    /** Whether a video point shows the screen, not a bar. */
    fun showsScreen(x: Float, y: Float) = x >= left && x < left + contentWidth && y >= top && y < top + contentHeight

    fun screenX(x: Float) = (x - left) * scaleX

    fun screenY(y: Float) = (y - top) * scaleY

    fun videoX(x: Float) = left + x / scaleX

    fun videoY(y: Float) = top + y / scaleY

    /** This video with a screen of [screenWidth] x [screenHeight] fitted into it, centred. */
    fun fitting(screenWidth: Int, screenHeight: Int): SkydiveDisplay {
        val scale = minOf(width.toDouble() / screenWidth, height.toDouble() / screenHeight)
        val w = (screenWidth * scale).toInt().coerceIn(1, width)
        val h = (screenHeight * scale).toInt().coerceIn(1, height)
        return SkydiveDisplay(width, height, screenWidth, screenHeight, (width - w) / 2, (height - h) / 2, w, h)
    }
}

fun interface SkydiveSignaler {
    suspend fun answer(
        offer: String,
        goal: String,
        display: SkydiveDisplay,
        supportsPinch: Boolean,
    ): String
}

/** Brief visual cue rendered on the click-through overlay when Skydive performs a touch action. */
sealed interface InputVisual {
    data class Tap(
        val at: ScreenPoint,
        val longPress: Boolean = false,
    ) : InputVisual

    data class Swipe(
        val start: ScreenPoint,
        val end: ScreenPoint,
        val durationMs: Int,
    ) : InputVisual

    data class Pinch(
        val startA: ScreenPoint,
        val endA: ScreenPoint,
        val startB: ScreenPoint,
        val endB: ScreenPoint,
        val durationMs: Int,
        val zoomIn: Boolean,
    ) : InputVisual
}

/** A live Skydive screen session. */
interface SkydiveSession {
    val backend: String
    val events: ReceiveChannel<String>

    /** Whether the active control route supports local @ff pinch-to-zoom gestures. */
    val supportsPinch: Boolean get() = false

    /** When recent video frames were stamped, in [System.nanoTime] milliseconds, oldest first; empty if unknown. */
    val sentFrameMillis: List<Long> get() = emptyList()

    /** Where the screen is in the video now, once connected; it changes when the phone turns or folds. */
    val currentDisplay: SkydiveDisplay? get() = null

    /** Why the user cannot be heard, or null while the microphone is streaming. */
    val microphoneProblem: String? get() = "This session has no microphone."

    /** A locally observed problem delivering the screen or microphone to the service. */
    val streamProblem: String? get() = null

    /** Null pauses commands until the target app is visible and has supplied a frame. */
    val visibleSinceMillis: Long? get() = 0L

    /** Text can still be delivered in OpenPhoneUse when the overlay is unavailable. */
    val overlayProblem: String? get() = "OpenPhoneUse is open".takeIf { visibleSinceMillis == null }

    /** Service status labels are independent of positioned ink. */
    suspend fun showLabel(text: String?) {}

    /** Something Skydive says. [update]: its last line again, further along. */
    suspend fun showReply(text: String, update: Boolean = false) {}

    /** Something the app has to say about the session. */
    suspend fun showNotice(text: String) {}

    /** Brief local notice shown over the target app when a session stops unexpectedly. */
    suspend fun showStopReason(reason: String) {}

    /** Optional visual touch feedback on the click-through layer. */
    suspend fun showInput(visual: InputVisual) {}

    /** A pointer action needs an image captured after the previous input was delivered. */
    val frameAfterInput: Boolean get() = true

    /** Returns why nothing was drawn, or null once the mark is on screen. */
    suspend fun draw(ink: SkydiveInk): String? = "Drawing is unavailable."

    suspend fun connect(goal: String): SkydiveDisplay

    suspend fun stream()

    fun send(event: String): Boolean

    fun moveCursor(
        x: Int,
        y: Int,
    )

    /**
     * OpenPhoneUse: waits until [command] can be dispatched, or throws [SkydiveRejected] when it cannot. Whether it is
     * risky is Skydive's to judge, and Skydive asks through [confirm].
     */
    suspend fun prepare(command: PortalCommand) {}

    /** OpenPhoneUse: shows Skydive's own confirmation request; true only when the user explicitly approved. */
    suspend fun confirm(
        title: String,
        detail: String?,
    ): Boolean = false

    suspend fun perform(command: PortalCommand)

    suspend fun close()
}

open class SkydiveFailure(
    message: String,
) : Exception(message)

open class SkydiveRejected(
    val reason: String,
) : IllegalArgumentException(reason)

class SkydiveDisconnected : SkydiveFailure("Skydive disconnected before reporting a result.")
