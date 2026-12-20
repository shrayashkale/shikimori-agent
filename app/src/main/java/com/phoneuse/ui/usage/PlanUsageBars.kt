package com.phoneuse.ui.usage

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.auth.PlanConfig
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.MonoStyle
import com.phoneuse.ui.theme.pu
import com.phoneuse.usage.LimitWindow
import com.phoneuse.usage.PlanLimitsFeed
import com.phoneuse.usage.PlanLimitsText
import kotlinx.coroutines.delay

/** The clock the bars read, moved on every 30 s so "2시간 뒤" stays true while a screen is open. */
@Composable
private fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/**
 * The ChatGPT plan's 5-hour and weekly windows as two thin bars ("5시간 42% · 2시간 뒤 초기화"), from the last
 * response that reported them, then "N분 전 기준 · 웹에서 보기". Before any report: a line saying it shows after a chat.
 */
@Composable
fun PlanUsageBars(modifier: Modifier = Modifier, webLink: Boolean = true) {
    val c = pu
    val context = LocalContext.current
    val limits by PlanLimitsFeed.latest.collectAsState()
    val now = rememberNow()
    val l = limits
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        val windows = listOfNotNull(
            l?.fiveHour?.let { PlanLimitsText.fiveHourLabel() to it },
            l?.weekly?.let { PlanLimitsText.weeklyLabel() to it },
        )
        if (l == null || windows.isEmpty()) {
            Text(PlanLimitsText.EMPTY, fontSize = 12.5.sp, lineHeight = 17.sp, color = c.textSub)
        } else {
            for ((label, w) in windows) UsageBar(label, w, now)
        }
        Row {
            if (l != null && windows.isNotEmpty()) {
                Text(PlanLimitsText.asOf(l.seenAt, now), fontSize = 11.5.sp, lineHeight = 15.sp, color = c.textSub)
                if (webLink) Text(" · ", fontSize = 11.5.sp, lineHeight = 15.sp, color = c.textSub)
            }
            if (webLink) Text(
                tr("View on the web", "웹에서 보기"),
                Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PlanConfig.MANAGE_USAGE_URL))) }
                },
                fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, color = c.text2,
            )
        }
    }
}

@Composable
private fun UsageBar(label: String, w: LimitWindow, now: Long) {
    val c = pu
    val pct = w.percent(now)
    val reset = PlanLimitsText.resetIn(w.resetsAt, now)
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = PlanLimitsText.line(label, w, now) },
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, fontSize = 12.5.sp, lineHeight = 16.sp, color = c.text2)
            Spacer(Modifier.padding(start = 6.dp))
            Text("$pct%", style = MonoStyle, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Spacer(Modifier.weight(1f))
            reset?.let { Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = c.textSub) }
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(c.switchOff)) {
            if (pct > 0) Box(Modifier.fillMaxWidth(pct / 100f).height(4.dp).clip(CircleShape).background(if (pct >= 90) c.danger else c.text))
        }
    }
}
