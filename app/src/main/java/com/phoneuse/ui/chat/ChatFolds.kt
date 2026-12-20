package com.phoneuse.ui.chat

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.chat.ForgottenMemory
import com.phoneuse.chat.MemoryRef
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.pu

/**
 * The one-line headers that fold detail under an answer ("작업 12단계 ⌄", "기억 저장됨 ⌄", "앞서 말한 것 3개 ⌄"):
 * quiet grey words and a chevron, no fill. Opening unrolls the detail under the same line.
 */
@Composable
internal fun FoldHeader(label: String, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val c = pu
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = if (open) tr("Collapse", "접기") else tr("Expand", "펼치기"),
                onClick = onToggle,
            )
            .semantics { stateDescription = if (open) tr("Expanded", "펼쳐짐") else tr("Collapsed", "접힘") }
            .heightIn(min = 44.dp)
            .padding(start = 4.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.padding(end = 6.dp), fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = c.textSub)
        Icon(if (open) PuIcons.ChevronUp else PuIcons.ChevronDown, null, tint = c.textSub, modifier = Modifier.size(15.dp))
    }
}

/** What a reply changed in memory, as the header of its fold. */
internal object MemoryFoldLabel {
    /**
     * [saved] memories this reply saved, [kept] of them still there; [forgot] it removed, [restored] of them put back.
     * "기억 저장됨", "기억 3개 저장됨", "기억 취소됨", "기억 잊음", joined by " · " when a reply did both.
     */
    fun of(saved: Int, kept: Int, forgot: Int, restored: Int): String = listOfNotNull(
        when {
            saved <= 0 -> null
            kept <= 0 -> if (saved == 1) tr("Memory undone", "기억 취소됨") else tr("$saved memories undone", "기억 ${saved}개 취소됨")
            kept == 1 -> tr("Memory saved", "기억 저장됨")
            else -> tr("$kept memories saved", "기억 ${kept}개 저장됨")
        },
        when {
            forgot <= 0 -> null
            restored >= forgot -> if (forgot == 1) tr("Memory restored", "기억 되돌림") else tr("$forgot memories restored", "기억 ${forgot}개 되돌림")
            forgot - restored == 1 -> tr("Memory forgotten", "기억 잊음")
            else -> tr("${forgot - restored} memories forgotten", "기억 ${forgot - restored}개 잊음")
        },
    ).joinToString(" · ")
}

/**
 * "기억 저장됨 ⌄" above an answer that saved (or forgot) memories. Open, each memory with the way to take it back while
 * that is possible (취소 / 되돌리기), and 기억 탭에서 보기 while a saved one still exists.
 */
@Composable
internal fun MemoryFold(
    remembered: List<MemoryRef>,
    forgotten: List<ForgottenMemory>,
    memoryIds: Set<Long>?,
    memoryTexts: Set<String>?,
    onForget: (Long) -> Unit,
    onRestore: (ForgottenMemory) -> Unit,
    onOpenMemory: () -> Unit,
) {
    val c = pu
    var open by rememberSaveable { mutableStateOf(false) }
    val kept = remembered.filter { memoryIds?.contains(it.id) ?: true }
    val restored = forgotten.filter { memoryTexts?.contains(it.text) ?: false }
    Column(Modifier.fillMaxWidth().padding(end = BubbleInset).animateContentSize(spring(dampingRatio = 1f, stiffness = 400f))) {
        FoldHeader(MemoryFoldLabel.of(remembered.size, kept.size, forgotten.size, restored.size), open, { open = !open })
        if (open) {
            Column(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp)) {
                for (r in remembered) {
                    val there = r in kept
                    MemoryRow(r.text, struck = !there, action = if (there) tr("Undo", "취소") else null, done = tr("Undone", "취소됨").takeIf { !there }) { onForget(r.id) }
                }
                for (f in forgotten) {
                    val back = f in restored
                    MemoryRow(f.text, struck = !back, action = if (back) null else tr("Restore", "되돌리기"), done = tr("Restored", "되돌렸어요").takeIf { back }) { onRestore(f) }
                }
                if (kept.isNotEmpty()) {
                    Text(
                        tr("See in Memory", "기억 탭에서 보기"),
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button, onClick = onOpenMemory)
                            .heightIn(min = 44.dp)
                            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = c.text,
                    )
                }
            }
        }
    }
}

