package com.phoneuse.agent

import com.phoneuse.i18n.tr
import com.phoneuse.model.InputItem
import com.phoneuse.model.ToolSpec
import com.phoneuse.screen.CompressedScreen
import com.phoneuse.screen.UiNode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URI

/** A model-specified set of postconditions for an initially blank, single-screen
 * form. No arbitrary taps, submit, Enter, replacement of existing values or retries. */
@Serializable
internal data class FormPlan(
    val app: String, val uri: String, val entries: List<Entry> = emptyList(),
    val select: List<String> = emptyList(), val summary: String,
) {
    @Serializable data class Entry(val label: String, val text: String)
    private data class Field(val label: String, val text: String?)
    private val fields get() = entries.map { Field(it.label, it.text) } + select.map { Field(it, null) }

    companion object {
        const val NAME = "form_plan"
        val spec = ToolSpec(NAME, "Fill an explicitly named public HTTPS form in one call. Only blank plain text fields and checkboxes or radio buttons. Never submit or handle secrets. Finish after verifying all values.",
            schema(listOf("app", "uri", "summary"), mapOf(
                "app" to str("Browser name or package"),
                "uri" to str("Exact HTTPS URL supplied by user"),
                "entries" to arr(obj("label" to str("Exact field or individual choice label"),
                    "text" to str("Verbatim user-provided text for a blank field"),
                    required = listOf("label", "text"))),
                "select" to arr(str("Exact label"), "Only the explicitly requested choices to turn ON. All other choices must remain off, verified automatically."),
                "summary" to str("Answer if all requested values are verified. No submission."),
            )))
    }

    private fun String.key() = trim().removeSuffix(":").trim().lowercase()
    private fun valid(source: String): Boolean {
        val url = runCatching { URI(uri) }.getOrNull() ?: return false
        if (url.scheme != "https" || url.host == null || url.userInfo != null || url.rawFragment != null ||
            url.rawQuery != null || url.port != -1 || uri != url.normalize().toASCIIString() ||
            source.splitToSequence(' ', '\n', '\t', '\r').none { it == uri } ||
            select.any { !source.contains(it, ignoreCase = true) } ||
            app.isBlank() || summary.isBlank() || summary.length > 400 || fields.size !in 1..8 ||
            fields.map { it.label.key() }.distinct().size != fields.size) return false
        return fields.all { f ->
            f.label.key().isNotEmpty() && f.label.length <= 120 &&
                (f.text == null || f.text.isNotBlank() && f.text.length <= 250 && f.text in source &&
                    f.text.none(Char::isISOControl) && com.phoneuse.memory.MemorySecrets.refusal(f.text) == null)
        }
    }

    private data class Control(val path: List<Int>, val role: String?, val name: String,
                               val value: String?, val checked: Boolean)
    private data class State(val window: Int, val document: List<Int>, val address: List<Int>, val controls: List<Control>)
    private data class Page(val state: State, val ids: List<Int>)

    private fun UiNode.shown() = visibleToUser && enabled && !covered && uncovered == null && !bounds.isEmpty
    private fun UiNode.descendants(): Sequence<UiNode> = sequence {
        yield(this@descendants)
        for (child in children) yieldAll(child.descendants())
    }

    private fun inspect(s: CompressedScreen, root: UiNode): Page? {
        val doc = root.descendants().singleOrNull { it.className == "android.webkit.WebView" } ?: return null
        if (!doc.shown() || doc.moreAfter || doc.moreBefore || doc.scrollable) return null
        fun inside(n: UiNode) = n.windowId == doc.windowId && n.path.take(doc.path.size) == doc.path
        // Never accept a URL drawn by the page itself or an address still being edited.
        val location = uri.removePrefix("https://").removeSuffix("/")
        val address = s.elements.values.singleOrNull { n -> n.windowId == doc.windowId && !inside(n) && n.editable &&
            n.shown() && !n.focused && !n.password && n.text?.removePrefix("https://")?.removeSuffix("/") == location
        } ?: return null
        val nodes = doc.descendants().filter { it.editable || it.checkable }.toList()
        if (nodes.size !in 1..64 || nodes.any { !it.shown() || it.password || !doc.bounds.contains(it.bounds) }) return null
        val controls = nodes.map { n ->
            val name = if (n.editable) n.hint ?: n.contentDescription else n.text ?: n.contentDescription
            Control(n.path, n.className, name.orEmpty().key(),
                if (n.editable && !n.showingHint) n.text.orEmpty() else if (n.editable) "" else null, n.checked)
        }
        val ids = fields.map { f ->
            val i = controls.indices.singleOrNull { controls[it].name == f.label.key() } ?: return null
            val n = nodes[i]
            if (f.text != null) {
                if (!n.editable || n.checkable || n.className != "android.widget.EditText") return null
            } else if (n.editable || !n.clickable || !n.checkable ||
                n.className != "android.widget.CheckBox" && n.className != "android.widget.RadioButton") return null
            s.elements.entries.singleOrNull { it.value === n }?.key ?: return null
        }
        return Page(State(doc.windowId, doc.path, address.path, controls), ids)
    }

    suspend fun run(executor: ToolExecutor, steering: SteeringQueue, current: CompressedScreen?,
                    source: String, record: suspend (ActionFact) -> Unit): ToolResult {
        fun reject() = ToolResult("STOPPED: Invalid form plan. No edits made.", null, null, null, fact = ActionFact.Failed)
        if (!valid(source)) return reject()
        val pkg = executor.planApps().filter { it.packageName == app || it.label.equals(app, true) }
            .map { it.packageName }.distinct().singleOrNull() ?: return reject()
        val session = executor.planSession()
        fun live() = !steering.pending() && executor.planSession() == session
        fun page(s: CompressedScreen): Page? {
            if (!live() || s.packageName != pkg) return null
            val root = executor.planRoots(s, session).singleOrNull() ?: return null
            val p = inspect(s, root) ?: return null
            if (p.ids.any { executor.protectedField(s.elements.getValue(it)) }) return null
            return p
        }
        if (!live()) return reject()
        executor.trail?.reset()
        val open = buildJsonObject { put("uri", uri) }
        var last = executor.executePlanned(InputItem.FunctionCall("form", "open_uri", open.toString()), current, null,
            { page(it) != null }, record)
        var sent = 0
        fun stop(reason: String = "Form changed") = last.copy(output = "STOPPED: $reason. $sent edits dispatched. Inspect before continuing. Never repeat a possible write.\n" + last.output, finishedSummary = null)
        var screen = last.screen ?: return stop()
        if (last.fact !is ActionFact.Dispatched || !executor.stablePlanResult(screen)) return stop("Form not ready or ambiguous")
        val first = page(screen) ?: return stop()
        var expected = first.state
        // Require an empty form, so a radio action cannot silently clear an existing choice.
        if (expected.controls.any { !it.value.isNullOrEmpty() || it.checked }) return stop("Form is not blank")
        for ((i, field) in fields.withIndex()) {
            if (!live()) return stop()
            val before = expected
            val id = first.ids[i]
            val node = screen.elements[id] ?: return stop()
            val after = before.copy(controls = before.controls.map {
                if (it.path != node.path) it else it.copy(value = field.text, checked = field.text == null)
            })
            if (after == before) return stop()
            val args = buildJsonObject { put("index", id); field.text?.let { put("text", it) } }
            val action = if (field.text != null) "type_text" else "tap"
            last = executor.executePlanned(InputItem.FunctionCall("form", action, args.toString()), screen,
                check = { s -> page(s)?.takeIf { it.state == before && it.ids == first.ids }?.ids?.get(i) },
                expected = { s -> page(s)?.let { it.state == after && it.ids == first.ids } == true }, record = record)
            if (last.fact === ActionFact.Declined) return last.copy(finishedOk = false,
                finishedSummary = tr("Confirmation declined. I stopped.", "확인을 거절해 작업을 멈췄어요."))
            if (last.fact !is ActionFact.Dispatched && last.fact !is ActionFact.Checked) return stop()
            sent++
            screen = last.screen ?: return stop()
            if (!executor.stablePlanResult(screen) || page(screen)?.state != after) return stop()
            expected = after
        }
        if (sent != fields.size || !live()) return stop()
        return last.copy(output = "$sent edits verified. No submit action.", finishedSummary = summary)
    }
}
