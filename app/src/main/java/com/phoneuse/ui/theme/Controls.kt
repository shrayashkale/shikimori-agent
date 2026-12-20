package com.phoneuse.ui.theme

import androidx.compose.ui.draw.shadow
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.phoneuse.i18n.tr

/**
 * The soft lift of things that float over the page: round top buttons, the composer, the tab bar, sheets over other
 * apps. In the dark a hairline does the work a shadow cannot.
 */
@Composable
fun Modifier.floating(shape: Shape, strong: Boolean = false): Modifier =
    if (pu.dark) {
        border(1.dp, pu.line, shape)
    } else {
        dropShadow(shape, Shadow(radius = if (strong) 32.dp else 18.dp, color = Color(0xFF1A2233).copy(alpha = if (strong) 0.16f else 0.09f), offset = DpOffset(0.dp, if (strong) 10.dp else 4.dp)))
            .dropShadow(shape, Shadow(radius = 2.dp, color = Color(0xFF1A2233).copy(alpha = 0.06f), offset = DpOffset(0.dp, 1.dp)))
    }

/** Lets scrolling content dissolve into the page under a title and above the tab bar instead of being cut off. */
@Composable
fun Modifier.scrollFade(top: Dp = 10.dp, bottom: Dp = 24.dp, bg: Color = pu.bg): Modifier {
    val clear = bg.copy(alpha = 0f)
    return drawWithContent {
        drawContent()
        val t = top.toPx()
        val b = bottom.toPx()
        drawRect(Brush.verticalGradient(listOf(bg, clear), startY = 0f, endY = t), size = Size(size.width, t))
        drawRect(Brush.verticalGradient(listOf(clear, bg), startY = size.height - b, endY = size.height), topLeft = Offset(0f, size.height - b), size = Size(size.width, b))
    }
}

/** A plain round icon button with a 48dp target. */
@Composable
fun IconBtn(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = pu.text,
    iconSize: Dp = 22.dp,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(iconSize))
    }
}

/** A floating round button: the corners of every screen (back, menu, add). */
@Composable
fun RoundBtn(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, iconSize: Dp = 21.dp) {
    Box(
        modifier
            .floating(CircleShape)
            .size(48.dp)
            .clip(CircleShape)
            .background(pu.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = pu.text, modifier = Modifier.size(iconSize))
    }
}

/** The top of a screen below the chat: a round back button, the centred title, and room for one action. */
@Composable
fun ScreenBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) RoundBtn(PuIcons.Back, tr("Back", "뒤로"), onBack) else Spacer(Modifier.width(48.dp))
        Text(
            title,
            Modifier.weight(1f).padding(horizontal = 12.dp).semantics { heading() },
            fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = pu.text, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.widthIn(min = 48.dp), contentAlignment = Alignment.CenterEnd) { action?.invoke() }
    }
}

/** The large title of a tab's own screen. */
@Composable
fun TabTitle(title: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, color = pu.text)
        action?.invoke()
    }
}

/** A heading over a group of rows or cards. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = 10.dp).semantics { heading() },
        fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = pu.textSub,
    )
}

val GroupShape = RoundedCornerShape(24.dp)

/**
 * Rows that belong together on one panel, edged with a hairline so it shows on a page of the same colour in both
 * themes (its grey buttons stay visible on it, as they would not on the sunken fill).
 */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(GroupShape).background(pu.surface).border(1.dp, pu.line, GroupShape), content = content)
}

/** The hairline between two rows of a [Panel], starting where the text does. */
@Composable
fun PanelDivider(start: Dp = 20.dp) {
    Box(Modifier.fillMaxWidth().padding(start = start, end = 20.dp).height(1.dp).background(pu.lineSoft))
}

/** A small tinted square with an icon, at the start of a row or a card. */
@Composable
fun IconTile(icon: ImageVector, fg: Color, bg: Color, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.54f))
    }
}

/** The filled round send button. */
@Composable
fun SendCircle(onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val scale by animateFloatAsState(if (enabled) 1f else 0.92f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "send")
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = tr("Send", "보내기") },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size - 6.dp).scale(scale).clip(CircleShape).background(if (enabled) pu.primary else pu.segmentBg), contentAlignment = Alignment.Center) {
            Icon(PuIcons.Send, null, tint = if (enabled) pu.onPrimary else pu.textSub, modifier = Modifier.size(20.dp))
        }
    }
}

/** The filled round stop button: a white square on the danger colour, so it never reads as send. */
@Composable
fun StopCircle(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = tr("Stop", "중단") },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(pu.danger), contentAlignment = Alignment.Center) {
            Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(pu.onDanger))
        }
    }
}

/** Text and icons on the danger colour. */
val PuColors.onDanger: Color get() = if (dark) onPrimary else Color.White

/** A switch in the accent colour (black on light, white on dark), with a 48dp target. */
@Composable
fun PuSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    width: Dp = 52.dp,
    height: Dp = 32.dp,
    enabled: Boolean = true,
) {
    val knob = height - 6.dp
    val bg by animateColorAsState(if (checked) pu.accent else pu.switchOff, label = "switchBg")
    // On a white track (dark theme) the knob is dark, so the switch still reads.
    val knobColor by animateColorAsState(if (checked) pu.onAccent else Color.White, label = "switchKnobColor")
    val x by animateDpAsState(if (checked) width - knob - 3.dp else 3.dp, spring(dampingRatio = 0.7f, stiffness = 600f), label = "switchKnob")
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .size(width, height)
            .clip(CircleShape)
            .background(if (enabled) bg else bg.copy(alpha = 0.4f))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .semantics { contentDescription = label },
    ) {
        Box(
            Modifier
                .offset { IntOffset(x.roundToPx(), 3.dp.roundToPx()) }
                .size(knob)
                .clip(CircleShape)
                .background(knobColor),
        )
    }
}

