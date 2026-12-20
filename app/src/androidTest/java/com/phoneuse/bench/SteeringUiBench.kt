package com.phoneuse.bench

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Instrumentation
import android.app.UiAutomation
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.atomic.AtomicBoolean
import com.phoneuse.app.AppGraph
import com.phoneuse.app.Source
import com.phoneuse.auth.SettingsPlanStore
import com.phoneuse.chat.MessageRole
import com.phoneuse.service.PhoneUseAccessibilityService
import com.phoneuse.ui.MainActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import kotlin.random.Random

/** Opt-in, English Android emulator only. Synthetic tasks, no external writes. */
internal class SteeringUiBench(private val test: Instrumentation) {
    private val runner = AppGraph.runner
    private val chats = AppGraph.chats
    private val ui = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    private val report = JSONObject()
    private var stage = "start"

    private fun find(root: AccessibilityNodeInfo?, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (root == null) return null
        if (root.isVisibleToUser && root.packageName == "com.phoneuse" && predicate(root)) return root
        for (i in 0 until root.childCount) find(root.getChild(i), predicate)?.let { return it }
        return null
    }

    private suspend fun node(label: String, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        stage = label
        return withTimeout(6000) {
            var match: AccessibilityNodeInfo?
            do {
                if (android.os.Build.VERSION.SDK_INT >= 33) ui.clearCache()
                match = ui.windows.firstNotNullOfOrNull { find(it.root, predicate) }
                if (match == null) delay(60)
            } while (match == null)
            match
        }
    }

