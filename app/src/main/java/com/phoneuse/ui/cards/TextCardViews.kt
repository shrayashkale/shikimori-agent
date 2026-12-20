package com.phoneuse.ui.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.cards.CardAction
import com.phoneuse.cards.CardActions
import com.phoneuse.cards.DigestCard
import com.phoneuse.cards.DigestGroup
import com.phoneuse.cards.DraftCard
import com.phoneuse.cards.ResultsCard
import com.phoneuse.cards.SourceLink
import com.phoneuse.cards.StatCard
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.IconTile
import com.phoneuse.ui.theme.MonoStyle
import com.phoneuse.ui.theme.PanelDivider
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.pu
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The sheet omits these links, so each one needs a label and a target the card can open. */
internal fun ResultsCard.footerSources(): List<SourceLink> = sources.mapNotNull { source ->
    val raw = source.url
    if (!raw.startsWith("https://", ignoreCase = true) && !raw.startsWith("http://", ignoreCase = true)) return@mapNotNull null
    val url = raw.toHttpUrlOrNull() ?: return@mapNotNull null
    SourceLink(source.title.ifBlank { url.host }, url.toString())
}

/** Board "Search": result rows that open their link, then the sources. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultsCardView(card: ResultsCard, onAction: (CardAction) -> Unit, modifier: Modifier = Modifier) {
    val c = pu
    CardBox(modifier, padding = PaddingValues(top = 16.dp, bottom = 8.dp), label = card.title) {
        Text(
            card.title,
            Modifier.padding(start = 18.dp, end = 18.dp, bottom = 6.dp),
            fontSize = 18.sp,
            lineHeight = 24.sp,
            letterSpacing = (-0.3).sp,
            fontWeight = FontWeight.Bold,
            color = c.text,
        )
        card.items.forEachIndexed { i, item ->
            if (i > 0) PanelDivider(18.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onAction(CardActions.openResult(i, item)) }
                    .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(item.title, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    item.subtitle?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 14.5.sp, lineHeight = 20.sp, color = c.textSub) }
                    item.meta?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = c.accentText) }
                }
                Icon(PuIcons.ChevronRight, null, tint = c.radioOff, modifier = Modifier.size(20.dp))
            }
        }
        val sources = remember(card.sources) { card.footerSources() }
        if (sources.isNotEmpty()) {
            PanelDivider(18.dp)
            FlowRow(
                Modifier.padding(start = 18.dp, end = 10.dp, top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Sources", "출처"), Modifier.padding(end = 6.dp), fontSize = 14.sp, color = c.textSub)
                for (s in sources) {
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(role = Role.Button) { onAction(CardAction.OpenUrl(s.url)) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(s.title, fontSize = 14.sp, color = c.accentText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private val TONES get() = listOf(tr("Softer", "더 부드럽게"), tr("Shorter", "더 짧게"), tr("More formal", "격식 있게"), tr("In Korean", "영어로"))

/** Board "ChatWriting": the draft, tone chips, then copy / edit / send. */
@Composable
fun DraftCardView(card: DraftCard, onAction: (CardAction) -> Unit, modifier: Modifier = Modifier) {
    val c = pu
    val channel = when (card.channel) {
        "email" -> tr("Email", "메일")
        "note" -> tr("Note", "메모")
        else -> tr("Text", "문자")
    }
    CardBox(modifier, label = tr("$channel draft", "$channel 초안")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconTile(if (card.channel == "note") PuIcons.File else PuIcons.Plane, c.accentText, c.accentSoft, size = 34.dp)
                Text(
                    listOfNotNull(channel, card.to?.takeIf { it.isNotBlank() }).joinToString(" · "),
                    Modifier.weight(1f).padding(start = 10.dp),
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.text,
                )
                Text(tr("${card.body.codePointCount(0, card.body.length)} chars", "${card.body.codePointCount(0, card.body.length)}자"), fontSize = 13.5.sp, color = c.textSub)
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.sunken).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                card.subject?.takeIf { it.isNotBlank() }?.let {
                    Text(it, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, color = c.text)
                }
                Text(card.body, fontSize = 16.sp, lineHeight = 25.sp, color = c.text)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (tone in TONES) Pill(tone, false, { onAction(CardActions.draftTone(tone)) })
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CardButton(
                    when (card.channel) {
                        "email" -> tr("Send as email", "메일로 보내기")
                        "note" -> tr("Save as note", "메모로 저장")
                        else -> tr("Send as text", "문자로 보내기")
                    },
                    { onAction(CardActions.sendDraft(card)) },
                    Modifier.fillMaxWidth(),
                    primary = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardButton(tr("Edit", "고치기"), { onAction(CardActions.editDraft()) }, Modifier.weight(1f))
                    CardButton(tr("Copy", "복사"), { onAction(CardAction.CopyText(card.body)) }, Modifier.weight(1f))
                }
            }
            if (card.channel != "note") {
                Text(
                    tr("I'll ask once more before sending.", "보내기 전에 한 번 더 확인을 받아요."),
                    Modifier.fillMaxWidth(), fontSize = 14.sp, lineHeight = 20.sp, color = c.textSub, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Board "Digest": one box per group; muted groups sit back on the ground colour. */
@Composable
fun DigestCardView(card: DigestCard, onAction: (CardAction) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (group in card.groups) DigestGroupBox(group, onAction)
    }
}

@Composable
private fun DigestGroupBox(group: DigestGroup, onAction: (CardAction) -> Unit) {
    val c = pu
    val muted = group.tone == "muted"
    val (fg, bg) = when (group.tone) {
        "urgent" -> c.danger to c.dangerSoft
        "money" -> c.money to c.moneySoft
        "muted" -> c.textSub to c.bubble
        else -> c.accentText to c.accentSoft
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(if (muted) c.surface.copy(alpha = 0.55f) else c.surface)
            .padding(top = 16.dp, bottom = 8.dp)
            .semantics { contentDescription = group.label },
    ) {
        Row(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(group.label, Modifier.weight(1f, fill = false), fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.3).sp, fontWeight = FontWeight.Bold, color = if (muted) c.textSub else c.text)
            Text(
                "${group.items.size}",
                Modifier.padding(start = 8.dp).clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 9.dp, vertical = 2.dp),
                style = MonoStyle, fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = fg,
            )
        }
        group.items.forEachIndexed { index, item ->
            if (index > 0) PanelDivider(18.dp)
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (item.who != null || item.at != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item.who?.let { Text(it, Modifier.weight(1f, fill = false), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            item.at?.let { Text(it, style = MonoStyle, fontSize = 13.5.sp, color = c.textSub) }
                        }
                    }
                    Text(
                        item.text,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        color = if (item.who == null) c.text else c.textSub,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                item.action?.takeIf { it.isNotBlank() }?.let { label ->
                    CardButton(label, { onAction(CardActions.digestItem(group, index, item)) })
                }
            }
        }
    }
}

