package com.phoneuse.ui.routines

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.GroupShape
import com.phoneuse.ui.theme.PuButton
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.pu

/**
 * The builder's AI part: say what the routine should do, the model drafts it into the form below; say more
 * ("주말엔 빼줘") to refine it. [said] are the requests so far (shown small), [note] the model's last line,
 * [error] a plain-language failure with [onRetry].
 */
@Composable
internal fun RoutineComposer(
    value: String,
    onChange: (String) -> Unit,
    said: List<String>,
    note: String?,
    error: String?,
    drafting: Boolean,
    onSend: () -> Unit,
    onRetry: (() -> Unit)?,
    refining: Boolean,
) {
    val c = pu
    Column(
        Modifier.fillMaxWidth().clip(GroupShape).background(c.surface).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (refining) tr("Refine with AI", "AI로 다듬기") else tr("Make it with AI", "AI로 만들기"),
            fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.textSub,
        )
        for (s in said.takeLast(3)) {
            Text("“$s”", fontSize = 13.sp, lineHeight = 18.sp, color = c.textSub, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (note != null && error == null && !drafting) Text(note, fontSize = 14.sp, lineHeight = 20.sp, color = c.text)
        if (error != null && !drafting) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(error, Modifier.weight(1f), fontSize = 13.5.sp, lineHeight = 19.sp, color = c.danger)
                if (onRetry != null) {
                    Text(
                        tr("Try again", "다시 시도"),
                        Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onRetry).heightIn(min = 36.dp)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.text,
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.segmentBg).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 8.dp, horizontal = 0.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        if (refining) tr("Say what to change (e.g. not on weekends)", "바꿀 점을 말해 주세요 (예: 주말엔 빼줘)")
                        else tr("e.g. On my commute, tell me the weather, today's schedule and when the subway comes", "예: 출근길에 날씨랑 오늘 일정 알려주고 지하철 도착시간 확인해줘"),
                        fontSize = 14.5.sp, lineHeight = 20.sp, color = c.textSub, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value,
                    onChange,
                    enabled = !drafting,
                    maxLines = 4,
                    textStyle = TextStyle(fontFamily = PuSans, fontSize = 14.5.sp, lineHeight = 20.sp, color = c.text),
                    cursorBrush = SolidColor(c.text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (value.isNotBlank() && !drafting) onSend() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            PuButton(
                if (refining) tr("Refine", "다듬기") else tr("Draft", "초안 만들기"),
                onSend,
                Modifier.padding(start = 6.dp),
                height = 36.dp,
                fontSize = 13,
                maxLines = 1,
                enabled = value.isNotBlank() && !drafting,
                loading = drafting,
            )
        }
    }
}
