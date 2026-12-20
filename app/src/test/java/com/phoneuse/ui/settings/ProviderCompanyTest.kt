package com.phoneuse.ui.settings

import com.phoneuse.app.AuthMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderCompanyTest {
    @Test
    fun everyModeBelongsToExactlyOneCompany() {
        val grouped = ProviderCompany.entries.flatMap { it.modes }
        assertEquals(AuthMode.entries.toSet(), grouped.toSet())
        assertEquals(grouped.size, grouped.toSet().size)
    }

    @Test
    fun openAiOffersPlanAndKeyOthersOnlyKeys() {
        assertEquals(listOf(AuthMode.CHATGPT, AuthMode.API_KEY), ProviderCompany.OPENAI.modes)
        assertEquals(ProviderCompany.OPENAI, ProviderCompany.of(AuthMode.API_KEY))
        for (c in listOf(ProviderCompany.ANTHROPIC, ProviderCompany.GOOGLE, ProviderCompany.XAI)) {
            assertEquals(ConnectMethod.API_KEY, connectMethod(c.modes.single()))
        }
        // No subscription sign-in for Claude or Gemini: their terms forbid it, and the list says so.
        assertNotNull(ProviderCompany.ANTHROPIC.noPlanNote)
        assertNotNull(ProviderCompany.GOOGLE.noPlanNote)
        assertNull(ProviderCompany.OPENAI.noPlanNote)
    }
}
