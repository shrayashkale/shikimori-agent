package com.phoneuse.bench

import android.app.Instrumentation
import android.os.Bundle
import android.os.SystemClock
import com.phoneuse.agent.*
import com.phoneuse.chat.ChatDb
import com.phoneuse.memory.*
import com.phoneuse.model.*
import com.phoneuse.risk.RiskCategory
import com.phoneuse.service.AccessibilityDeviceController
import com.phoneuse.service.PhoneUseAccessibilityService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.toList
import org.json.JSONObject

/** Disposable emulator only. Two read-only bench/fixture/lookups apps, no credentials or network.
 * Replay the same correct proposal in both arms to measure local cost without simulating model quality. */
class OfflineNavigationBench : Instrumentation() {
    private lateinit var options: Bundle
    override fun onCreate(arguments: Bundle) {
        super.onCreate(arguments)
        options = arguments
        start()
    }

    override fun onStart() {
        val report = runCatching { runBlocking { withTimeout(15000) { measure() } } }
            .getOrElse { it.stackTraceToString().take(900) }
        finish(0, Bundle().apply { putString("report", report) })
    }

    private suspend fun measure(): String {
        check(android.os.Build.HARDWARE.startsWith("ranchu"))
        while (PhoneUseAccessibilityService.instance == null) delay(80)
        val a = options.getString("fixture") == "a"
        val pkg = "org.example.verifiedlookup" + if (a) "a" else "b"
        val name = if (a) "Copper Stacks" else "Violet Yard"
        val labels = if (a) listOf("Insights","My collection","Stock overview") else listOf("Venue","Seating","Availability")
        val field = if (a) "Current inventory" else "Seats remaining"
        val memory = options.getString("memory") == "1"
        val prefetch = options.getString("prefetch") == "1"
        val gap = options.getString("gap")!!.toLong()
        val store = SqliteMemoryStore(ChatDb.get(targetContext))
        val routes = object : AppRouteStore by store {
            override suspend fun recentNavigation() = if (memory) store.recentNavigation() else emptyList()
        }
        val gate = object : UserGate {
            override suspend fun confirm(category: RiskCategory, summary: String) = false
            override suspend fun ask(question: String, options: List<String>) = error("unexpected question")
            override suspend fun handToUser(reason: String) = error("unexpected handoff")
        }
        var hintChars = 0
        var turns = 0
        val replay = object : ModelClient {
            override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>,
                                      onTextDelta: (String) -> Unit): ModelTurn {
                check(++turns == 1)
                val hints = input.filterIsInstance<InputItem.UserText>().dropLast(1)
                hintChars = hints.sumOf { it.text.length }
                if (memory) {
                    val learned = store.recentNavigation().single { it.pkg == pkg }
                    check(learned.targets == labels && learned.numericField == field)
                    check(hints.any { it.text.contains(learned.encoded()) })
                } else check(hints.isEmpty())
                checkNotNull(currentCoroutineContext()[LaunchObserver]).accept(StreamedLaunch("p", name))
                delay(gap)
                val taps = labels.joinToString(",") { """{"target":"$it"}""" }
                val plan = """{"launch":"$name","taps":[$taps],"read_number":"$field","summary":"{value}"}"""
                return ModelTurn(null, listOf(InputItem.FunctionCall("p", "ui_plan", plan)), null)
            }
        }
        val times = mutableListOf<StepTimings>()
        val start = SystemClock.elapsedRealtime()
        val events = AgentLoop(replay, ToolExecutor(AccessibilityDeviceController(), gate), SteeringQueue(),
            appTips = { null }, routes = routes, enablePlans = true, prefetchLaunch = prefetch, onTimings = { times += it })
            .run(emptyList(), "Read the current number in $name.", false).toList()
        val elapsed = SystemClock.elapsedRealtime() - start
        val answer = (events.last() as? AgentEvent.Finished)?.summary
        val path = events.filterIsInstance<AgentEvent.DeviceTaskDone>().mapNotNull { it.navigation }.singleOrNull()
        if (path != null && answer != null && path.pkg == pkg && options.getString("seed") == "1") {
            store.add(pkg, NavigationPath.PREFIX + path.encoded().hashCode(), path.encoded())
        }
        return JSONObject().put("answer", answer ?: events.last().toString().take(120)).put("path", path?.encoded())
            .put("ms", elapsed).put("hintChars", hintChars).put("turns", turns)
            .put("verified", times.any { it.launchFrame }).put("settle", times.sumOf { it.settleMs }).toString()
    }
}
