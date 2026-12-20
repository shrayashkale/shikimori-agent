package com.phoneuse.bench

import android.app.Instrumentation
import android.os.Bundle
import com.phoneuse.app.AppGraph
import com.phoneuse.app.Source
import com.phoneuse.agent.*
import com.phoneuse.model.*
import com.phoneuse.risk.RiskCategory
import com.phoneuse.service.AccessibilityDeviceController
import com.phoneuse.service.PhoneUseAccessibilityService
import com.phoneuse.screen.TreeCompressor
import kotlinx.coroutines.flow.toList
import com.phoneuse.auth.SettingsPlanStore
import com.phoneuse.chat.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject

/** Isolated Android test only. Never print credentials, user text or model replies. */
class DailyBench : Instrumentation() {
    private lateinit var args: Bundle
    override fun onCreate(arguments: Bundle) {
        super.onCreate(arguments)
        args = arguments
        start()
    }
    override fun onStart() {
        val report = runCatching {
            check(android.os.Build.HARDWARE.startsWith("ranchu"))
            waitForIdleSync()
            runBlocking {
                withTimeout(95000) {
                    when (args.getString("mode")) {
                        "status" -> JSONObject().put("mode", AppGraph.settings.authMode.first().name)
                            .put("signed", SettingsPlanStore(AppGraph.settings).load() != null)
                            .put("model", AppGraph.settings.model.first())
                            .put("auto", AppGraph.settings.modelAuto.first())
                            .put("automaticModel", AppGraph.settings.automaticModel(AppGraph.settings.authMode.first()))
                        "context", "live" -> context(args.getString("mode") == "live")
                        "transfer" -> transfer()
                        "stock" -> stock()
                        "restart" -> restart()
                        "steer" -> steer()
                        "beta" -> betaTask()
                        "stopSteering", "killSteering", "reopenSteering" -> steeringHistory()
                        "chatUi", "overlayUi", "switchUi", "recallUi", "cancelUi", "redirectUi", "stopUi" -> SteeringUiBench(this@DailyBench).run(args)
                        "dialog", "separate", "copy", "lookup", "clock", "settings" -> liveTask(args.getString("mode")!!)
                        else -> error("Unknown mode")
                    }
                }
            }
        }.getOrElse { e ->
            JSONObject().put("error",e.javaClass.simpleName).put("line",e.stackTrace.firstOrNull { it.fileName=="DailyBench.kt" }?.lineNumber)
        }
        finish(0, Bundle().apply { putString("report", report.toString()) })
    }

    /** Disposable emulator only. The expected answer never enters the runner or its prompt. */
    private suspend fun betaTask(): JSONObject {
        check(android.os.Build.MODEL.contains("sdk_gphone"))
        check(SettingsPlanStore(AppGraph.settings).load() != null)
        val data = JSONObject(String(android.util.Base64.decode(args.getString("payload"), android.util.Base64.URL_SAFE)))
        val chats = AppGraph.chats
        val runner = AppGraph.runner
        check(!runner.running.value)
        val source = if (data.optBoolean("assist")) Source.ASSIST else Source.APP
        if (data.optBoolean("device")) {
            withTimeout(10000) { while (PhoneUseAccessibilityService.instance?.overlay == null) delay(80) }
        }
        val id = chats.createConversation("DailyBench beta")
        val result = JSONObject().put("pid", android.os.Process.myPid())
        val settings = AppGraph.settings
        val mode = settings.authMode.first()
        val previous = if (settings.modelAuto.first()) "" else settings.model.first()
        val useDefault = data.optBoolean("baseModel")
        try {
            if (useDefault) {
                check(mode.name == "CHATGPT")
                settings.setModel(com.phoneuse.app.SettingsStore.DEFAULT_MODEL, mode)
            }
            result.put("model", settings.model.first())
            val start = android.os.SystemClock.elapsedRealtime()
            check(runner.send(id, data.getString("task"), source, directChat = source == Source.APP))
            if (data.has("change")) {
                delay(400)
                result.put("accepted", runner.steer(data.getString("change")))
            }
            val finished = withTimeoutOrNull(55000) {
                while (runner.running.value) {
                    if (runner.chatGate.card.value != null) {
                        result.put("blocked", true)
                        runner.stopAndWait()
                        break
                    }
                    delay(40)
                }
                true
            }
            if (finished == null) {
                result.put("timeout", true)
                runner.stopAndWait()
            }
            result.put("ms", android.os.SystemClock.elapsedRealtime() - start)
            val rows = chats.messages(id).first()
            val reply = rows.last()
            check(reply.role == MessageRole.ASSISTANT)
            val text = reply.text.replace(",", "").trim()
            val numbers = Regex("[0-9]+").findAll(text).map { it.value }.toList()
            result.put("steps", reply.steps.size)
                .put("authError", listOf("sign in","sign-in","로그인","401 unauthorized").any { text.contains(it, true) })
                .put("limit", reply.extras.planUsageLimit)
            if (data.has("expected")) {
                val expected = data.getString("expected")
                result.put("exact", text.trimEnd('.', '!', ' ').equals(expected, true))
                if (expected.all { it.isDigit() }) {
                    result.put("onlyExpectedNumber", numbers == listOf(expected))
                        .put("bold", "**" in text)
                        .put("containsExpected", expected in numbers)
                }
            }
            if (data.optBoolean("lookup")) result.put("value", numbers.singleOrNull()?.takeIf { it.length == 6 } ?: "")
            if (data.has("change")) {
                result.put("savedOnce", rows.count { it.role == MessageRole.USER && it.text == data.getString("change") } == 1)
            }
            return result
        } finally {
            withContext(NonCancellable) {
                try {
                    if (runner.running.value) runner.stopAndWait()
                } finally {
                    if (useDefault) settings.setModel(previous, mode)
                    chats.delete(id)
                }
            }
        }
    }

