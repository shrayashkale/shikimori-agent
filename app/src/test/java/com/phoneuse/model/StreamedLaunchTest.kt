package com.phoneuse.model

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class StreamedLaunchTest {
    private val hits = mutableListOf<StreamedLaunch>()
    private val decoder = StreamedLaunch.Decoder(LaunchObserver { hits.add(it) })
    private fun item(name: String = "ui_plan") = buildJsonObject {
        put("type", "function_call")
        put("id", "item")
        put("call_id", "call")
        put("name", name)
    }
    private fun delta(text: String, id: String = "item") = buildJsonObject {
        put("item_id", id)
        put("delta", text)
    }

    @Test fun splitLauncherTokenWaitsForDelimiterAndEmitsOnce() {
        decoder.item(item())
        decoder.append(delta("""{"launch":"다른 앱"}""", "wrong"))
        decoder.append(delta("""{"laun"""))
        decoder.append(delta("""ch":"한글 앱""""))
        assertTrue(hits.isEmpty())
        decoder.append(delta(","))
        decoder.append(delta(""""taps":[]}"""))
        assertEquals(listOf(StreamedLaunch("call", "한글 앱")), hits)
    }

    @Test fun noLaunchFromOrdinaryArgumentsTextOrOtherTools() {
        for (value in listOf("""{"app":"Library","launch":"Library"}""", """{"taps":[{"launch":"Library"}]}""",
            """{"launch":"unfinished""", """{"launch":"escaped\ntext"}""", """{"launch":false}""")) {
            val d = StreamedLaunch.Decoder(LaunchObserver { hits.add(it) })
            d.item(item())
            d.append(delta(value))
        }
        decoder.item(item("other"))
        decoder.append(delta("""{"launch":"Library"}"""))
        assertTrue(hits.isEmpty())
    }

    @Test fun neverSelectAnInterleavedFunction() {
        decoder.item(item())
        decoder.item(item("other"))
        decoder.append(delta("""{"launch":"Library"}"""))
        assertTrue(hits.isEmpty())
    }

    @Test fun onlyAStandaloneSettingsActionCanCommit() {
        for (s in listOf("android.settings.SETTINGS:foo", "android.settings.FOO", "vendor.TEST_SETTINGS", "https://x")) {
            val d = StreamedLaunch.Decoder(LaunchObserver { hits.add(it) })
            d.item(item())
            d.append(delta("""{"panel":"$s","taps":[]}"""))
        }
        decoder.item(item())
        decoder.append(delta("""{"panel":"android.settings.SOUND_SETTINGS""""))
        assertTrue(hits.isEmpty())
        decoder.append(delta(","))
        assertEquals(listOf(StreamedLaunch("call", "android.settings.SOUND_SETTINGS", true)), hits)
    }
}
