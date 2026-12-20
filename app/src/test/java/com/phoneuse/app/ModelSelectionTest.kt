package com.phoneuse.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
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
import org.junit.Test

class ModelSelectionTest {
    private class MemoryPrefs : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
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

    @Test fun legacyChoiceSurvivesUntilEachModeChangesIt() = runBlocking {
        prefs.edit { it[stringPreferencesKey("model")] = "gpt-6.1-terra" }
        settings.setAuthMode(AuthMode.API_KEY)
        assertEquals("gpt-6.1-terra", settings.model.first())
        settings.setModelAuto(AuthMode.CHATGPT)
        assertEquals("gpt-6.1-terra", settings.model.first())
        settings.setAuthMode(AuthMode.CHATGPT)
        assertEquals(true, settings.modelAuto.first())
        settings.rememberListedModels(AuthMode.CHATGPT, listOf("gpt-6.4-sol"))
        settings.rememberListedModels(AuthMode.CHATGPT, emptyList())
        settings.rememberListedModels(AuthMode.CHATGPT, listOf("gpt-7-realtime"))
        assertEquals("gpt-6.4-sol", SettingsStore(prefs, box).model.first())
    }

    @Test fun allPicksSurviveSwitchesAndCatalogRefreshes() = runBlocking {
        for (mode in AuthMode.entries) {
            settings.setAuthMode(mode)
            settings.setModel("  picked-$mode  ", mode)
            settings.rememberListedModels(mode, listOf("gpt-8-astra"))
        }
        for (mode in AuthMode.entries) {
            settings.setAuthMode(mode)
            val reopened = SettingsStore(prefs, box)
            assertEquals("picked-$mode", reopened.model.first())
            assertEquals(false, reopened.modelAuto.first())
        }
    }

    @Test fun aLateServerResponseCannotSetAnotherServersModel() = runBlocking {
        settings.setAuthMode(AuthMode.COMPATIBLE)
        settings.saveCompatibleServer("https://one.invalid/", "first")
        settings.saveCompatibleServer("https://two.invalid/", "second")
        settings.rememberListedModels(AuthMode.COMPATIBLE, listOf("wrong"), "https://one.invalid/")
        assertEquals("", settings.model.first())
        settings.rememberListedModels(AuthMode.COMPATIBLE, listOf("right"), "https://two.invalid/")
        val snapshot = settings.modelSelection()
        settings.setAuthMode(AuthMode.CHATGPT)
        assertEquals(AuthMode.COMPATIBLE, snapshot.mode)
        assertEquals("right", snapshot.quick)
        assertEquals("https://two.invalid/", snapshot.baseUrl)
    }

    @Test fun enormousVersionsCannotBreakCatalogLoading() {
        val malformed = "gpt-999999999999999999999999-astra"
        assertEquals(null, ModelUpgrade.newestGpt(listOf(malformed)))
        assertEquals(null, ModelUpgrade.newest("gpt-6-astra", listOf(malformed)))
    }

    @Test fun returningToAServerRestoresOnlyItsModel() = runBlocking {
        settings.setAuthMode(AuthMode.COMPATIBLE)
        settings.saveCompatibleServer("https://one.invalid/", "one-key")
        settings.setModel("one-model")
        settings.saveCompatibleServer("https://two.invalid/", "two-key")
        assertEquals("", settings.model.first())
        settings.setModel("two-model")
        settings.saveCompatibleServer("https://one.invalid/", "")
        assertEquals("one-model", settings.model.first())
        assertEquals("", settings.compatibleCredentials().second)
        settings.saveCompatibleServer("https://two.invalid/", "")
        assertEquals("two-model", settings.model.first())
    }
}