/** One memory in the fold: a small dot, the text, and its action (or what already happened to it). */
@Composable
private fun MemoryRow(text: String, struck: Boolean, action: String?, done: String?, onAction: () -> Unit) {
    val c = pu
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = 4.dp, end = 12.dp).size(5.dp).clip(CircleShape).background(c.textSub))
        Text(
            text, Modifier.weight(1f).padding(vertical = 6.dp),
            fontSize = 15.sp, lineHeight = 21.sp, color = if (struck) c.textSub else c.text2,
            textDecoration = if (struck) TextDecoration.LineThrough else null,
        )
        if (action != null) {
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text(action, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text) }
        } else if (done != null) {
            Text(done, Modifier.padding(horizontal = 12.dp), fontSize = 13.sp, color = c.textSub)
        }
    }
}

/**
 * What Skydive said before its last words, folded above the answer: "앞서 말한 것 3개 ⌄", then a quiet timeline of
 * short lines with a dot each. Long sessions scroll inside, like the steps.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpokenFold(earlier: List<String>) {
    val c = pu
    var open by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().padding(end = BubbleInset).animateContentSize(spring(dampingRatio = 1f, stiffness = 400f))) {
        FoldHeader(tr("Said ${earlier.size} thing${if (earlier.size == 1) "" else "s"} before", "앞서 말한 것 ${earlier.size}개"), open, { open = !open })
        if (open) {
            val scroll = rememberScrollState()
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 8.dp, bottom = 6.dp)
                    .heightIn(max = 260.dp)
                    .fadingEdges(scroll)
                    .verticalScroll(scroll),
            ) {
                for (line in earlier) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                                onLongClickLabel = tr("Copy", "복사"),
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    copyToClipboard(context, line)
                                },
                            )
                            .padding(vertical = 5.dp),
                    ) {
                        Box(Modifier.padding(start = 4.dp, top = 8.dp, end = 12.dp).size(5.dp).clip(CircleShape).background(c.textSub))
                        Text(line, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 21.sp, color = c.text2)
                    }
                }
            }
        }
    }
}

/** Where a Skydive session began without a typed goal: a small centred line, not a message from the user. */
@Composable
internal fun SkydiveStartLine() {
    val c = pu
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PuIcons.Scan, null, tint = c.textSub, modifier = Modifier.size(14.dp))
        Text(com.phoneuse.skydive.SkydiveStart.text(), Modifier.padding(start = 6.dp), fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = c.textSub)
    }
}

/** A quiet event line in the timeline, like [SkydiveStartLine]: something that happened, not words the user wrote. */
@Composable
internal fun EventLine(text: String) {
    val c = pu
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PuIcons.Clock, null, tint = c.textSub, modifier = Modifier.size(14.dp))
        Text(text, Modifier.padding(start = 6.dp), fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = c.textSub, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/**
 * A routine's run is stored as a user message that starts "[루틴 '<title>' · <when>]" ("[Routine '<title>' · <when>]"),
 * followed by the agent's instructions (RoutinePrompt). The user did not write it: the timeline shows one quiet line.
 */
internal object RoutineRunLine {
    private val PREFIXES = listOf("[루틴 '", "[Routine '")

    /** The routine's title when [text] is a routine run's message, else null. */
    fun title(text: String): String? {
        val prefix = PREFIXES.firstOrNull { text.startsWith(it) } ?: return null
        val head = text.substringBefore('\n')
        val end = head.indexOf("' · ", prefix.length)
        if (!head.endsWith("]") || end < prefix.length) return null
        return head.substring(prefix.length, end)
    }

    fun text(title: String): String = com.phoneuse.i18n.tr("Ran routine '$title'", "루틴 '$title' 실행")
}
