package com.phoneuse.overlay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.i18n.tr
import com.phoneuse.ui.chat.CardHeader
import com.phoneuse.ui.chat.ConfirmDetails
import com.phoneuse.ui.chat.OptionButtons
import com.phoneuse.ui.chat.StopPill
import com.phoneuse.ui.chat.confirmCopy
import com.phoneuse.ui.chat.look
import com.phoneuse.ui.theme.Buddy
import com.phoneuse.ui.theme.BuddyMood
import com.phoneuse.ui.theme.ButtonKind
import com.phoneuse.ui.theme.ButtonPair
import com.phoneuse.ui.theme.IconBtn
import com.phoneuse.ui.theme.PuButton
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.SendCircle
import com.phoneuse.ui.theme.floating
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.delay

/** The light around the screen while the agent works: the same in light and dark, over any app. */
private val GlowColors = listOf(
    Color(0xFF3D5CFF), Color(0xFF6FB4FF), Color(0xFFFFB38A), Color(0xFF8B6BFF), Color(0xFF3D5CFF),
)
private val GlowSoft = Color(0xFF5B78FF)

private const val GLOW_STEPS = 24
private const val CORNER_DP = 40f
private const val EDGE_DP = 4f
private const val GLOW_DP = 34f

@Composable
fun BorderGlow(phase: AgentPhase) {
    val pulsing = phase == AgentPhase.THINKING
    // The animation exists only while THINKING; its value is read in the graphics layer (no recomposition).
    val animated: State<Float>? = if (pulsing) {
        rememberInfiniteTransition(label = "border").animateFloat(
            initialValue = 0.55f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
            label = "borderAlpha",
        )
    } else {
        null
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = animated?.value ?: 0.85f }
            .drawBehind { drawInnerGlow() },
    )
}

private fun DrawScope.drawInnerGlow() {
    val edge = EDGE_DP.dp.toPx()
    val glow = GLOW_DP.dp.toPx()
    val corner = CORNER_DP.dp.toPx()
    // Fading rings first (outermost = strongest), then the crisp edge on top.
    val stepPx = glow / GLOW_STEPS
    for (i in 0 until GLOW_STEPS) {
        val inset = edge + i * stepPx + stepPx / 2
        val falloff = 1f - i / GLOW_STEPS.toFloat()
        drawRoundRect(
            color = GlowSoft.copy(alpha = 0.34f * falloff * falloff),
            topLeft = Offset(inset, inset),
            size = Size(size.width - 2 * inset, size.height - 2 * inset),
            cornerRadius = CornerRadius((corner - inset).coerceAtLeast(0f)),
            style = Stroke(stepPx + 0.5f),
        )
    }
    drawRoundRect(
        brush = Brush.linearGradient(GlowColors, Offset.Zero, Offset(size.width, size.height)),
        topLeft = Offset(edge / 2, edge / 2),
        size = Size(size.width - edge, size.height - edge),
        cornerRadius = CornerRadius(corner),
        style = Stroke(edge),
    )
}

