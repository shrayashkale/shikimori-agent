package com.phoneuse.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.chat.Conversation
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.BodyText
import com.phoneuse.ui.theme.Buddy
import com.phoneuse.ui.theme.MonoStyle
import com.phoneuse.ui.theme.PuDialog
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.pu
import com.phoneuse.ui.theme.scrollFade
import java.time.ZoneId

/**
 * The conversations, grouped by day, with a button for a new one. Long-press a conversation to delete it. Where there
 * are no tabs (wide screens), routines and settings are at the bottom.
 */
@Composable
fun DrawerContent(
    conversations: List<Conversation>,
    current: Long?,
    accountLine: String,
    onNewChat: () -> Unit,
    onSelect: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** The board's "루틴 n" tool button; [routinesOn] is how many are switched on. */
    onRoutines: (() -> Unit)? = null,
    routinesOn: Int = 0,
) {
    val c = pu
    var confirmDelete by remember { mutableStateOf<Conversation?>(null) }
    val now = remember(conversations) { System.currentTimeMillis() }
    val zone = remember { ZoneId.systemDefault() }
    val groups = remember(conversations, now) { groupConversations(conversations, now, zone) }

    Column(modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.systemBars).imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr("Chats", "대화"), Modifier.weight(1f).semantics { heading() }, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, color = c.text)
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(c.primary)
                    .clickable(role = Role.Button, onClick = onNewChat)
                    .semantics { contentDescription = tr("New topic", "새 주제") },
                contentAlignment = Alignment.Center,
            ) { Icon(PuIcons.Compose, null, tint = c.onPrimary, modifier = Modifier.size(21.dp)) }
        }

        if (groups.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Buddy(72.dp)
                Spacer(Modifier.height(18.dp))
                Text(tr("No chats yet", "아직 대화가 없어요"), fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Spacer(Modifier.height(6.dp))
                Text(tr("Chats pile up here once you ask for something.", "할 일을 말하면 여기에 쌓여요."), fontSize = 14.5.sp, lineHeight = 21.sp, color = c.textSub, textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth().scrollFade(bg = pu.surface), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 16.dp)) {
                for ((label, list) in groups) {
                    item(key = "sec-$label") {
                        Text(
                            label,
                            Modifier.semantics { heading() }.padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 6.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textSub,
                        )
                    }
                    items(list, key = { it.id }) { conv ->
                        ConversationRow(
                            conv,
                            selected = conv.id == current,
                            time = conversationTime(conv.updatedAt, now, zone),
                            onClick = { onSelect(conv.id) },
                            onLongClick = { confirmDelete = conv },
                        )
                    }
                }
            }
        }

        if (onRoutines != null || onSettings != null) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
                if (onRoutines != null) {
                    PlaceRow(PuIcons.Clock, tr("Routines", "루틴"), if (routinesOn > 0) tr("$routinesOn on", "${routinesOn}개 켜짐") else null, onRoutines)
                }
                if (onSettings != null) PlaceRow(PuIcons.Person, tr("Settings", "설정"), accountLine, onSettings)
            }
        }
    }

    confirmDelete?.let { conv ->
        DeleteDialog(
            title = tr("Delete this chat?", "대화를 지울까요?"),
            body = tr("“${conv.title}” and all its messages will be deleted. This can't be undone.", "‘${conv.title}’ 대화와 메시지가 모두 지워져요. 되돌릴 수 없어요."),
            confirm = tr("Delete", "삭제"),
            onConfirm = {
                onDelete(conv.id)
                confirmDelete = null
            },
            onDismiss = { confirmDelete = null },
        )
    }
}

@Composable
private fun PlaceRow(icon: ImageVector, title: String, sub: String?, onClick: () -> Unit) {
    val c = pu
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(c.chip), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.text, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, color = c.text)
            if (sub != null) Text(sub, fontSize = 13.sp, lineHeight = 18.sp, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(conv: Conversation, selected: Boolean, time: String, onClick: () -> Unit, onLongClick: () -> Unit) {
    val c = pu
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) c.chip else Color.Transparent)
            .combinedClickable(
                onClick = onClick,
                onLongClickLabel = tr("Delete chat", "대화 삭제"),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            conv.title.ifBlank { tr("New chat", "새 대화") },
            Modifier.weight(1f),
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        Text(time, style = MonoStyle, fontSize = 13.sp, color = c.textSub)
    }
}

/** Asks before something is removed for good. */
@Composable
fun DeleteDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    PuDialog(title, onDismiss, confirm, onConfirm, danger = true) { BodyText(body) }
