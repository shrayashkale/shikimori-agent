package com.phoneuse.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.app.AuthMode
import com.phoneuse.app.ModelProviders
import com.phoneuse.app.SettingsStore
import com.phoneuse.auth.PlanSignIn
import com.phoneuse.auth.SignInState
import com.phoneuse.i18n.tr
import com.phoneuse.ui.settings.AccountInfo
import com.phoneuse.ui.settings.ChipButton
import com.phoneuse.ui.settings.ChipKind
import com.phoneuse.ui.settings.ConnectFlow
import com.phoneuse.ui.settings.ModelOptionList
import com.phoneuse.ui.settings.ProviderHeader
import com.phoneuse.ui.settings.SheetChrome
import com.phoneuse.ui.settings.rememberProviderMenus
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.SheetGrip
import com.phoneuse.ui.theme.SheetShape
import com.phoneuse.ui.theme.pu
import com.phoneuse.ui.usage.PlanUsageBars
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/** The name of fast mode, wherever it is offered. */
val FAST_MODE_LABEL get() = tr("Fast mode", "Fast 모드")

/**
 * The model sheet, opened from the model name at the top of the chat: every connected AI with its models, the one in
 * use in bold with a check. One tap switches AI and model together and closes the sheet. Each AI is a quiet name
 * heading over its rows; OpenAI's carry a small "Fast" toggle (its priority tier, the only fast mode there is), and the
 * ChatGPT plan its 5-hour and weekly usage. Last, "AI 연결하기". With nothing connected the sheet is the connect flow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSheet(
    settings: SettingsStore,
    http: OkHttpClient,
    account: AccountInfo,
    fast: Boolean,
    onAccountChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = pu.surface,
        scrimColor = pu.scrim,
        dragHandle = { SheetGrip() },
    ) {
        ModelSheetContent(settings, http, account, fast, onAccountChanged, onDismiss)
    }
}

@Composable
private fun ModelSheetContent(
    settings: SettingsStore,
    http: OkHttpClient,
    account: AccountInfo,
    fast: Boolean,
    onAccountChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = pu
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val menus by rememberProviderMenus(settings, http, account, version)
    // Once in the flow it stays there until it ends, though its first connection fills the list behind it.
    var connecting by rememberSaveable { mutableStateOf(false) }
    val list = menus
    LaunchedEffect(list?.isEmpty()) { if (list?.isEmpty() == true) connecting = true }

    when {
        list == null -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { com.phoneuse.ui.settings.Spinner() }
        connecting || list.isEmpty() -> ConnectFlow(
            settings, http, account, onAccountChanged = { version++; onAccountChanged() },
            onClose = if (list.isEmpty()) null else ({ connecting = false }),
            onDone = { connecting = false; onDismiss() },
            chrome = { title, back, body -> SheetChrome(title, back, body) },
        )
        else -> SheetChrome(tr("Model", "모델"), null) {
            list.forEachIndexed { i, menu ->
                if (i > 0) Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(c.lineSoft))
                ProviderHeader(
                    menu,
                    trailing = if (ModelProviders.supportsFast(menu.mode) && !menu.provider.needsPlanConsent) ({
                        FastToggle(fast) { v -> scope.launch { settings.setFastMode(v) } }
                    }) else null,
                )
                if (menu.provider.needsPlanConsent) PlanConsentRow() else {
                    if (menu.mode == AuthMode.CHATGPT) PlanUsageBars(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp))
                    ModelOptionList(
                        menu.options,
                        onPick = { o ->
                            scope.launch {
                                settings.useModel(menu.mode, o.model)
                                onAccountChanged()
                                onDismiss()
                            }
                        },
                        onCustom = { id ->
                            scope.launch {
                                settings.useModel(menu.mode, id)
                                onAccountChanged()
                                onDismiss()
                            }
                        },
                        loading = menu.loading,
                        error = menu.error,
                    )
                }
            }
            Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(c.lineSoft))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { connecting = true }
                    .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(c.segmentBg), contentAlignment = Alignment.Center) {
                    Icon(PuIcons.Plus, null, tint = c.text, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.size(12.dp))
                Text(tr("Connect an AI", "AI 연결하기"), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = c.text)
            }
        }
    }
}

/**
 * A ChatGPT sign-in that wasn't granted plan use can't run a task, so in place of its models: why, and
 * "요금제 사용 허용", which asks the same account for the permission in the browser.
 */
@Composable
private fun PlanConsentRow() {
    val c = pu
    val login by PlanSignIn.state.collectAsState()
    val busy = login == SignInState.Waiting || login == SignInState.Verifying
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            tr("Plan use isn't allowed for this sign-in, so it can't run tasks yet.", "이 로그인은 요금제 사용이 허용되지 않아 아직 작업에 쓸 수 없어요."),
            Modifier.weight(1f).padding(end = 8.dp), fontSize = 13.sp, lineHeight = 18.sp, color = c.textSub,
        )
        if (busy) com.phoneuse.ui.settings.Spinner()
        else ChipButton(tr("Allow plan use", "요금제 사용 허용"), { PlanSignIn.start(null, true) }, kind = ChipKind.PRIMARY)
    }
}

/**
 * OpenAI's fast mode as a small pill beside its heading: "⚡ Fast", filled while on. It applies whenever an OpenAI
 * sign-in or key runs the chat; other AIs have no such tier.
 */
@Composable
private fun FastToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val c = pu
    val description = FAST_MODE_LABEL + tr(": about 1.5x faster, uses your plan or credits faster", ": 약 1.5배 빠르게, 요금제나 크레딧을 더 빨리 써요")
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = description }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(if (on) c.primary else androidx.compose.ui.graphics.Color.Transparent)
                .border(1.dp, if (on) c.primary else c.inputBorder, CircleShape)
                .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(PuIcons.Bolt, null, tint = if (on) c.onPrimary else c.textSub, modifier = Modifier.size(12.dp))
            Spacer(Modifier.size(3.dp))
            Text("Fast", fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = if (on) c.onPrimary else c.textSub)
        }
    }
}
