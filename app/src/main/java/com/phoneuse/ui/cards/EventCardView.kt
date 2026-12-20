package com.phoneuse.ui.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.cards.CardAction
import com.phoneuse.cards.CardActions
import com.phoneuse.cards.EventCard
import com.phoneuse.cards.parseIso
import com.phoneuse.i18n.Lang
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.MonoStyle
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.pu
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Board "Calendar": the event preview, any overlap, then 고치기 / 그대로 저장. */
@Composable
fun EventCardView(card: EventCard, onAction: (CardAction) -> Unit, modifier: Modifier = Modifier) {
    val c = pu
    val start = parseIso(card.start)
    val end = parseIso(card.end)
    CardBox(modifier, label = tr("Event preview", "일정 미리보기")) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (start != null) {
                val locale = if (Lang.korean) Locale.KOREAN else Locale.ENGLISH
                Column(
                    Modifier
                        .width(64.dp)
                        .fillMaxHeight()
                        .heightIn(min = 72.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.accentSoft)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val month = if (Lang.korean) "${start.monthValue}월" else start.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                    Text(month, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
                    Text("${start.dayOfMonth}", style = MonoStyle, fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Text(start.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), fontSize = 13.sp, lineHeight = 17.sp, color = c.textSub)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                Text(card.title, fontSize = 20.sp, lineHeight = 27.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold, color = c.text)
                Text(timeRange(start, end, card), style = MonoStyle, fontSize = 16.sp, lineHeight = 22.sp, color = c.text)
                card.location?.takeIf { it.isNotBlank() }?.let {
                    Text(it, fontSize = 15.sp, lineHeight = 21.sp, color = c.textSub, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        card.reminderMin?.let { min ->
            val at = start?.minusMinutes(min.toLong())?.let { " · %02d:%02d".format(it.hour, it.minute) }.orEmpty()
            FieldRow(tr("Reminder", "알림"), if (min == 0) tr("At start$at", "시작할 때$at") else tr("$min min before$at", "${min}분 전$at"))
        }
        if (card.conflicts.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            ConflictBox(card, start, end, onAction)
        }
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardButton(tr("Edit", "고치기"), { onAction(CardActions.editEvent()) }, Modifier.weight(1f))
            CardButton(tr("Save as is", "그대로 저장"), { onAction(CardActions.saveEvent()) }, Modifier.weight(2f), primary = true)
        }
    }
}

private fun hm(t: LocalDateTime) = "%02d:%02d".format(t.hour, t.minute)

private fun timeRange(start: LocalDateTime?, end: LocalDateTime?, card: EventCard): String {
    if (start == null || end == null) return "${card.start} – ${card.end}"
    val allDay = start.toLocalTime().toSecondOfDay() == 0 && end.toLocalTime().toSecondOfDay() == 0 && !card.start.contains('T')
    if (allDay) return tr("All day", "하루 종일")
    return if (start.toLocalDate() == end.toLocalDate()) {
        "${hm(start)} – ${hm(end)}"
    } else {
        "${hm(start)} – ${end.monthValue}/${end.dayOfMonth} ${hm(end)}"
    }
}

@Composable
private fun FieldRow(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(PuIcons.Bell, null, tint = pu.textSub, modifier = Modifier.size(20.dp))
        Text(key, Modifier.weight(1f).padding(start = 10.dp), fontSize = 15.sp, lineHeight = 21.sp, color = pu.textSub)
        Text(value, style = MonoStyle, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, color = pu.text)
    }
}

/** The warm overlap box with a small hour timeline (event on the right, the clash on the left). */
@Composable
private fun ConflictBox(card: EventCard, start: LocalDateTime?, end: LocalDateTime?, onAction: (CardAction) -> Unit) {
    val c = pu
    val shape = RoundedCornerShape(20.dp)
    val first = card.conflicts.first()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.memorySoft)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (card.conflicts.size == 1) tr("You have “${first.title}” at the same time", "같은 시간에 ‘${first.title}’ 일정이 있어요") else tr("You have ${card.conflicts.size} events at the same time", "같은 시간에 일정 ${card.conflicts.size}개가 있어요"),
            fontSize = 15.5.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.memory,
        )
        val cs = parseIso(first.start)
        val ce = parseIso(first.end)
        if (start != null && end != null && cs != null && ce != null && start.toLocalDate() == cs.toLocalDate()) {
            Timeline(start, end, card.title, cs, ce, first.title)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardButton(tr("Decline", "불참 알리기"), { onAction(CardActions.notifyConflict(0)) })
            CardButton(tr("Find free time", "비는 시간 찾기"), { onAction(CardActions.findFreeTime()) })
        }
    }
}

@Composable
private fun Timeline(start: LocalDateTime, end: LocalDateTime, title: String, cs: LocalDateTime, ce: LocalDateTime, conflict: String) {
    val c = pu
    val from = minOf(start, cs).truncatedTo(ChronoUnit.HOURS)
    val last = maxOf(end, ce)
    val hours = (ChronoUnit.MINUTES.between(from, last) / 60.0).let { kotlin.math.ceil(it).toInt() }.coerceIn(1, 6)
    val hourDp = 34.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    fun y(t: LocalDateTime) = hourDp * (ChronoUnit.MINUTES.between(from, t).toFloat() / 60f).coerceIn(0f, hours.toFloat())
    Row(Modifier.fillMaxWidth().height(hourDp * hours)) {
        Column(Modifier.width(46.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f))) {
            repeat(hours) { h ->
                Text(
                    "%02d:00".format((from.hour + h) % 24),
                    Modifier.height(hourDp),
                    style = MonoStyle,
                    fontSize = 12.5.sp,
                    color = c.textSub,
                )
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp)) {
            repeat(hours) { h -> Box(Modifier.offset(y = hourDp * h).fillMaxWidth().height(1.dp).background(c.memory.copy(alpha = 0.16f))) }
            Block(conflict, y(cs), y(ce), Modifier.width(maxWidth * 0.58f), c.surface, c.text2)
            Block(title, y(start), y(end), Modifier.align(Alignment.TopEnd).width(maxWidth * 0.40f), c.accent, c.onAccent)
        }
    }
}

@Composable
private fun Block(text: String, top: androidx.compose.ui.unit.Dp, bottom: androidx.compose.ui.unit.Dp, modifier: Modifier, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        modifier
            .offset(y = top)
            .height((bottom - top).coerceAtLeast(24.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        color = fg,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
