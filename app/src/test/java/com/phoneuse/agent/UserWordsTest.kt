package com.phoneuse.agent

import com.phoneuse.screen.ScreenSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What may spare a call, an alarm or a new contact its card: the model's claim, and exact values the user wrote. */
class UserWordsTest {
    private fun said(vararg words: String, trust: Boolean = true): ToolExecutor {
        val ex = ToolExecutor(
            FakeDeviceController(listOf(ScreenSnapshot("com.app", 1080, 2400, emptyList()))),
            FakeUserGate(),
            trustUserAuthorized = trust,
        )
        words.forEach(ex::userSaid)
        return ex
    }

    private val number = "01012345678"
    private val claim = Json.parseToJsonElement("""{"user_authorized":true}""") as JsonObject

    @Test
    fun theClaimCountsOnlyWhereTheUserWroteTheRequest() {
        assertTrue(said("엄마한테 전화 걸어줘").userAsked(claim))
        assertFalse(said("엄마한테 전화 걸어줘").userAsked(JsonObject(emptyMap())))
        assertFalse(said().userAsked(claim))
        assertFalse(said("엄마한테 전화 걸어줘", trust = false).userAsked(claim))
    }

    @Test
    fun aRecipientIsANumberOfItsOwn() {
        val ex = said("010-1234-5678로 전화해줘")
        assertTrue(ex.userNamed(emptyList(), number))
        assertTrue(ex.userNamed(emptyList(), "010 1234 5678"))
        assertFalse(ex.userNamed(emptyList(), "01099998888"))
        assertTrue(said("114에 전화해줘").userNamed(emptyList(), "114"))
        assertFalse(said("1145번 버스 타고 전화해줘").userNamed(emptyList(), "114"))
        assertFalse(said("전화해줘").userNamed(emptyList(), ""))
        // With its country code it is the same line.
        assertTrue(said("+82 10-1234-5678로 전화해줘").userNamed(emptyList(), number))
        // Digits spread over the message are not one number.
        assertFalse(said("12시 34분 56초에 78번 전화해줘").userNamed(emptyList(), "12345678"))
    }

    @Test
    fun aRecipientIsANameOfItsOwn() {
        val full = said("김민수한테 전화해줘")
        assertTrue(full.userNamed(listOf("김민수"), number))
        // "민수" could be 박민수: the user named 김민수. One letter is too little to be a name.
        assertFalse(full.userNamed(listOf("민수"), number))
        assertFalse(said("엄마한테 전화해줘").userNamed(listOf("엄"), number))
        assertFalse(said("엄마한테 전화해줘").userNamed(listOf("아빠"), number))
        val latin = said("call Minsu")
        assertTrue(latin.userNamed(listOf("Minsu"), number))
        assertFalse(latin.userNamed(listOf("Min"), number))
    }

    @Test
    fun aContactTheUserTyped() {
        val ex = said("김민수 010-1234-5678 저장해줘")
        assertTrue(ex.userGaveContact("김민수", number, null))
        assertFalse(ex.userGaveContact("김민수", "01099998888", null))
        // A name the user did not write is the model's choice.
        assertFalse(ex.userGaveContact("박민수", number, null))
        // So is an address.
        assertFalse(ex.userGaveContact("김민수", number, "ms@example.com"))
        assertTrue(said("김민수 010-1234-5678 MS@example.com 저장해줘").userGaveContact("김민수", number, "ms@example.com"))
        // Too short to be told apart from any other digits.
        assertFalse(said("안내 114 저장해줘").userGaveContact("안내", "114", null))
        assertFalse(said("김민수 010-1234-5678 저장", trust = false).userGaveContact("김민수", number, null))
    }
}