/** A radio mark: an empty ring, or a filled disc with a tick. */
@Composable
fun PuRadio(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) pu.accent else Color.Transparent)
            .then(if (selected) Modifier else Modifier.border(2.dp, pu.radioOff, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(PuIcons.Check, null, tint = pu.onAccent, modifier = Modifier.size(15.dp))
    }
}

/** A pill-shaped choice of a few options. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(26.dp))
            .background(pu.segmentBg)
            .selectableGroup()
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for ((value, label) in options) {
            val on = value == selected
            val bg by animateColorAsState(if (on) pu.segmentOn else pu.segmentOn.copy(alpha = 0f), label = "segment")
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(bg)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(value) })
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (on) pu.text else pu.textSub,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** PRIMARY does the thing, OUTLINE is the quiet other choice, DANGER removes something. */
enum class ButtonKind { PRIMARY, OUTLINE, DANGER }

/** The app's button: a full pill, at least 48dp tall, which gives a little when pressed. */
@Composable
fun PuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    height: Dp = 52.dp,
    enabled: Boolean = true,
    loading: Boolean = false,
    fontSize: Int = 16,
    maxLines: Int = 2,
    icon: ImageVector? = null,
) {
    val shape = RoundedCornerShape(28.dp)
    val (bg, fg) = when (kind) {
        ButtonKind.PRIMARY -> pu.primary to pu.onPrimary
        ButtonKind.OUTLINE -> pu.segmentBg to pu.text
        ButtonKind.DANGER -> pu.danger to pu.onDanger
    }
    // Disabled is a quiet grey pill with grey text: clearly off, never a muddy half-black.
    val fill = if (enabled || loading) bg else pu.segmentBg
    val ink = if (enabled || loading) fg else pu.textSub
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = 700f), label = "press")
    Box(
        modifier
            .scale(scale)
            .heightIn(min = maxOf(height, 48.dp))
            .clip(shape)
            .background(fill)
            .clickable(source, LocalIndication.current, enabled = enabled && !loading, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = ink, strokeWidth = 2.dp)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, tint = ink, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(text, fontSize = fontSize.sp, lineHeight = (fontSize + 5).sp, fontWeight = FontWeight.SemiBold, color = ink, textAlign = TextAlign.Center, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Two buttons side by side. */
@Composable
fun ButtonPair(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** A tab of the bottom bar: its outline icon, and the filled one while it is open. */
data class PuTab<T>(val value: T, val label: String, val icon: ImageVector, val filled: ImageVector, val badge: Boolean = false)

/**
 * The bottom tabs: a floating pill of icons. The open one is a dark pill with its name beside the icon, and it widens
 * smoothly as it opens; the others are icons only, their names read aloud.
 */
@Composable
fun <T> TabBar(tabs: List<PuTab<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .shadow(14.dp, CircleShape, ambientColor = Color(0x221D1834), spotColor = Color(0x221D1834))
                .clip(CircleShape)
                .background(pu.surface)
                .border(1.dp, pu.lineSoft, CircleShape)
                .selectableGroup()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (tab in tabs) {
                val on = tab.value == selected
                val fill by animateColorAsState(if (on) pu.primary else Color.Transparent, label = "tabFill")
                val tint by animateColorAsState(if (on) pu.onPrimary else pu.text, label = "tab")
                // The open tab takes more of the row, so its name fits beside the icon.
                val share by animateFloatAsState(if (on) 1.9f else 1f, spring(stiffness = 500f), label = "tabShare")
                Box(
                    Modifier
                        .weight(share)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(fill)
                        .selectable(selected = on, role = Role.Tab) { onSelect(tab.value) }
                        .semantics { contentDescription = tab.label },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(Modifier.animateContentSize(spring(stiffness = 500f)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(if (on) tab.filled else tab.icon, null, tint = tint, modifier = Modifier.size(22.dp))
                            if (tab.badge) Box(Modifier.size(8.dp).clip(CircleShape).background(pu.accent))
                        }
                        if (on) Text(
                            tab.label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                            overflow = TextOverflow.Clip, modifier = Modifier.padding(start = 7.dp).clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
    }
}

/** A question over the page: a title, what it means, and two full buttons. */
@Composable
fun PuDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismiss: String? = tr("Cancel", "취소"),
    danger: Boolean = false,
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(pu.surface)
                .padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 20.dp),
        ) {
            Text(title, Modifier.semantics { heading() }.padding(horizontal = 2.dp), fontSize = 20.sp, lineHeight = 27.sp, letterSpacing = (-0.3).sp, fontWeight = FontWeight.Bold, color = pu.text)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 2.dp), content = content)
            Spacer(Modifier.height(22.dp))
            ButtonPair {
                if (dismiss != null) PuButton(dismiss, onDismiss, Modifier.weight(1f), ButtonKind.OUTLINE)
                PuButton(confirm, onConfirm, Modifier.weight(1f), if (danger) ButtonKind.DANGER else ButtonKind.PRIMARY, enabled = confirmEnabled)
            }
        }
    }
}

/** The body text of a [PuDialog] or a sheet. */
@Composable
fun BodyText(text: String, modifier: Modifier = Modifier, color: Color = pu.text2) {
    Text(text, modifier, fontSize = 15.5.sp, lineHeight = 23.sp, color = color)
}

/** A quiet text button. */
@Composable
fun LinkText(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 48.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = pu.accentText) }
}

/** The grip at the top of a bottom sheet. */
@Composable
fun SheetGrip() {
    Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(40.dp, 5.dp).clip(CircleShape).background(pu.inputBorder))
}

val SheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
