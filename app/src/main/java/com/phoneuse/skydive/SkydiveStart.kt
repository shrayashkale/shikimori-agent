package com.phoneuse.skydive

import com.phoneuse.i18n.tr

/**
 * The request stored when a Skydive session starts without a typed goal (the user speaks to it). The chat shows it as a
 * quiet event line, not as something the user wrote. Earlier versions stored "말로 지시할게요", shown the same way.
 */
object SkydiveStart {
    private const val EN = "Skydive started"
    private const val KO = "Skydive 시작"
    private val known = setOf(EN, KO, "I'll say what to do", "말로 지시할게요")

    fun text(): String = tr(EN, KO)

    /** True for the stored start line, in any language this app wrote it. */
    fun isStart(text: String): Boolean = text.trim() in known
}
