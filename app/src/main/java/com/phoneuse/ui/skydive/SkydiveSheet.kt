package com.phoneuse.ui.skydive

import android.Manifest
import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.R
import com.phoneuse.i18n.tr
import com.phoneuse.service.PhoneUseAccessibilityService
import com.phoneuse.skydive.SkydiveRuntime
import com.phoneuse.skydive.SkydiveTile
import com.phoneuse.skydive.auth.SignInState
import com.phoneuse.ui.theme.BodyText
import com.phoneuse.ui.theme.Buddy
import com.phoneuse.ui.theme.BuddyTone
import com.phoneuse.ui.theme.ButtonKind
import com.phoneuse.ui.theme.MonoStyle
import com.phoneuse.ui.theme.PuButton
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.SheetGrip
import com.phoneuse.ui.theme.SheetShape
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.launch

/** Everything the floating bubble needs: what it sends, its ChatGPT sign-in, the microphone, its tile and the offline check. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkydiveSheet(microphone: Boolean, onMicrophone: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val c = pu
    val activity = LocalActivity.current ?: return
    val connected by PhoneUseAccessibilityService.connected.collectAsState()
    val account by SkydiveRuntime.account.label.collectAsState()
    val busy by SkydiveRuntime.chatRunner.running.collectAsState()
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onMicrophone(SkydiveRuntime.hasMicrophone(activity))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = c.surface,
        scrimColor = c.scrim,
        dragHandle = { SheetGrip() },
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Buddy(72.dp, tone = BuddyTone.SKY)
                Column(Modifier.padding(start = 16.dp)) {
                    Text("Skydive", Modifier.semantics { heading() }, fontSize = 26.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp, fontWeight = FontWeight.Bold, color = c.text)
                    if (microphone) {
                        BodyText(tr("Tap the floating orb to type or talk; hold it to talk at once.", "떠 있는 버튼을 누르면 쓰거나 말할 수 있고, 길게 누르면 바로 말할 수 있어요."), color = c.textSub)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.dangerSoft).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                androidx.compose.material3.Icon(PuIcons.Alert, null, tint = c.danger, modifier = Modifier.size(22.dp))
                Text(
                    tr(
                        "Unofficial: it uses an access path OpenAI has not published, which can stop working at any time. Your account could be restricted, and it uses your ChatGPT limits. During a session, other apps' screens and the microphone are sent to OpenAI, so close anything sensitive.",
                        "OpenAI가 공개하지 않은 접속 방식을 쓰는 비공식 기능이에요. 언제든 멈출 수 있고, 계정이 제한될 수 있고 ChatGPT 사용량을 써요. 세션 중에는 다른 앱의 화면과 마이크 소리가 OpenAI로 전송되니 민감한 화면은 닫아 주세요.",
                    ),
                    Modifier.weight(1f), fontSize = 15.sp, lineHeight = 22.sp, color = c.danger,
                )
            }
            account?.let { Setup(it, tr("Sign out", "로그아웃")) { SkydiveRuntime.signOut() } } ?: SignIn()
            if (!connected) {
                Setup(tr("The accessibility service is off.", "접근성 서비스가 꺼져 있어요."), tr("Open settings", "설정 열기")) {
                    activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
            if (!microphone) {
                Setup(tr("Allow the microphone to give instructions by voice.", "마이크를 허용하면 말로 지시할 수 있어요."), tr("Allow", "허용")) {
                    permissions.launch(
                        listOfNotNull(
                            Manifest.permission.RECORD_AUDIO,
                            Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 },
                        ).toTypedArray(),
                    )
                }
            }
            PuButton(
                tr("Float Skydive", "Skydive 띄우기"),
                {
                    onDismiss()
                    SkydiveRuntime.open(activity)
                },
                Modifier.fillMaxWidth(), enabled = connected && account != null,
            )
            if (Build.VERSION.SDK_INT >= 33) {
                Setup(tr("Float it from any app with a quick settings tile.", "빠른 설정 타일로 어느 앱에서든 띄울 수 있어요."), tr("Add tile", "타일 추가")) {
                    activity.getSystemService(StatusBarManager::class.java).requestAddTileService(
                        ComponentName(activity, SkydiveTile::class.java), "Skydive", Icon.createWithResource(activity, R.drawable.ic_stat_phoneuse), activity.mainExecutor,
                    ) {}
                }
            }
            PuButton(
                tr("Offline check (nothing is sent)", "오프라인 점검 (전송 없음)"),
                {
                    onDismiss()
                    SkydiveRuntime.checkOffline(activity)
                },
                Modifier.fillMaxWidth(), kind = ButtonKind.OUTLINE, enabled = connected && !busy,
            )
        }
    }
}

/** One thing to set up: what it is for, then its button. */
@Composable
private fun Setup(text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(pu.sunken).padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 21.sp, color = pu.text)
        PuButton(action, onClick, kind = ButtonKind.OUTLINE)
    }
}

@Composable
private fun SignIn() {
    val c = pu
    val activity = LocalActivity.current ?: return
    when (val state = SkydiveRuntime.signIn.state.collectAsState().value) {
        SignInState.Idle -> PuButton(tr("Sign in with ChatGPT", "ChatGPT로 로그인"), { SkydiveRuntime.startSignIn() }, Modifier.fillMaxWidth())
        SignInState.Requesting -> Text(tr("Getting a sign-in code…", "로그인 코드를 받는 중…"), fontSize = 15.sp, lineHeight = 22.sp, color = c.text2)
        is SignInState.Waiting -> {
            Text(tr("Enter this code in the browser. Never share it.", "브라우저에서 아래 코드를 입력해 주세요. 다른 사람에게 알려 주지 마세요."), fontSize = 15.sp, lineHeight = 22.sp, color = c.text2)
            Text(state.userCode, style = MonoStyle, fontSize = 34.sp, lineHeight = 44.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, color = c.text)
            PuButton(tr("Copy code and open", "코드 복사하고 열기"), {
                activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("code", state.userCode))
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.verificationUrl)))
            }, Modifier.fillMaxWidth())
            PuButton(tr("Cancel", "취소"), { SkydiveRuntime.cancelSignIn() }, Modifier.fillMaxWidth(), kind = ButtonKind.OUTLINE)
        }
        is SignInState.Failed -> {
            Text(state.message, fontSize = 15.sp, lineHeight = 22.sp, color = c.danger)
            PuButton(tr("Try again", "다시 시도"), { SkydiveRuntime.startSignIn() }, Modifier.fillMaxWidth())
        }
    }
}