    private suspend fun type(text: String) {
        val field = node("field") {
            it.isEditable
        }
        stage = "edit"
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }))
        node("draft") {
            it.isEditable && it.text?.toString() == text
        }
    }

    private suspend fun click(label: String) {
        val button = node(label) { it.isEnabled && it.contentDescription?.toString() == label }
        check(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private suspend fun tapStop() {
        // The stop button moves when the extra send button disappears. Read its current bounds.
        node("empty draft") { it.isEditable && it.text.isNullOrEmpty() }
        delay(120)
        val button = node("Stop") { it.contentDescription?.toString() == "Stop" }
        report.put("clickable", button.isClickable).put("parentClickable", button.parent?.isClickable)
        val box = Rect().also { button.getBoundsInScreen(it) }
        check(!box.isEmpty && runner.running.value)
        stage = "touch"
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, box.exactCenterX(), box.exactCenterY(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try {
                check(ui.injectInputEvent(event, true))
            } finally {
                event.recycle()
            }
        }
    }

    private fun displayOpen(): Boolean = ui.windows.any { window ->
        val root = window.root ?: return@any false
        root.packageName == "com.android.settings" &&
            root.findAccessibilityNodeInfosByText("Brightness level").any { it.isVisibleToUser } &&
            root.findAccessibilityNodeInfosByText("Display").any { it.isVisibleToUser }
    }

    private suspend fun reply(id: Long): String {
        stage = "reply"
        withTimeout(45000) {
            while (runner.running.value) {
                check(runner.chatGate.card.value == null)
                if (report.optString("case") == "redirectUi" && !report.optBoolean("displayOpen") && displayOpen())
                    report.put("displayOpen", true)
                delay(60)
            }
        }
        val last = chats.messages(id).first().last()
        check(last.role == MessageRole.ASSISTANT)
        return last.text
    }

    private suspend fun ask(id: Long, text: String): String {
        check(runner.send(id, text, Source.APP, directChat = true))
        return reply(id)
    }

    suspend fun run(args: Bundle): JSONObject {
        val mode = args.getString("mode")!!
        check(!runner.running.value && SettingsPlanStore(AppGraph.settings).load() != null)
        val recall = mode == "recallUi"
        val id = if (recall) args.getString("topic")!!.toLong() else chats.createConversation("Bench $mode")
        check(chats.title(id) == "Bench " + if (recall) "chatUi" else mode)
        report.put("case", mode).put("id", id)
        val action = mode == "cancelUi" || mode == "redirectUi"
        val overlay = mode == "overlayUi" || action
        val sawClock = AtomicBoolean()
        val sawSettings = AtomicBoolean()
        var other: Long? = null
        var retain = false
        try {
            ui.serviceInfo = ui.serviceInfo.apply {
                flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            }
            if (recall) {
                val rows = chats.messages(id).first()
                val final = rows.filter { it.role == MessageRole.USER }.last().text
                val code = Regex("[0-9]{5}").find(final)!!.value
                report.put("detour", "76" in ask(id, "잠깐 다른 얘기. 19 곱하기 4는? 숫자만."))
                val response = ask(id, "아까 정했던 최종 상자 색상과 번호만 영어 색상 한 단어와 숫자로 답해. 앱 조작 금지.")
                report.put("recalled", correct(response, code))
                return report
            }
            val code = Random.nextInt(30000, 99999).toString()
            val original = if (action) "시계 앱의 스톱워치 화면만 열어줘. 시작은 하지 마." else "가상 상자 분류 연습. 외부 도구 없이 대화만 해. Red 11224를 고른 이유를 세 문장으로 설명해."
            val changes = when (mode) {
                "cancelUi" -> listOf("이전 요청 취소. 시계를 열지 말고 아무것도 조작하지 마. 숫자 $code 만 답해.")
                "redirectUi" -> listOf("시계는 열지 마. 대신 시스템 설정의 디스플레이 화면을 열어 줘. 설정값은 바꾸지 마.")
                else -> listOf("색상은 Blue로 바꿔. 번호는 22114야.", "다시 변경. 번호는 $code. 최종 색상과 번호만 영어 한 단어와 숫자로 답해.")
            }
            if (overlay) {
                stage = "service"
                withTimeout(10000) { while (PhoneUseAccessibilityService.instance?.overlay == null) delay(80) }
                if (action) ui.setOnAccessibilityEventListener { event ->
                    if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                        event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                        when (event.packageName?.toString()) {
                            "com.google.android.deskclock" -> sawClock.set(true)
                            "com.android.settings" -> sawSettings.set(true)
                        }
                    }
                }
                if (mode == "redirectUi") {
                    stage = "starting screen"
                    check(!displayOpen())
                    report.put("displayOpen", false)
                }
                stage = "assist"
                check(runner.send(id, original, Source.ASSIST))
            } else {
                stage = "open"
                test.startActivitySync(MainActivity.openIntent(test.targetContext, id))
                type(original)
                click("Send")
            }
            stage = "running"
            withTimeout(5000) { runner.activeConversation.first { it == id && runner.running.value } }
            delay(350)
            for ((index, text) in changes.withIndex()) {
                check(runner.running.value)
                type(text)
                click(if (overlay) "Send" else "Send instruction")
                stage = "stored$index"
                withTimeout(2800) { chats.messages(id).first { rows -> rows.any { it.text == text && it.role == MessageRole.USER } } }
                report.put("accepted", index + 1)
            }
            if (mode == "stopUi") tapStop()
            if (mode == "switchUi") {
                other = chats.createConversation("Bench other")
                chats.addMessage(other, MessageRole.ASSISTANT, "Bench switch marker")
                test.runOnMainSync { MainActivity.open(test.targetContext, other) }
                node("other topic") { it.text?.toString() == "Bench switch marker" }
                type("Other topic only")
                check(runner.running.value)
                click("Send")
                delay(200)
                report.put("draftKept", ui.windows.any { find(it.root) { n -> n.isEditable && n.text?.toString() == "Other topic only" } != null })
                report.put("isolated", chats.messages(other).first().size == 1)
            }
            val response = reply(id)
            val rows = chats.messages(id).first()
            val ordered = rows.filter { it.role == MessageRole.USER }.map { it.text } == listOf(original) + changes
            report.put("ordered", ordered).put("oneAnswer", rows.size == changes.size + 2)
                .put("noCopies", rows.flatMap { it.steps }.none { step -> changes.any { it in step.text } })
            if (action) {
                report.put("clockOpened", sawClock.get()).put("settingsSeen", sawSettings.get())
                if (mode == "cancelUi") report.put("cancelAnswer", response.trim() == code)
            } else if (mode == "stopUi") {
                report.put("stopped", "stopped" in response.lowercase() || "중단" in response)
            } else report.put("answer", correct(response, code))
            if (mode == "chatUi") {
                node("visible") { it.text?.toString() == changes.last() && !it.isEditable }
                report.put("visible", true)
                retain = ordered
            }
        } catch (e: Exception) {
            report.put("failure", stage).put("error", e.javaClass.simpleName)
                .put("line", e.stackTrace.firstOrNull { it.fileName == "SteeringUiBench.kt" }?.lineNumber)
        } finally {
            withContext(NonCancellable) {
                if (action) ui.setOnAccessibilityEventListener(null)
                if (runner.running.value) runner.stopAndWait()
                if (!retain) chats.delete(id)
                other?.let { chats.delete(it) }
            }
        }
        return report
    }

    private fun correct(response: String, code: String) =
        "blue" in response.lowercase() && code in response.replace(",", "") &&
            "red" !in response.lowercase() && "22114" !in response && "11224" !in response
}