/**
 * The docked panel at the bottom of the screen while the agent works (OverlayRunning board): status and
 * a stop chip, the last three log lines, and an input to steer. A question card takes the panel's place
 * (OverlayConfirm board), with the input and stop below it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DockContent(
    state: AgentUiState,
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    focusClears: Int,
    onStop: () -> Unit,
    onSubmit: (DockCard?) -> Boolean,
    onCardResult: (id: Long, result: String) -> Unit,
    onInputFocus: (Boolean) -> Unit,
    onVoice: () -> Unit = {},
    onMoveHandoff: () -> Unit = {},
    handoffSize: IntSize? = null,
    collapsed: Boolean = false,
    onCollapse: (Boolean) -> Unit = {},
    atTop: Boolean = false,
    onMovePanel: () -> Unit = {},
) {
    val card = state.card
    if (card is DockCard.HandOff) {
        HandoffBar(
            card = card,
            availableSize = handoffSize,
            onMove = onMoveHandoff,
            onDone = { onCardResult(card.id, OverlayUserGate.HAND_OFF_DONE) },
            onStop = onStop,
        )
        return
    }

    var wantKeyboard by remember { mutableStateOf(false) }
    var sendRefused by remember(draft.text) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(wantKeyboard) {
        if (wantKeyboard) {
            delay(120) // the window must become focusable before the IME can attach
            keyboard?.show()
            wantKeyboard = false
        }
    }

    // The overlay asks for this before gestures and system keys so they reach the app, not the dock.
    LaunchedEffect(focusClears) {
        if (focusClears > 0) focusManager.clearFocus()
    }

    // Back or IME dismissal leaves the text field focused; drop focus so the dock gives the window focus back.
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeWasVisible && !imeVisible) focusManager.clearFocus()
        imeWasVisible = imeVisible
    }

    // Text typed while a question card is open answers that card (with its id); otherwise it steers.
    fun send() {
        if (draft.text.isBlank()) return
        if (!onSubmit(state.card)) {
            sendRefused = true
            return
        }
        sendRefused = false
        focusManager.clearFocus()
    }

    if (compactDock(collapsed, card, sendRefused)) {
        CompactDock(state, onExpand = { onCollapse(false) }, onStop = onStop)
        return
    }

    val c = pu
    val shape = RoundedCornerShape(32.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 10.dp, end = 10.dp, bottom = 12.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .floating(shape, strong = true)
                .clip(shape)
                .background(c.surface)
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (card == null) 10.dp else 14.dp),
        ) {
            val input: @Composable (String, Boolean) -> Unit = { placeholder, stopInPill ->
                InputPill(
                    draft = draft,
                    onText = onDraftChange,
                    placeholder = placeholder,
                    stopInPill = stopInPill,
                    onSend = { send() },
                    onStop = onStop,
                    onVoice = onVoice,
                    onFocus = { focused ->
                        onInputFocus(focused)
                        if (focused) wantKeyboard = true
                    },
                )
            }
            if (card == null) {
                StatusHeader(state, onStop, onCollapse = { onCollapse(true) })
                LogLines(state)
                input(tr("Add instruction…", "지시 추가…"), false)
                Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(PuIcons.Lock, null, tint = c.textSub, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tr("Screen touch is locked while I work", "작업 중에는 화면 터치가 잠겨요"),
                        Modifier.weight(1f),
                        fontSize = 13.sp, lineHeight = 18.sp, color = c.textSub,
                    )
                    MovePanel(atTop, onMovePanel)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Buddy(40.dp, mood = BuddyMood.ASKING)
                    Text(
                        phaseLabel(AgentPhase.WAITING_USER),
                        Modifier.weight(1f).padding(start = 12.dp),
                        fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = c.textSub,
                    )
                    MovePanel(atTop, onMovePanel)
                }
                CardBody(card) { result -> onCardResult(card.id, result) }
                input(if (card is DockCard.Ask) tr("You can type another answer", "다른 답을 써도 돼요") else tr("Tell me if you want it different", "다르게 하려면 말해 주세요"), true)
            }
            if (sendRefused) {
                Text(
                    tr("Still here. Send again when the task finishes", "입력창에 남아 있어요. 작업이 끝나면 다시 보내 주세요"),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    fontSize = 13.sp, color = c.textSub,
                )
            }
        }
    }
}

/** Sends the panel to the other end of the screen, off what it covers. */
@Composable
private fun MovePanel(atTop: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconBtn(
        PuIcons.SwapVertical,
        if (atTop) tr("↓ Move panel down", "↓ 패널 아래로") else tr("↑ Move panel up", "↑ 패널 위로"),
        onClick, modifier, tint = pu.textSub, iconSize = 20.dp,
    )
}

private fun phaseMood(phase: AgentPhase): BuddyMood = when (phase) {
    AgentPhase.THINKING -> BuddyMood.THINKING
    AgentPhase.ACTING -> BuddyMood.WORKING
    AgentPhase.WAITING_USER -> BuddyMood.ASKING
    AgentPhase.IDLE -> BuddyMood.HAPPY
}

private fun phaseLabel(phase: AgentPhase): String = when (phase) {
    AgentPhase.THINKING -> tr("Thinking", "생각 중")
    AgentPhase.ACTING -> tr("Operating the phone", "폰 조작 중")
    AgentPhase.WAITING_USER -> tr("Waiting for your answer", "답을 기다리는 중")
    AgentPhase.IDLE -> tr("Wrapping up", "정리 중")
}

/**
 * The folded dock (#18): one small pill with the status, the current step and Stop, so the app underneath stays visible, in landscape
 * above all. Tapping the line opens the full panel again.
 */
