package com.phoneuse.agent

import com.phoneuse.memory.NavigationPath
import com.phoneuse.screen.CompressedScreen

/**
 * Learn a path through the menu tree from a real launch. A navigation edge is observed only when
 * the unique clicked title becomes a new non-actionable page heading. No values or siblings kept.
 */
internal class NavigationTrail {
    private var verified: NavigationPath? = null

    // These are verified structural hints only. No state, typed input, identifiers, values
    // or sibling text from the screen is copied into a plan or into storage.
    fun verifiedPath(path: NavigationPath) {
        verified = NavigationPath.decode(path.pkg, path.encoded())
    }

    private var pkg: String? = null
    private var app: String? = null
    private val path = mutableListOf<String>()
    private var previous: CompressedScreen? = null

    fun reset() {
        verified = null
        pkg = null
        app = null
        path.clear()
        previous = null
    }

    fun opened(screen: CompressedScreen?, name: String?) {
        reset()
        if (screen == null || screen.captureBlocked || name == null || !NavigationPath.title(name)) return
        pkg = screen.packageName
        app = name
        previous = screen
    }

    // Ignore animation offsets and clocks for *learning only*. Actual taps use live bounds.
    private fun CompressedScreen.menu() = elements.mapNotNull { (index, node) ->
        if (!node.clickable || node.covered || !node.visibleToUser) null
        else Triple(node.windowId, node.path, fullLabels[index])
    }

    fun tap(before: CompressedScreen?, id: Int?, after: CompressedScreen?, allowed: Boolean) {
        if (pkg == null) return
        if (!allowed || before == null || after == null || id == null || before.packageName != pkg ||
            after.packageName != pkg || before.captureBlocked || after.captureBlocked ||
            previous?.menu() != before.menu()) return reset()
        val node = before.elements[id] ?: return reset()
        if (node.checkable || node.editable || node.password || !node.visibleToUser || node.covered ||
            !node.clickable || !node.enabled || path.size >= 8) return reset()
        if (before.menu() == after.menu()) {
            previous = after
            return
        }
        val label = before.fullLabels[id] ?: return reset()
        if (!NavigationPath.title(label) || before.fullLabels.values.count { it.equals(label, true) } != 1) return reset()
        val header = after.elements.values.firstOrNull {
            it.windowId == node.windowId && it.visibleToUser && !it.covered && !it.isActionable && !it.password && !it.text.isNullOrBlank()
        }
        if (header?.text?.trim()?.equals(label, true) != true || header.windowId != node.windowId) return reset()
        path += label
        previous = after
    }

    fun result(field: String? = null): NavigationPath? {
        verified?.let { return it }
        val p = NavigationPath(pkg ?: return null, app ?: return null, path.toList(), field)
        return p.takeIf { path.isNotEmpty() && it.encoded().length <= 400 }
    }
}