/** Board "Parcel" (spending): a big figure, the change, and bars with the largest one dark. */
@Composable
fun StatCardView(card: StatCard, modifier: Modifier = Modifier) {
    val c = pu
    CardBox(modifier, label = card.label) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(card.label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.textSub)
                Text(card.value, style = MonoStyle, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp, color = c.text)
            }
            card.delta?.takeIf { it.isNotBlank() }?.let {
                Text(it, Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(c.accentSoft).padding(horizontal = 10.dp, vertical = 4.dp), style = MonoStyle, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = c.accentText, textAlign = TextAlign.End)
            }
        }
        if (card.bars.isNotEmpty()) {
            val max = card.bars.maxOf { it.value }.takeIf { it > 0 } ?: 1.0
            val top = card.bars.indexOfFirst { it.value == card.bars.maxOf { b -> b.value } }
            val dark = c.accent
            val light = c.bubble
            Canvas(
                Modifier
                    .padding(top = 18.dp)
                    .fillMaxWidth()
                    .height(112.dp)
                    .semantics { contentDescription = card.bars.joinToString(", ") { "${it.label} ${it.value}" } },
            ) {
                val n = card.bars.size
                val slot = size.width / n
                val barW = minOf(slot * 0.72f, 44.dp.toPx())
                val base = size.height
                val maxH = base
                card.bars.forEachIndexed { i, b ->
                    val h = (b.value / max).toFloat() * maxH
                    drawRoundRect(
                        if (i == top) dark else light,
                        topLeft = Offset(i * slot + (slot - barW) / 2, base - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(minOf(10.dp.toPx(), barW / 2, h / 2)),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                card.bars.forEachIndexed { i, b ->
                    Text(
                        b.label,
                        Modifier.weight(1f),
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                        fontWeight = if (i == top) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (i == top) c.text else c.textSub,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
