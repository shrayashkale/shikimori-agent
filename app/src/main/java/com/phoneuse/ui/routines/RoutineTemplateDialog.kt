package com.phoneuse.ui.routines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.i18n.tr
import com.phoneuse.routine.DeviceKind
import com.phoneuse.routine.RoutineDraft
import com.phoneuse.routine.RoutineTemplate
import com.phoneuse.routine.RoutineTemplates
import com.phoneuse.routine.RoutineText
import com.phoneuse.routine.TemplateFill
import com.phoneuse.ui.theme.PuDialog
import com.phoneuse.ui.theme.pu

/** The days a time template offers: every day, weekdays, weekends. */
private val DAY_CHOICES = listOf(emptySet(), RoutineDraft.WEEKDAYS, setOf(java.time.DayOfWeek.SATURDAY, java.time.DayOfWeek.SUNDAY))

private fun DeviceKind.label(): String = when (this) {
    DeviceKind.CHARGER_CONNECTED -> tr("Charger", "충전기")
    DeviceKind.HEADSET_PLUGGED -> tr("Earphones", "이어폰")
    DeviceKind.BLUETOOTH_CONNECTED -> tr("Bluetooth", "블루투스")
    DeviceKind.WIFI_CONNECTED -> tr("Wi-Fi", "Wi-Fi")
}

/**
 * A template's few questions: the trigger's one detail and what to do. [다음] opens the builder with the draft
 * for review; nothing is saved here and no model is called.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TemplateDialog(t: RoutineTemplate, onDismiss: () -> Unit, onDone: (RoutineDraft) -> Unit) {
    val c = pu
    val context = LocalContext.current
    var clock by remember { mutableStateOf("08:00") }
    var fill by remember { mutableStateOf(TemplateFill()) }
    val apps = remember(t) { if (t == RoutineTemplate.NOTIFICATION) launchableApps(context) else emptyList() }
    val parsed = RoutineTemplates.parseClock(clock)
    val current = fill.copy(
        hour = parsed?.first ?: -1,
        minute = parsed?.second ?: -1,
        notifPackage = if (t == RoutineTemplate.NOTIFICATION) RoutineTemplates.matchApp(fill.notifWords, apps) else null,
    )
    val missing = RoutineTemplates.missing(t, current)

    PuDialog(
        title = t.label,
        onDismiss = onDismiss,
        confirm = tr("Next", "다음"),
        onConfirm = { if (missing == null) onDone(RoutineTemplates.draft(t, current)) },
        confirmEnabled = missing == null,
    ) {
        when (t) {
            RoutineTemplate.AT_TIME -> {
                Field(clock, { clock = it }, "08:00", Modifier.fillMaxWidth().padding(top = 12.dp))
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (d in DAY_CHOICES) Chip(RoutineText.days(d), fill.days == d, { fill = fill.copy(days = d) })
                }
            }
            RoutineTemplate.ARRIVE ->
                Field(fill.place, { fill = fill.copy(place = it) }, tr("Place (e.g. Work, Home)", "장소 (예: 회사, 집)"), Modifier.fillMaxWidth().padding(top = 12.dp))
            RoutineTemplate.NOTIFICATION -> {
                Field(fill.notifWords, { fill = fill.copy(notifWords = it) }, tr("App or word (e.g. Delivery)", "앱 이름이나 단어 (예: 택배)"), Modifier.fillMaxWidth().padding(top = 12.dp))
                val pkg = current.notifPackage
                Text(
                    if (pkg != null) tr("Notifications from ${appLabel(context, pkg) ?: pkg}", "${appLabel(context, pkg) ?: pkg} 앱의 알림")
                    else tr("Notifications that contain this word", "이 말이 들어 있는 알림"),
                    Modifier.padding(start = 8.dp, top = 6.dp), fontSize = 12.5.sp, lineHeight = 17.sp, color = c.textSub,
                )
            }
            RoutineTemplate.DEVICE ->
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (k in DeviceKind.entries) Chip(k.label(), fill.deviceKind == k, { fill = fill.copy(deviceKind = k) })
                }
        }
        Field(
            fill.todo,
            { fill = fill.copy(todo = it) },
            tr("What to do (e.g. tell me today's schedule)", "할 일 (예: 오늘 일정 알려줘)"),
            Modifier.fillMaxWidth().padding(top = 10.dp),
            singleLine = false,
        )
        Text(
            tr("You can check and adjust everything on the next screen.", "다음 화면에서 확인하고 다듬을 수 있어요."),
            Modifier.padding(start = 8.dp, top = 8.dp), fontSize = 12.5.sp, lineHeight = 17.sp, color = c.textSub,
        )
    }
}
