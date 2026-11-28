package com.lifeanchor.app

import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class LifeNotificationsTest {
    @Test
    fun reminderUsesTheNextOccurrenceInThePhonesTimeZone() {
        val now = ZonedDateTime.parse("2026-11-28T09:30+05:30[Asia/Kolkata]")
        assertEquals(now.plusMinutes(30), nextReminder(LocalTime.of(10, 0), now))
        assertEquals(now.plusDays(1), nextReminder(now.toLocalTime(), now))
    }

    @Test
    fun reminderMovesPastASkippedClockHourWithoutChangingTheDailyTime() {
        val now = ZonedDateTime.parse("2026-03-08T01:30-05:00[America/New_York]")
        val time = LocalTime.of(2, 15)
        val first = nextReminder(time, now)
        assertEquals(LocalTime.of(3, 15), first.toLocalTime())
        assertEquals(time, nextReminder(time, first).toLocalTime())
    }

    @Test
    fun newQuestionAlertsOnlyReachTheTrustedPersonAndSkipAnsweredQuestions() {
        val questions = listOf(question("old", 9), question("new", 10), question("answered", 12, 13))
        assertEquals(setOf("new"), familyAlertIds(CloudRole.PRIYA, questions, 10))
    }

    @Test
    fun newReplyAlertsOnlyReachTheFamilyStarterAndCanFollowAnOlderQuestion() {
        val questions = listOf(question("old-reply", 1, 8), question("new-reply", 8, 15), question("pending", 12))
        assertEquals(setOf("new-reply"), familyAlertIds(CloudRole.ASHA, questions, 10))
    }

    private fun question(id: String, askedAt: Long, replyAt: Long? = null): Question =
        Question(id, LUNCH_KEY, "Did I have lunch today?", "2026-11-28", askedAt, replyAt = replyAt)
}
