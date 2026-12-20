package com.phoneuse.skydive.bubble

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.phoneuse.ui.theme.BuddyMood
import com.phoneuse.ui.theme.BuddyTone
import com.phoneuse.ui.theme.buddyFrame
import com.phoneuse.ui.theme.drawBuddy
import com.phoneuse.ui.theme.floating
import com.phoneuse.ui.theme.pu
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * The agent in Skydive's lighter body. Its face says what it is doing; a ring follows the voice and an arc turns while
 * it works. With nothing to do it only blinks now and then, so no frames are drawn over the app underneath.
 */
@Composable
internal fun OrbFace(state: BubbleState, asking: Boolean, level: () -> Float, size: Dp, modifier: Modifier = Modifier) {
    val c = pu
    val working = state.running && state.busy
    val mood = when {
        asking -> BuddyMood.ASKING
        state.voice -> BuddyMood.LISTENING
        working -> BuddyMood.WORKING
        else -> BuddyMood.IDLE
    }
    var time by remember { mutableLongStateOf(0L) }
    var loud by remember { mutableFloatStateOf(0f) }
    var lids by remember { mutableFloatStateOf(1f) }
    if (state.voice || working) {
        LaunchedEffect(state.voice) {
            while (true) withFrameMillis {
                time = it
                // Follows the voice up at once and down slowly, so the ring does not flicker between words.
                val now = if (state.voice) level() else 0f
                loud = if (now > loud) now else loud + (now - loud) * 0.12f
            }
        }
    } else {
        LaunchedEffect(Unit) {
            loud = 0f
            while (true) {
                delay(BLINK_EVERY_MS)
                val start = withFrameMillis { it }
                do {
                    val t = (withFrameMillis { it } - start) / BLINK_MS
                    lids = if (t >= 1f) 1f else kotlin.math.abs(2f * t - 1f).coerceAtLeast(0.06f)
                } while (t < 1f)
            }
        }
    }
    Box(modifier.size(size).floating(CircleShape).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            if (state.voice) {
                val breath = 0.5f + 0.5f * sin(time / 420.0).toFloat()
                val w = (2.5f + 4.5f * loud).dp.toPx()
                drawCircle(c.accent.copy(alpha = 0.12f + 0.14f * loud))
                drawCircle(c.accent.copy(alpha = (0.55f + 0.45f * maxOf(loud, breath * 0.4f)).coerceAtMost(1f)), this.size.minDimension / 2 - w / 2, style = Stroke(w))
            } else if (working) {
                val w = 3.dp.toPx()
                val box = Size(this.size.width - w, this.size.height - w)
                drawArc(c.accentSoft, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
                drawArc(c.accent, time / 3f % 360f, 95f, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        Canvas(Modifier.size(size * 0.66f)) {
            val sway = if (working) sin(time / 300.0).toFloat() else 0f
            drawBuddy(buddyFrame(mood, lids, sway, loud), BuddyTone.SKY)
        }
    }
}

private const val BLINK_EVERY_MS = 6_500L
private const val BLINK_MS = 190f
