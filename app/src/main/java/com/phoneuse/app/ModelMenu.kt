package com.phoneuse.app

/**
 * One choice under a provider in the model sheet: "자동" ([model] null, following [shows], the newest supported) or
 * one model id. [selected] marks the one tasks use now, which only the provider in use can have.
 */
data class ModelOption(val model: String?, val shows: String, val selected: Boolean, val recommended: Boolean = false) {
    val auto: Boolean get() = model == null
}

/** How the model sheet and the connect flow list a provider's models. Pure, so the choice rules are testable. */
object ModelMenu {
    /** "자동" applies where a provider has a model the app knows to follow; an OpenAI-compatible server has none. */
    fun autoSupported(mode: AuthMode): Boolean = mode != AuthMode.COMPATIBLE

    /**
     * The models of [mode] in the order they are offered: the automatic one first, then the app's presets the
     * provider still lists, then the rest of its own list ([listed], else the presets). A pinned model the list no
     * longer holds stays, so the current choice is always visible.
     */
    fun catalog(mode: AuthMode, listed: List<String>, automatic: String, pin: String?): List<String> {
        val presets = ModelProviders.presets(mode)
        val source = listed.filter { it.isNotBlank() }.ifEmpty { presets }
        val ordered = listOf(automatic).filter { it.isNotBlank() && it in source } +
            presets.filter { it in source } + source
        return (ordered + listOfNotNull(pin?.takeIf { it.isNotBlank() })).distinct()
    }

    /**
     * The rows under [mode]: "자동" (where supported), then [catalog]. [inUse]: [mode] is the AI tasks use now.
     * [pin] is its pinned model (null = automatic); [automatic] what automatic resolves to.
     */
    fun options(mode: AuthMode, listed: List<String>, automatic: String, pin: String?, inUse: Boolean): List<ModelOption> {
        val auto = autoSupported(mode)
        // Without "자동", the model in use is the pin or the server's one listed model.
        val current = if (auto) pin else pin ?: automatic.takeIf { it.isNotBlank() }
        return buildList {
            if (auto) add(ModelOption(null, automatic, selected = inUse && pin == null, recommended = true))
            for (id in catalog(mode, listed, automatic, pin)) add(ModelOption(id, id, selected = inUse && id == current))
        }
    }

    /**
     * What a newly connected provider starts on: "자동" where supported, else the server's model when it lists just
     * one; null [ModelOption] = nothing to preselect (the user picks).
     */
    fun recommended(options: List<ModelOption>): ModelOption? =
        options.firstOrNull { it.auto } ?: options.singleOrNull()

    /** The number of rows a provider shows before "더 보기": enough for the usual picks without a long scroll. */
    const val FOLDED = 5

    /** The rows shown folded: the first [FOLDED], plus the selected one wherever it is in the list. */
    fun folded(options: List<ModelOption>): List<ModelOption> {
        val head = options.take(FOLDED)
        val chosen = options.firstOrNull { it.selected }
        return if (chosen == null || chosen in head) head else head + chosen
    }
}
