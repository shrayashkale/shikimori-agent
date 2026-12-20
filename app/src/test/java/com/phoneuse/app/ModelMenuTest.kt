package com.phoneuse.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.phoneuse.security.SecretBox
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The model sheet's rows and its one-tap switch of AI and model, and the detail options it no longer has. */
class ModelMenuTest {
    private class MemoryPrefs : DataStore<Preferences> {
        val state = MutableStateFlow(emptyPreferences())
        private val lock = Mutex()
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            lock.withLock { transform(state.value).also { state.value = it } }
    }

    private val box = object : SecretBox {
        override fun seal(plain: String) = plain
        override fun open(sealed: String): String? = sealed
    }
    private val prefs = MemoryPrefs()
    private val settings = SettingsStore(prefs, box)

    @Test fun autoComesFirstAndIsCheckedOnlyForTheAiInUse() {
        val listed = listOf("gpt-6-luna", "gpt-6.3-astra", "gpt-6.2-sol")
        val inUse = ModelMenu.options(AuthMode.CHATGPT, listed, "gpt-6.3-astra", pin = null, inUse = true)
        assertTrue(inUse.first().auto)
        assertTrue(inUse.first().recommended)
        assertEquals("gpt-6.3-astra", inUse.first().shows)
        assertEquals(listOf(true), inUse.filter { it.selected }.map { it.auto })
        // The automatic model leads the list, then the presets the provider still has, then the rest.
        assertEquals(listOf("gpt-6.3-astra", "gpt-6.2-sol", "gpt-6-luna"), inUse.drop(1).map { it.model })

        val other = ModelMenu.options(AuthMode.CHATGPT, listed, "gpt-6.3-astra", pin = null, inUse = false)
        assertTrue(other.none { it.selected })
    }

    @Test fun aPinnedModelIsCheckedAndStaysVisibleWhenTheListDropsIt() {
        val options = ModelMenu.options(AuthMode.CLAUDE, listOf("claude-opus-5-5"), "claude-opus-5-5", pin = "claude-old-1", inUse = true)
        assertEquals("claude-old-1", options.single { it.selected }.model)
        assertFalse(options.first().selected)
    }

    @Test fun aServerHasNoAutoAndItsOneModelIsTheCurrentChoice() {
        val one = ModelMenu.options(AuthMode.COMPATIBLE, listOf("llama-4"), "llama-4", pin = null, inUse = true)
        assertTrue(one.none { it.auto })
        assertEquals("llama-4", one.single { it.selected }.model)
        assertEquals("llama-4", ModelMenu.recommended(one)?.model)

        val many = ModelMenu.options(AuthMode.COMPATIBLE, listOf("a", "b"), "", pin = null, inUse = true)
        assertTrue(many.none { it.selected })
        assertNull(ModelMenu.recommended(many))
    }

    @Test fun withoutAListThePresetsAreOffered() {
        val options = ModelMenu.options(AuthMode.CLAUDE, emptyList(), ModelProviders.defaultModel(AuthMode.CLAUDE), pin = null, inUse = false)
        assertEquals(ModelProviders.presets(AuthMode.CLAUDE).toSet(), options.mapNotNull { it.model }.toSet())
        assertTrue(ModelMenu.recommended(options)!!.auto)
    }

    @Test fun foldingKeepsTheCheckedRowInView() {
        val ids = (1..12).map { "m-$it" }
        val options = ModelMenu.options(AuthMode.COMPATIBLE, ids, "", pin = "m-11", inUse = true)
        val folded = ModelMenu.folded(options)
        assertEquals(ModelMenu.FOLDED + 1, folded.size)
        assertEquals("m-11", folded.last().model)
        assertEquals(ModelMenu.FOLDED, ModelMenu.folded(ModelMenu.options(AuthMode.COMPATIBLE, ids, "", pin = "m-2", inUse = true)).size)
    }

    @Test fun oneTapSwitchesAiAndModelTogether() = runBlocking {
        settings.setAuthMode(AuthMode.CHATGPT)
        settings.setModel("gpt-6.2-sol", AuthMode.CHATGPT)
        settings.useModel(AuthMode.CLAUDE, "claude-opus-5-5")
        val picked = settings.modelSelection()
        assertEquals(AuthMode.CLAUDE, picked.mode)
        assertEquals("claude-opus-5-5", picked.main)
        // The other AI keeps its own pick for when it is chosen again.
        assertEquals("gpt-6.2-sol", settings.modelFor(AuthMode.CHATGPT).first())

        settings.useModel(AuthMode.CHATGPT, null)
        assertEquals(AuthMode.CHATGPT, settings.authMode.first())
        assertTrue(settings.modelAuto.first())
        assertEquals("claude-opus-5-5", settings.modelFor(AuthMode.CLAUDE).first())
    }

    @Test fun theRemovedDetailOptionsAreDroppedAndTheRestStays() = runBlocking {
        prefs.edit {
            it[stringPreferencesKey("reasoning_effort")] = "HIGH"
            it[booleanPreferencesKey("helper_model")] = false
            it[booleanPreferencesKey("routine_light_model")] = true
        }
        settings.setFastMode(false)
        settings.useModel(AuthMode.GEMINI, "gemini-x")

        settings.dropRetiredPrefs()

        val after = prefs.state.value
        for (name in listOf("reasoning_effort", "helper_model", "routine_light_model")) {
            assertTrue(name, after.asMap().keys.none { it.name == name })
        }
        assertFalse(settings.fastMode.first())
        assertEquals(AuthMode.GEMINI, settings.authMode.first())
        assertEquals("gemini-x", settings.model.first())
    }
}