@Composable
private fun CompactDock(state: AgentUiState, onExpand: () -> Unit, onStop: () -> Unit) {
    val c = pu
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(bottom = 12.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            Modifier
                .widthIn(max = 420.dp)
                .floating(shape, strong = true)
                .clip(shape)
                .background(c.surface)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(role = Role.Button, onClickLabel = tr("Show the panel", "패널 펼치기"), onClick = onExpand)
                    .heightIn(min = 48.dp)
                    .padding(start = 4.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Buddy(40.dp, mood = phaseMood(state.phase))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(phaseLabel(state.phase), fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    state.lines.lastOrNull()?.let { Text(plainLine(it), fontSize = 13.sp, lineHeight = 17.sp, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Spacer(Modifier.width(6.dp))
                Icon(PuIcons.ChevronUp, null, tint = c.textSub, modifier = Modifier.size(18.dp))
            }
            StopPill(onStop)
        }
    }
}

@Composable
private fun StatusHeader(state: AgentUiState, onStop: () -> Unit, onCollapse: () -> Unit) {
    val c = pu
    Row(verticalAlignment = Alignment.CenterVertically) {
        Buddy(46.dp, mood = phaseMood(state.phase))
        Spacer(Modifier.width(12.dp))
        Text(
            phaseLabel(state.phase),
            Modifier.weight(1f),
            fontSize = 18.sp,
            lineHeight = 24.sp,
            letterSpacing = (-0.3).sp,
            fontWeight = FontWeight.Bold,
            color = c.text,
        )
        IconBtn(PuIcons.ChevronDown, tr("Fold the panel", "패널 접기"), onCollapse, tint = c.textSub, iconSize = 20.dp)
        StopPill(onStop)
    }
}

/** A progress line as plain text: the model's final reply comes with Markdown bold marks. */
private fun plainLine(line: String) = line.replace("**", "")

@Composable
private fun LogLines(state: AgentUiState) {
    val c = pu
    val lines = state.lines.takeLast(3)
    if (lines.isEmpty()) return
    // The last steps on one line of beads: the newest one is filled.
    Column(Modifier.padding(start = 18.dp, end = 4.dp)) {
        lines.forEachIndexed { i, line ->
            val now = i == lines.lastIndex
            Row(
                Modifier
                    .height(IntrinsicSize.Min)
                    .heightIn(min = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(Modifier.width(10.dp).fillMaxHeight()) {
                    val x = size.width / 2
                    val y = size.height / 2
                    if (i > 0) drawLine(c.line, Offset(x, 0f), Offset(x, y), 2.dp.toPx())
                    if (!now) drawLine(c.line, Offset(x, y), Offset(x, size.height), 2.dp.toPx())
                    drawCircle(if (now) c.accent else c.radioOff, if (now) 5.dp.toPx() else 3.5.dp.toPx(), Offset(x, y))
                }
                Text(
                    plainLine(line),
                    Modifier.padding(start = 17.dp),
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    color = if (now) c.text else c.textSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun InputPill(
    draft: TextFieldValue,
    onText: (TextFieldValue) -> Unit,
    placeholder: String,
    stopInPill: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onFocus: (Boolean) -> Unit,
    onVoice: () -> Unit,
) {
    val c = pu
    val text = draft.text
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(c.sunken)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp, top = 9.dp, bottom = 9.dp)) {
            if (text.isEmpty()) Text(placeholder, fontSize = 16.sp, color = c.textSub, maxLines = 1)
            BasicTextField(
                value = draft,
                onValueChange = onText,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocus(it.isFocused) }
                    .semantics { contentDescription = placeholder },
                singleLine = true,
                textStyle = TextStyle(fontFamily = PuSans, fontSize = 16.sp, color = c.text),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
            )
        }
        IconBtn(PuIcons.Mic, tr("Voice input", "음성 입력"), onClick = onVoice, tint = c.textSub, modifier = Modifier.size(48.dp))
        if (stopInPill && text.isBlank()) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(c.dangerSoft)
                    .clickable(role = Role.Button, onClick = onStop)
                    .semantics { contentDescription = tr("Stop", "중단") },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(13.dp).clip(RoundedCornerShape(3.dp)).background(c.danger))
            }
        } else {
            SendCircle(onSend, enabled = text.isNotBlank())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.CardBody(card: DockCard, onResult: (String) -> Unit) {
    val c = pu
    when (card) {
        is DockCard.Confirm -> {
            val look = card.category.look(c)
            val copy = confirmCopy(card.category, card.summary)
            CardHeader(look.icon, look.fg, look.soft, copy.kicker, copy.question)
            ConfirmDetails(copy)
            copy.note?.let { Text(it, Modifier.padding(horizontal = 4.dp), fontSize = 14.sp, lineHeight = 20.sp, color = c.textSub) }
            ButtonPair {
                PuButton(tr("Deny", "거부"), { onResult(OverlayUserGate.CONFIRM_NO) }, Modifier.weight(1f), ButtonKind.OUTLINE)
                PuButton(
                    copy.allowLabel,
                    { onResult(OverlayUserGate.CONFIRM_YES) },
                    Modifier.weight(1f),
                    if (look.danger) ButtonKind.DANGER else ButtonKind.PRIMARY,
                )
            }
        }
        is DockCard.Ask -> {
            Text(
                card.question,
                Modifier.semantics { heading() }.padding(horizontal = 4.dp),
                fontSize = 21.sp, lineHeight = 29.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold, color = c.text,
            )
            OptionButtons(card.options, onResult)
        }
        is DockCard.HandOff -> Unit // Uses the compact handoff bar in place of the dock.
    }
}
