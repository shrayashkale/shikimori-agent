package com.phoneuse.agent

import com.phoneuse.screen.CompressedScreen
import com.phoneuse.screen.UiNode

/** A single plan step can explore one identified native list. No user text or global state. */
internal class ListSearch private constructor(private val list: UiNode, private val origin: String, start: CompressedScreen) {
    private data class Row(val role: String?, val id: String?, val label: String)
    private data class Viewport(val rows: List<Row>, val above: Boolean, val below: Boolean)
    private data class Move(val page: Viewport, val direction: String)

    private val visited = mutableSetOf<Move>()
    private val mayReverse = list.moreBefore && list.moreAfter
    var direction = if (list.moreAfter) "down" else "up"
        private set

    private fun UiNode.underList() =
        windowId == list.windowId && path.size > list.path.size && path.take(list.path.size) == list.path

    private fun headings(s: CompressedScreen) = s.elements.mapNotNull { (id, node) ->
        if (node.windowId == list.windowId && node.heading && !node.underList() &&
            node.visibleToUser && !node.covered) node.path to s.fullLabels[id] else null
    }
    private val originalHeadings = headings(start)

    fun ownsWindows(roots: List<UiNode>) = roots.isNotEmpty() && roots.all { it.windowId == list.windowId }

    private fun current(s: CompressedScreen): Map.Entry<Int, UiNode>? {
        if (s.packageName != origin || !usable(s) || headings(s) != originalHeadings) return null
        return container(s)?.takeIf { (_, n) ->
            n.windowId == list.windowId && n.path == list.path &&
                n.viewId == list.viewId && n.className == list.className
        }
    }

    // Never count clocks outside the list, animation offsets, or recycled child indices as progress.
    private fun viewport(s: CompressedScreen): Viewport? {
        val root = current(s)?.value ?: return null
        val rows = s.elements.mapNotNull { (id, n) ->
            if (!n.underList() || !n.visibleToUser || n.covered || !n.bounds.intersects(root.bounds)) null
            else Row(n.className, n.viewId, s.fullLabels[id].orEmpty())
        }
        return Viewport(rows, root.moreBefore, root.moreAfter)
    }

    fun contains(s: CompressedScreen, index: Int): Boolean {
        val root = current(s)?.value ?: return false
        val n = s.elements[index] ?: return false
        return n.underList() && n.bounds.intersects(root.bounds)
    }

    fun stillHere(s: CompressedScreen) = current(s) != null
    fun progressed(before: CompressedScreen, now: CompressedScreen): Boolean {
        val past = viewport(before) ?: return false
        val fresh = viewport(now) ?: return false
        return fresh.rows.isNotEmpty() && past != fresh
    }

    /** Choose once. Settle callbacks and dispatch-time reads must never mutate the search cursor. */
    fun next(s: CompressedScreen): Int? {
        val page = viewport(s) ?: return null
        if (direction == "down" && !page.below && mayReverse) direction = "up"
        if (direction == "up" && !page.above || direction == "down" && !page.below) return null
        if (!visited.add(Move(page, direction))) return null
        return current(s)?.key
    }

    fun revalidate(before: CompressedScreen, now: CompressedScreen): Int? {
        val page = viewport(now) ?: return null
        if (page != viewport(before)) return null
        return current(now)?.key
    }

    companion object {
        private fun usable(s: CompressedScreen) = !s.captureBlocked && s.elements.values.none {
            it.password || it.editable || it.className == "android.webkit.WebView"
        }

        private fun container(s: CompressedScreen): Map.Entry<Int, UiNode>? {
            val lists = s.elements.filterValues { n ->
                n.scrollable && !n.horizontal && n.enabled && n.visibleToUser && !n.covered &&
                    !n.bounds.isEmpty && n.uncovered == null && !n.hasRange
            }
            val deepest = lists.entries.maxByOrNull { it.value.path.size } ?: return null
            val n = deepest.value
            if (lists.any { (id, other) -> id != deepest.key && (other.windowId != n.windowId ||
                    other.path.size >= n.path.size || n.path.take(other.path.size) != other.path) }) return null
            return deepest
        }

        fun begin(s: CompressedScreen): ListSearch? {
            val pkg = s.packageName ?: return null
            if (!usable(s)) return null
            val node = container(s)?.value?.takeIf { it.moreAfter || it.moreBefore } ?: return null
            return ListSearch(node, pkg, s)
        }
    }
}
