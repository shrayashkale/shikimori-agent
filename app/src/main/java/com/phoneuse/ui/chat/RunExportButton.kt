package com.phoneuse.ui.chat

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.chat.*
import com.phoneuse.chat.ChatMessage
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.BodyText
import com.phoneuse.ui.theme.LinkText
import com.phoneuse.ui.theme.PuDialog
import com.phoneuse.ui.theme.PuSwitch
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun RunExportButton(messages: List<ChatMessage>, reply: ChatMessage) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember(reply.id) { mutableStateOf(false) }
    var include by remember(reply.id) { mutableStateOf(false) }
    var pending by remember(reply.id) { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val report = pending
        pending = null
        if (uri != null && report != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(report) } }.isSuccess
            }
            Toast.makeText(context, if (ok) tr("Saved", "저장됨") else tr("Couldn’t save", "저장하지 못했어요"), Toast.LENGTH_SHORT).show()
            if (ok) { open = false; include = false }
        }
    }
    LinkText(tr("Export this run", "이 작업만 내보내기")) { include = false; open = true }
    if (!open) return
    val preview = remember(messages, reply, include) { runReport(messages, reply, include) }
    val close = { open = false; include = false }
    PuDialog(
        tr("Review before saving", "저장할 내용 확인"),
        onDismiss = close,
        confirm = tr("Save", "저장"),
        onConfirm = { pending = preview; save.launch("OpenPhoneUse-${reply.id}.txt") },
        dismiss = tr("Cancel", "취소"),
    ) {
        val label = tr("Include private text, results, queries and links", "개인 입력·결과·검색어·링크 포함")
        Row(verticalAlignment = Alignment.CenterVertically) {
            BodyText(label, Modifier.weight(1f).padding(end = 12.dp))
            PuSwitch(include, { include = it }, label)
        }
        Text(
            preview,
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(pu.sunken)
                .heightIn(max = 300.dp)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            fontSize = 14.sp, lineHeight = 20.sp, color = pu.text2,
        )
    }
}