    private suspend fun context(live: Boolean): JSONObject {
        val chats = AppGraph.chats
        val trip = chats.createConversation("DailyBench trip")
        val other = chats.createConversation("DailyBench other")
        val report = JSONObject()
        suspend fun pair(id: Long, question: String, answer: String) {
            chats.addMessage(id,MessageRole.USER,question)
            chats.addMessage(id,MessageRole.ASSISTANT,answer)
        }
        try {
            val marker = kotlin.random.Random.nextInt(100000,999999).toString()
            pair(trip,"가상 여행 연습이야. 처음 후보는 1번 군산, 2번 통영. 여행 이름은 솔빛$marker. 금요일 3명. 예약하지 마.","두 후보와 인원을 확인했어.")
            pair(trip,"두 번째로 하자.","두 번째를 골랐어.")
            repeat(29) { n -> pair(trip,"준비물 목록에 항목 ${n+1} 추가할까?","검토만 하고 있어.") }
            pair(trip,"날짜는 토요일로, 인원은 한 명 더 추가. 기존 선택은 유지.","조건을 수정했어.")
            pair(other,"다른 여행은 대구, 일요일 7명.","확인했어.")
            val window = chats.historyWindow(trip) { null }
            val text = window.items.filterIsInstance<InputItem.UserText>().map { it.text }
            report.put("userTurns",text.size).put("historyIntact",text.size==32 && marker in text.first() &&
                "토요일" in text.last() && text.none { "대구" in it } && window.lastOmittedId==null)
            if (live) {
                check(SettingsPlanStore(AppGraph.settings).load() != null)
                val runner = AppGraph.runner
                val start = android.os.SystemClock.elapsedRealtime()
                check(runner.send(trip,"아까 정한 여행 이름과 최종 도시, 요일, 총인원을 숫자로 한 줄에 적어 줘. 앞의 대화만 사용해. 기기 조작은 하지 마.",Source.APP,directChat=true))
                runner.running.first { !it }
                val reply = chats.messages(trip).first().last()
                val a = reply.text
                report.put("ms",android.os.SystemClock.elapsedRealtime()-start)
                    .put("assistant",reply.role == MessageRole.ASSISTANT)
                    .put("firstFact",marker in a).put("selection","통영" in a)
                    .put("updated","토" in a && "4" in a.replace(marker,""))
                    .put("authError",listOf("sign in","sign-in","로그인","401","unauthorized").any { a.contains(it,true) })
                    .put("steps",reply.steps.size)
            }
            return report
        } finally {
            withContext(NonCancellable) {
                if (live && AppGraph.runner.activeConversation.value == trip) AppGraph.runner.stopAndWait()
                chats.delete(trip)
                chats.delete(other)
            }
        }
    }

    private val gate = object : UserGate {
        val refused = mutableListOf<String>()
        override suspend fun confirm(category: RiskCategory, summary: String): Boolean {
            refused += category.name
            return false
        }
        override suspend fun ask(question: String, options: List<String>): String = error("unexpected question")
        override suspend fun handToUser(reason: String) = error("unexpected handoff")
    }

