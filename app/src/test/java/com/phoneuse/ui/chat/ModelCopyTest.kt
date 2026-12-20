package com.phoneuse.ui.chat

import com.phoneuse.i18n.Lang
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelCopyTest {
    private val saved = Lang.korean

    @After
    fun restore() {
        Lang.korean = saved
    }

    @Test
    fun modelSettingsUseTheREADMETerms() {
        Lang.korean = true
        assertEquals("Fast 모드", FAST_MODE_LABEL)
        Lang.korean = false
        assertEquals("Fast mode", FAST_MODE_LABEL)
    }
}
