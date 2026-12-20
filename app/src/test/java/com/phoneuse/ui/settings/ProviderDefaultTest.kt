package com.phoneuse.ui.settings

import com.phoneuse.app.AuthMode
import com.phoneuse.i18n.tr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderDefaultTest {
    private fun all(vararg on: ProviderState): List<ProviderState> =
        PROVIDER_ORDER.map { m -> on.firstOrNull { it.mode == m } ?: ProviderState(m, connected = false) }

    @Test fun removingTheDefaultMovesToTheFirstOtherProviderThatCanRun() {
        val providers = all(
            ProviderState(AuthMode.CHATGPT, connected = true, model = "gpt"),
            ProviderState(AuthMode.GEMINI, connected = true, model = "gemini"),
            ProviderState(AuthMode.GROK, connected = true, model = "grok"),
        )
        assertEquals(AuthMode.GEMINI, nextDefault(providers, AuthMode.CHATGPT))
        assertEquals(AuthMode.CHATGPT, nextDefault(providers, AuthMode.GEMINI))
    }

    @Test fun aSignInWithoutPlanUseOrAServerWithoutModelIsSkipped() {
        val providers = all(
            ProviderState(AuthMode.CHATGPT, connected = true, needsPlanConsent = true),
            ProviderState(AuthMode.CLAUDE, connected = true, model = "claude"),
            ProviderState(AuthMode.COMPATIBLE, connected = true, model = ""),
        )
        assertEquals(null, nextDefault(providers, AuthMode.CLAUDE))
        assertFalse(canRun(providers.first { it.mode == AuthMode.COMPATIBLE }))
        assertTrue(canRun(ProviderState(AuthMode.COMPATIBLE, connected = true, model = "llama")))
    }

    @Test fun nothingElseConnectedLeavesNoReplacement() {
        assertNull(nextDefault(all(ProviderState(AuthMode.CLAUDE, connected = true, model = "c")), AuthMode.CLAUDE))
    }

    @Test fun chatGptIsReadyOnlyWithPlanUseAllowed() {
        assertTrue(AccountInfo(mode = AuthMode.CHATGPT, chatGptSignedIn = true, planEnabled = true).ready)
        assertFalse(AccountInfo(mode = AuthMode.CHATGPT, chatGptSignedIn = true, planEnabled = false).ready)
        assertFalse(AccountInfo(mode = AuthMode.CHATGPT, chatGptSignedIn = false, planEnabled = false).ready)
        assertTrue(AccountInfo(mode = AuthMode.CLAUDE, hasApiKey = true).ready)
    }

    @Test fun openAiKeyTitleSaysApiOnce() {
        assertEquals("OpenAI" + tr(" API key", " API 키"), StoredCredential.Key(AuthMode.API_KEY, "").title)
        assertEquals("Claude" + tr(" API key", " API 키"), StoredCredential.Key(AuthMode.CLAUDE, "").title)
    }

    @Test fun searchHidesWebSearchAndFastWhereTheDefaultHasNone() {
        val gemini = SettingsIndex.available(AuthMode.GEMINI).map { it.id }
        assertFalse("model.web" in gemini)
        assertFalse("model.fast" in gemini)
        val chatGpt = SettingsIndex.available(AuthMode.CHATGPT).map { it.id }
        assertTrue("model.web" in chatGpt && "model.fast" in chatGpt)
        assertTrue(SettingsIndex.search("fast", SettingsIndex.available(AuthMode.API_KEY)).any { it.id == "model.fast" })
        assertFalse("model.fast" in SettingsIndex.available(AuthMode.CLAUDE).map { it.id })
        assertTrue("model.web" in SettingsIndex.available(AuthMode.CLAUDE).map { it.id })
    }
}
