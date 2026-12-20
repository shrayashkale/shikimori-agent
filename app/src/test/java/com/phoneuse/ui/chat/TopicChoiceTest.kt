package com.phoneuse.ui.chat

import com.phoneuse.chat.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TopicChoiceTest {
    private val now = 10_000_000L
    private fun c(id: Long, ago: Long) = Conversation(id, "t$id", now - ago)

    @Test fun nothingYetStartsATopic() = assertNull(TopicChoice.target(null, emptyList(), now))

    @Test fun freshNewestContinues() = assertEquals(2L, TopicChoice.target(null, listOf(c(1, 50 * 60_000), c(2, 5 * 60_000)), now))

    @Test fun afterAPauseANewTopicStarts() = assertNull(TopicChoice.target(2, listOf(c(2, TopicChoice.GAP_MS)), now))

    @Test fun aFreshShownTopicIsKept() = assertEquals(1L, TopicChoice.target(1, listOf(c(1, 10 * 60_000), c(2, 60_000)), now))

    @Test fun aStaleShownTopicGivesWayToTheNewest() = assertEquals(2L, TopicChoice.target(1, listOf(c(1, 40 * 60_000), c(2, 60_000)), now))

    @Test fun theUsersOwnTopicComesBeforeARunStartedElsewhere() =
        assertEquals(1L, TopicChoice.target(2, listOf(c(1, 10 * 60_000), c(2, 60_000)), now, user = 1))

    @Test fun aStaleUserTopicGivesWayToTheNewest() =
        assertEquals(2L, TopicChoice.target(null, listOf(c(1, 40 * 60_000), c(2, 60_000)), now, user = 1))

    @Test fun excludedTopicsAreNeverJoined() {
        assertEquals(1L, TopicChoice.target(2, listOf(c(1, 10 * 60_000), c(2, 60_000)), now, excluded = setOf(2)))
        assertNull(TopicChoice.target(2, listOf(c(2, 60_000)), now, user = 2, excluded = setOf(2)))
    }

    @Test fun aRoutineTitledTopicIsNeverJoined() {
        val list = listOf(c(1, 10 * 60_000), Conversation(2, "루틴 · 아침 날씨", now - 60_000), Conversation(3, "Routine · Commute", now - 30_000))
        assertEquals(1L, TopicChoice.target(null, list, now))
        assertNull(TopicChoice.target(null, list.drop(1), now))
    }
}
