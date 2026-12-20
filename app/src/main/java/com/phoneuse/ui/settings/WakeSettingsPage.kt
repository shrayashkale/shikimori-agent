package com.phoneuse.ui.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.pu
import com.shikimori.assistant.SettingsActivity
import com.shikimori.assistant.UpdateManager
import com.shikimori.assistant.VoiceActivity
import com.shikimori.assistant.WakeWordService
import kotlinx.coroutines.delay

private val SKYDIVE_PROVIDERS = listOf("Gemini", "Groq", "OpenRouter", "OpenAI-compatible")

/**
 * Shikimori, inside OpenPhoneUse Settings (no separate home):
 * always-listening wake name, Skydive with any AI, bubble, voice/brain, updates.
 */
@Composable
internal fun WakePage(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var wakeOn by remember { mutableStateOf(WakeWordService.isEnabled(context)) }
    var wakeName by remember { mutableStateOf(WakeWordService.wakeName(context)) }
    var bubbleOn by remember { mutableStateOf(WakeWordService.bubbleEnabled(context)) }
    var provider by remember { mutableStateOf(WakeWordService.skydiveProvider(context)) }
    var status by remember { mutableStateOf(WakeWordService.statusText(context)) }
    var updateLine by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        while (true) {
            status = WakeWordService.statusText(context)
            delay(1500)
        }
    }

    SettingsPage("Shikimori", onBack, modifier) {
        Section(tr("Always listening", "항상 듣기"))
        Group {
            SwitchRow(
                PuIcons.Mic,
                tr("Wake word", "호출어"),
                tr("Say “Hey $wakeName …” anytime; the command becomes an agent task. Uses mic + battery.", "언제든 말하면 작업으로 실행해요. 마이크와 배터리를 써요."),
                wakeOn, first = true, anchor = "shikimori.wake",
            ) { on ->
                wakeOn = on
                WakeWordService.setEnabled(context, on)
            }
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
                    .heightIn(min = 44.dp).clip(CircleShape).background(pu.sunken)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (wakeName.isEmpty()) {
                    Text(tr("Wake name (e.g. Tars)", "호출 이름"), fontSize = 14.5.sp, color = pu.textSub)
                }
                BasicTextField(
                    wakeName,
                    { v ->
                        wakeName = v
                        WakeWordService.setWakeName(context, v)
                    },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = PuSans, fontSize = 15.sp, color = pu.text),
                    cursorBrush = SolidColor(pu.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            NavRow(
                null, tr("Test wake word", "호출어 테스트"), null,
                sub = status,
                onClick = {
                    context.startActivity(
                        Intent(context, VoiceActivity::class.java)
                            .putExtra(VoiceActivity.EXTRA_WAKE_TEST, true),
                    )
                },
            )
        }
        Note(tr("Try: “Hey $wakeName, open Velune and play Closer in it” or “Hey $wakeName, open WhatsApp and text Shikimori I love her”. She still asks before sending or paying, and goes silent in payment apps.", "말해 보세요. 보내기·결제 전에는 묻고, 결제 앱에서는 조용해요."))

        Section("Skydive (any AI)")
        Group {
            NavRow(
                PuIcons.Chat, tr("Skydive provider", "Skydive 제공자"), provider,
                sub = tr("Floating voice mode on your configured key — step-based agent, not ChatGPT live video. Tap to change.", "설정한 키로 쓰는 플로팅 음성 모드예요."),
                first = true, anchor = "shikimori.skydive",
                onClick = {
                    val next = SKYDIVE_PROVIDERS[(SKYDIVE_PROVIDERS.indexOf(provider) + 1) % SKYDIVE_PROVIDERS.size]
                    provider = next
                    WakeWordService.setSkydiveProvider(context, next)
                },
            )
            SwitchRow(
                PuIcons.Mic, tr("Floating bubble", "플로팅 버블"),
                tr("Tap-to-talk bubble over other apps. Off by default.", "다른 앱 위 버블. 기본 꺼짐."),
                bubbleOn,
            ) { on ->
                bubbleOn = on
                WakeWordService.setBubbleEnabled(context, on)
            }
        }
        Note(tr("Upstream ChatGPT Skydive stays as-is in Connections. Skydive (any AI) uses the wake word + bubble above with the provider chosen here; set its key under AI models.", "ChatGPT Skydive는 그대로예요."))

        Section(tr("Voice, brain and updates", "음성·두뇌·업데이트"))
        Group {
            NavRow(
                PuIcons.Gear, tr("Shikimori voice and brain", "시키모리 음성과 두뇌"), null,
                sub = tr("Cloud voice, free brain presets, PC bridge", "클라우드 음성, 무료 두뇌, PC 연결"),
                first = true,
                onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) },
            )
            NavRow(
                PuIcons.Info, tr("Check for updates", "업데이트 확인"), null,
                sub = updateLine.ifEmpty { tr("Updates install from inside the app", "앱 안에서 업데이트해요") },
                onClick = {
                    updateLine = tr("Checking…", "확인 중…")
                    UpdateManager.check(context, true, object : UpdateManager.CheckCallback {
                        override fun onUpdateAvailable(rel: UpdateManager.Release) {
                            updateLine = tr("Update ${rel.version} available — downloading…", "업데이트가 있어요")
                            UpdateManager.download(context, rel, object : UpdateManager.DownloadCallback {
                                override fun onProgress(percent: Int) {
                                    updateLine = tr("Downloading update… $percent%", "다운로드 중…")
                                }

                                override fun onReady(apk: java.io.File) {
                                    updateLine = tr("Update ready — tap Install", "설치를 눌러 주세요")
                                    (context as? android.app.Activity)?.let {
                                        UpdateManager.launchInstall(it, apk)
                                    }
                                }

                                override fun onError(message: String) {
                                    updateLine = message
                                }
                            })
                        }

                        override fun onUpToDate(current: String) {
                            updateLine = tr("Latest version ($current)", "최신 버전이에요")
                        }

                        override fun onError(message: String) {
                            updateLine = message
                        }
                    })
                },
            )
        }
    }
}