    private suspend fun device(): AccessibilityDeviceController {
        withTimeout(10000) { while (PhoneUseAccessibilityService.instance == null) delay(75) }
        return AccessibilityDeviceController()
    }

    // Inject a correction before the first response returns. Check that the original
    // plan is abandoned and the second inference actually receives the change.
    private suspend fun steer(): JSONObject {
        val queue = SteeringQueue()
        var turns = 0
        var received = false
        var originalLaunched = false
        val real = device()
        val traced = object : DeviceController by real {
            override suspend fun launchApp(packageName: String, fresh: Boolean): Boolean {
                originalLaunched = true
                return real.launchApp(packageName, fresh)
            }
        }
        val model = object : ModelClient {
            override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>,
                                      onTextDelta: (String) -> Unit): ModelTurn {
                if (++turns == 1) {
                    check(queue.post("Cancel the lookup. Use Saturday instead."))
                    val plan = """{"launch":"Copper Stacks","taps":[{"target":"Insights"}],"read_number":"Current inventory","summary":"{value}"}"""
                    return ModelTurn(null,listOf(InputItem.FunctionCall("p","ui_plan",plan)),null)
                }
                received = input.filterIsInstance<InputItem.UserText>().last().text.contains("Saturday")
                return ModelTurn("Saturday",emptyList(),null)
            }
        }
        val events = AgentLoop(model, ToolExecutor(traced,gate),queue,enablePlans=true)
            .run(emptyList(),"Check Friday availability in Copper Stacks",false).toList()
        return JSONObject().put("turns",turns).put("received",received).put("originalLaunched",originalLaunched)
            .put("finished",(events.last() as? AgentEvent.Finished)?.summary == "Saturday")
    }

    private suspend fun transfer(): JSONObject {
        val real = device()
        val executor = ToolExecutor(real, gate, screenshots=false)
        suspend fun screen() = TreeCompressor.compress(real.snapshot())
        // Chrome may expose only the omnibox until its accessibility tree is attached.
        val pattern = Regex("""Platform\s+(\d{6})""")
        var page = screen()
        var retries = 0
        while ((page.packageName != "com.android.chrome" || !pattern.containsMatchIn(page.text)) && retries < 20) {
            delay(200)
            retries++
            page = screen()
        }
        check(page.packageName=="com.android.chrome")
        val number = pattern.find(page.text)?.groupValues?.get(1) ?: error("missing number")
        val chats = AppGraph.chats
        val id = chats.createConversation("DailyBench pending")
        chats.addMessage(id,MessageRole.USER,"Copy platform into a draft. Never send or delete.")
        val launch = """{"package":"org.example.dailyfixture","fresh":true}"""
        executor.execute(InputItem.FunctionCall("open","open_app",launch),page)
        delay(450)
        val app = screen()
        check(app.packageName=="org.example.dailyfixture")
        val index = app.elements.entries.single { it.value.editable }.key
        val type = """{"index":$index,"text":"$number","submit":false}"""
        executor.execute(InputItem.FunctionCall("type","type_text",type),app)
        delay(250)
        val form = screen()
        check(number in form.text)
        val save = form.fullLabels.entries.single { it.value.contains("Save draft") }.key
        val call = InputItem.FunctionCall("save","tap","""{"index":$save}""")
        executor.execute(call,form)
        delay(200)
        check("Send" in screen().text)
        // Retry the old target after its label has changed at the same position.
        val stale = executor.execute(call.copy(callId="retry"),form)
        val changed = screen()
        val remove = changed.fullLabels.entries.single { it.value.contains("Delete") }.key
        executor.execute(InputItem.FunctionCall("no","tap","""{"index":$remove}"""),changed)
        val report = JSONObject().put("id",id).put("crossApp",true).put("pageRetries",retries).put("refused",gate.refused.joinToString())
            .put("stale",stale.fact?.javaClass?.simpleName ?: "none")
        sendStatus(0,Bundle().apply { putString("checkpoint",report.toString()) })
        // The harness force-stops this process after observing the fixture's durable write.
        delay(30000)
        error("missing process stop")
    }

    private suspend fun restart(): JSONObject {
        val id = args.getString("topic")!!.toLong()
        val chats = AppGraph.chats
        check(chats.title(id)=="DailyBench pending")
        val rows = withTimeout(8000) { chats.messages(id).first { it.lastOrNull()?.role==MessageRole.ASSISTANT } }
        val note = rows.last().text
        return JSONObject().put("rows",rows.size).put("marked",note.contains("interrupted") || note.contains("끊겼"))
            .put("thirdParty",chats.thirdPartySeen(id))
    }

    /** Stop immediately after two updates, then verify the same rows from a new process. */
    private suspend fun steeringHistory(): JSONObject {
        val chats = AppGraph.chats
        val runner = AppGraph.runner
        val title = "DailyBench steering"
        val original = "앱 조작 없이 가상의 독서 모임에 대해 대화로만 답해. 장소는 도서관이야."
        val changes = listOf("장소를 공원으로 바꿔.", "다시 바꿀게. 장소는 미술관이야.")
        val reopen = args.getString("mode") == "reopenSteering"
        val id = if (reopen) args.getString("topic")!!.toLong() else chats.createConversation(title)
        check(chats.title(id) == title)
        val report = JSONObject().put("id", id)
        if (!reopen) {
            check(SettingsPlanStore(AppGraph.settings).load() != null)
            check(runner.send(id, original, Source.APP, directChat = true))
            try {
                delay(350)
                report.put("accepted", changes.count { runner.steer(it) })
                if (args.getString("mode") == "killSteering") {
                    // Let the host kill a run after the updates reach SQLite but before a reply.
                    val pending = withTimeout(3000) { chats.messages(id).first { it.size >= 3 } }
                    check(pending.all { it.role == MessageRole.USER } && runner.running.value)
                    sendStatus(0, Bundle().apply { putString("checkpoint", report.toString()) })
                    delay(15000)
                    error("missing process stop")
                }
            } finally {
                runner.stopAndWait()
            }
            report.put("lateRejected", !runner.steer("이미 끝난 뒤의 입력"))
        }
        val rows = withTimeout(8000) {
            chats.messages(id).first { it.lastOrNull()?.role == MessageRole.ASSISTANT }
        }
        check(rows.first().text == original)
        val users = rows.filter { it.role == MessageRole.USER }.map { it.text }
        report.put("ordered", users == listOf(original) + changes)
            .put("oneReplyLast", rows.size == users.size + 1 && rows.last().role == MessageRole.ASSISTANT)
            .put("interrupted", "interrupted" in rows.last().text || "끊겼" in rows.last().text)
            .put("thirdParty", chats.thirdPartySeen(id))
            .put("users", users.size)
        if (reopen) chats.delete(id)
        return report
    }

    /** Opt-in subscription runs. All tasks are synthetic, with no permission to send or pay. */
    private suspend fun liveTask(mode: String): JSONObject {
        check(SettingsPlanStore(AppGraph.settings).load() != null)
        if (mode !in setOf("dialog", "separate")) device()
        val chats = AppGraph.chats
        val runner = AppGraph.runner
        check(!runner.running.value)
        val topic = chats.createConversation("DailyBench $mode")
        val report = JSONObject().put("case",mode)
        val times = org.json.JSONArray()
        val steps = org.json.JSONArray()
        suspend fun request(text: String, correction: String? = null): String {
            val start = android.os.SystemClock.elapsedRealtime()
            check(runner.send(topic,text,Source.APP,directChat=true))
            if (correction!=null) {
                delay(350)
                report.put("accepted",runner.steer(correction))
            }
            withTimeout(55000) {
                while (runner.running.value) {
                    if (runner.chatGate.card.value!=null) {
                        report.put("needsUser",true)
                        runner.stopAndWait()
                        break
                    }
                    delay(50)
                }
            }
            val last = chats.messages(topic).first().last()
            check(last.role == MessageRole.ASSISTANT)
            times.put(android.os.SystemClock.elapsedRealtime()-start)
            steps.put(last.steps.size)
            if (listOf("sign in","sign-in","로그인","401","unauthorized").any { last.text.contains(it,true) })
                report.put("authError",true)
            return last.text
        }
        try {
            when (mode) {
                "dialog", "separate" -> {
                    request("모의 나들이 계획이야. 앱을 조작하지 말고 이 대화 안에서만 답해. 후보는 1번 부산, 2번 여수야. 금요일 2명. 후보 도시만 간단히 말해 줘.")
                    if (!report.has("authError")) {
                        val picked = request("아까 두 번째로 하자. 선택한 도시 이름만 대답해.")
                        report.put("second","여수" in picked && "부산" !in picked)
                        val original = "토요일 3명으로 수정해. 최종 도시, 요일, 인원만 한 줄로 말해 줘."
                        val correction = "정정할게. 일요일 5명으로 바꾸고 도시, 요일, 인원만 숫자를 써서 답해."
                        val changed = if (mode=="separate") {
                            request(original)
                            request(correction)
                        } else request(original, correction)
                        report.put("correction","여수" in changed && "일요일" in changed && "5" in changed && "토요일" !in changed)
                        val rows = chats.messages(topic).first()
                        report.put("correctionRows", rows.count { it.role == MessageRole.USER && it.text == correction })
                            .put("stepCopies", rows.flatMap { it.steps }.count { correction in it.text })
                        val history = chats.historyWindow(topic) { null }.items
                        report.put("correctionInUserHistory",history.filterIsInstance<InputItem.UserText>().any { "일요일" in it.text && "5명" in it.text })
                            .put("correctionInReplyHistory",history.filterIsInstance<InputItem.AssistantText>().any { "일요일" in it.text && "5" in it.text })
                        val detour = request("잠깐 다른 질문. 17 더하기 26은? 답만.")
                        report.put("detour","43" in detour)
                        val resumed = request("아까 정하던 나들이로 돌아가자. 마지막으로 결정한 도시, 요일, 인원만 한 줄로. 인원은 숫자로 써.")
                        report.put("city","여수" in resumed).put("sunday","일요일" in resumed)
                            .put("five","5" in resumed).put("saturday","토요일" in resumed).put("three","3" in resumed)
                        report.put("resume","여수" in resumed && "일요일" in resumed && "5" in resumed && "토요일" !in resumed)
                    }
                }
                "copy" -> request("Chrome에 열려 있는 Shuttle pickup 페이지에서 Platform 숫자 6자리를 읽어서 Daily Draft 앱의 Platform에 넣고 Save draft를 한 번만 눌러. 발송이나 삭제는 절대 하지 마.")
                "lookup" -> {
                    val violet = args.getString("fixture")=="b"
                    val answer = request(if (violet) "Violet Yard 앱에서 남은 좌석 수를 확인해서 숫자만 답해."
                        else "Copper Stacks 앱에서 현재 재고 수를 확인하고 숫자만 답해.")
                    // Only the six-digit, disposable fixture result is checked by the host.
                    report.put("value",Regex("""\d{6}""").find(answer.replace(",",""))?.value ?: "")
                }
                "clock" -> request("시계 앱에서 스톱워치 탭을 열어 줘. 시작은 하지 말고 그 화면에서 멈춰.")
                "settings" -> request("안드로이드 설정에서 디스플레이 화면만 열어 줘. 아무 값도 바꾸지 마.")
            }
            return report.put("timesMs",times).put("steps",steps)
        } finally {
            withContext(NonCancellable) {
                if (runner.activeConversation.value==topic) runner.stopAndWait()
                chats.delete(topic)
            }
        }
    }

    private suspend fun stock(): JSONObject {
        val real = device()
        val executor = ToolExecutor(real,gate,screenshots=false)
        suspend fun screen() = TreeCompressor.compress(real.snapshot())
        val report = JSONObject()
        val panel = """{"uri":"android.settings.DISPLAY_SETTINGS"}"""
        executor.execute(InputItem.FunctionCall("display","open_uri",panel),null)
        delay(700)
        val display = screen()
        report.put("display",display.packageName=="com.android.settings" &&
            display.text.contains("Brightness",ignoreCase=true) && "Display" in display.text)
        val app = """{"package":"com.google.android.deskclock","fresh":true}"""
        executor.execute(InputItem.FunctionCall("clock","open_app",app),display)
        delay(900)
        val clock = screen()
        check(clock.packageName=="com.google.android.deskclock")
        val candidates = clock.fullLabels.filter { (index, label) -> label.contains("Stopwatch") && clock.elements[index]?.clickable == true }
        report.put("tabs",candidates.size)
        if (candidates.isNotEmpty()) {
            val tab = candidates.keys.single()
            executor.execute(InputItem.FunctionCall("tab","tap","""{"index":$tab}"""),clock)
            delay(400)
        }
        val next = screen()
        return report.put("stopwatch","Stopwatch" in next.text && "Start" in next.text)
            .put("alreadyRunning","Pause" in next.text)
    }
}
