package com.lifeanchor.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class DomainTest {
    @Test fun automaticSpeechUsesAnIncludedLanguageOrPreferredFallback() {
        assertEquals(Language.HINDI, speechLanguage("hi-IN", "aaj lunch", Language.ENGLISH))
        assertEquals(Language.ENGLISH, speechLanguage("en-US", "Did I have lunch?", Language.HINDI))
        assertEquals(Language.HINDI, speechLanguage(null, "क्या मैंने खाना खाया?", Language.ENGLISH))
        assertEquals(Language.ENGLISH, speechLanguage("fr-FR", "Did I have lunch?", Language.ENGLISH))
    }

    @Test fun choosesInstalledSpeechVariantsAndOnlySwitchesWithBothModels() {
        assertEquals(SpeechModels("en-US", listOf("en-US", "hi-IN")),
            offlineSpeechModels(Language.ENGLISH, SpeechMode.AUTOMATIC, listOf("en-US", "hi-IN", "fr-FR")))
        assertEquals(SpeechModels("en-GB", emptyList()),
            offlineSpeechModels(Language.HINDI, SpeechMode.AUTOMATIC, listOf("en-GB")))
        assertEquals(SpeechModels("hi-IN", emptyList()),
            offlineSpeechModels(Language.ENGLISH, SpeechMode.HINDI, listOf("en-US")))
    }
    private val day = LocalDate.parse("2026-11-28")
    private val glasses = Memory("1", Category.OBJECT, "Glasses", "On the bedside table.", listOf("चश्मा"), null, 1L, author = "Priya")

    private fun query(
        text: String,
        language: Language = Language.ENGLISH,
        memories: List<Memory> = emptyList(),
        events: List<DayEvent> = emptyList(),
        routines: List<Routine> = emptyList(),
        questions: List<Question> = emptyList(),
        now: LocalTime = LocalTime.of(16, 0),
    ) = answerQuestion(text, language, day, now, memories, events, routines, questions)

    @Test fun englishAndHindiMemoryQuestionsReturnTheSavedSource() {
        for ((text, language) in listOf("Where are my glasses?" to Language.ENGLISH, "मेरा चश्मा कहाँ है?" to Language.HINDI)) {
            val answer = query(text, language, memories = listOf(glasses))
            assertTrue(answer.message.contains(glasses.detail))
            assertEquals(glasses.id, answer.memoryId)
            assertEquals(Source("Priya", 1L), answer.source)
        }
    }

    @Test fun unicodeAliasesWorkAndPersonalRecordsStayAttributedToTheUser() {
        val memory = glasses.copy(name = "Café", aliases = emptyList(), author = "You", recordedByYou = true)
        val answer = query("Where is Cafe\u0301?", memories = listOf(memory))
        assertTrue(answer.message.contains(memory.detail))
        assertEquals(Source("You", 1L, SourceKind.PERSONAL_MEMORY), answer.source)
    }

    @Test fun expiredAndContradictoryMemoriesNeedConfirmation() {
        val expired = query("Where are my glasses?", memories = listOf(glasses.copy(expires = "2026-11-27")))
        assertNull(expired.source)
        assertNotNull(expired.shareKey)
        val conflict = query("Where are my glasses?", memories = listOf(glasses, glasses.copy(id = "2", detail = "On the desk.")))
        assertNull(conflict.source)
        assertTrue(conflict.message.contains("conflicting"))
    }

    @Test fun duplicatedAliasesRemainAmbiguousEvenIfTheDetailsMatch() {
        val first = glasses.copy(name = "Reading glasses", aliases = listOf("glasses"))
        val other = first.copy(id = "2", name = "Distance glasses")
        val answer = query("Where are my glasses?", memories = listOf(first, other))
        assertNull(answer.source)
        assertTrue(answer.message.contains("More than one saved record"))
    }

    @Test fun lunchRequiresExplicitReplyAndShowsItsSource() {
        val question = "Did I have lunch today?"
        val initial = query(question)
        assertEquals("meal:LUNCH", initial.shareKey)
        val pending = Question("1", initial.shareKey!!, question, day.toString(), 2L, author = "Priya")
        assertTrue(query(question, questions = listOf(pending)).message.contains("waiting"))
        val confirmed = pending.copy(lunchTime = "13:00", replyAt = 4L)
        val answer = query(question, questions = listOf(confirmed))
        assertEquals(Source("Priya", 4L, SourceKind.TRUSTED_REPLY), answer.source)
        assertTrue(answer.message.contains("1:00"))
        val unconfirmed = query(question, questions = listOf(pending.copy(replyAt = 4L, unconfirmed = true)))
        assertTrue(unconfirmed.message.contains("couldn’t confirm"))
        assertEquals(Source("Priya", 4L, SourceKind.TRUSTED_REPLY), unconfirmed.source)
        assertNull(unconfirmed.shareKey)
    }

    @Test fun unsupportedQuestionsAreNotSharedAndFutureCompletionIsRejected() {
        for (text in listOf("Did I have lunch before noon?", "Did I take my medicine?", "क्या मैंने दवा ली?")) {
            assertNull(query(text).shareKey)
            assertNull(query(text).source)
        }
        val lunch = DayEvent("2", EventType.LUNCH, "Lunch", day.toString(), "13:00", 10L)
        assertNotNull(eventError(lunch, day, LocalTime.of(12, 0)))
        assertNotNull(eventError(lunch.copy(time = "24:00"), day, LocalTime.of(15, 0)))
        assertNull(eventError(lunch, day, LocalTime.of(14, 0)))
        assertNull(eventError(lunch.copy(type = EventType.APPOINTMENT), day, LocalTime.of(12, 0)))
    }

    @Test fun storedFutureTimeDoesNotAssertThatLunchOrAnActivityHappened() {
        val now = LocalTime.NOON
        val lunchText = "Did I have lunch today?"
        val lunch = DayEvent("1", EventType.LUNCH, "Lunch", day.toString(), "13:00", 1L)
        val walk = lunch.copy(id = "2", type = EventType.ACTIVITY, title = "Walk")
        assertNull(query(lunchText, events = listOf(lunch), now = now).source)
        val overview = query("What’s on today?", events = listOf(lunch, walk), now = now)
        assertNull(overview.source)
        assertFalse(overview.message.contains("Walk"))
        val reply = Question("q1", "meal:LUNCH", lunchText, day.toString(), 1L, replyAt = 2L, lunchTime = "13:00")
        assertTrue(query(lunchText, questions = listOf(reply), now = now).message.contains("can’t confirm"))
        assertTrue(query(lunchText, questions = listOf(reply), now = LocalTime.of(13, 0)).message.contains("had lunch"))
        assertNull(query(lunchText, questions = listOf(reply.copy(day = day.minusDays(1).toString()))).source)
    }

    @Test fun nextAppointmentUsesTheCurrentMinuteAndReportsTies() {
        val appointment = DayEvent("1", EventType.APPOINTMENT, "Library", day.toString(), "13:00", 1L)
        val events = listOf(
            appointment,
            appointment.copy(id = "2", title = "Eye exam"),
            appointment.copy(id = "3", title = "Haircut", day = day.plusDays(1).toString()),
        )
        val tied = query("Next appointment", events = events, now = LocalTime.of(13, 0))
        assertTrue(tied.message.contains("Library"))
        assertTrue(tied.message.contains("Eye exam"))
        assertNull(tied.source)
        val tomorrow = query("Next appointment", events = events, now = LocalTime.of(13, 1))
        assertTrue(tomorrow.message.contains("Haircut"))
        assertEquals(Source(appointment.author, appointment.recordedAt), tomorrow.source)
    }

    @Test fun duplicateRoutineAliasesRequireAnExplicitChoice() {
        val first = Routine("1", "Morning", listOf("get ready"), emptyList(), 1L)
        val answer = query("Help me get ready", routines = listOf(first, first.copy(id = "2", name = "Evening")))
        assertNull(answer.routineId)
        assertTrue(answer.message.contains("Open Guide"))
    }

    @Test fun dictationProducesEditableStepsAndDoesNotGuessAmbiguousTimes() {
        assertEquals(listOf("Brush your teeth", "Choose your clothes"), guideSteps("First, brush your teeth. Then choose your clothes.").map { it.replaceFirstChar(Char::uppercase) })
        val drafts = activityDrafts("Mom had breakfast at eight and has an appointment at five pm.")
        assertEquals(listOf(EventType.BREAKFAST, EventType.APPOINTMENT), drafts.map { it.type })
        assertEquals(listOf("", "17:00"), drafts.map { it.time })
        assertTrue(activityDrafts("Mom did not have breakfast at eight am.").isEmpty())
        assertTrue(activityDrafts("Mom will have lunch at one pm.").isEmpty())
        assertTrue(activityDrafts("Lunch at one pm.").isEmpty())
    }

    @Test fun spokenDayOverviewUsesOnlyTodayAndSeparatesScheduledFromRecorded() {
        val events = listOf(
            DayEvent("1", EventType.ACTIVITY, "Walk", day.toString(), "08:00", 1L),
            DayEvent("2", EventType.APPOINTMENT, "Library visit", day.toString(), "14:00", 2L),
            DayEvent("3", EventType.APPOINTMENT, "Haircut", day.plusDays(1).toString(), "10:00", 3L),
        )
        val answer = query("What’s on today?", events = events)
        assertEquals("Appointments scheduled earlier. Library visit at ${timeLabel("14:00")}.\n\nActivities recorded today. Walk at ${timeLabel("08:00")}.",
            answer.message)
        assertEquals(answer, query("Whats on today", events = events))
        assertNull(answer.shareKey)
        assertEquals(Source("Trusted person", 1L), query("आज क्या है?", Language.HINDI, events = events.take(1)).source)
        assertEquals("I don’t have any appointments or activities saved for today.", query("What is on today?").message)
    }

    @Test fun dayOverviewKeepsConflictingMealsUncertainAndStaysShort() {
        val events = listOf(
            DayEvent("1", EventType.LUNCH, "Lunch", day.toString(), "13:00", 1L),
            DayEvent("2", EventType.LUNCH, "Lunch", day.toString(), "14:00", 2L),
            DayEvent("3", EventType.ACTIVITY, "Walk", day.toString(), "08:00", 3L),
            DayEvent("4", EventType.ACTIVITY, "Reading", day.toString(), "09:00", 4L),
            DayEvent("5", EventType.ACTIVITY, "Gardening", day.toString(), "10:00", 5L),
        )
        val answer = query("Tell me about my day", events = events)
        assertTrue(answer.message.contains("Some meal times differ in your records."))
        assertTrue(answer.message.contains("Open My day for the full list."))
        assertFalse(answer.message.contains("Lunch at"))
        assertFalse(answer.message.contains("Gardening"))
        assertNull(answer.shareKey)
    }

    @Test fun aSharedEverydayReplyNamesItsSourceAndDoesNotAnswerAnotherQuestion() {
        val text = "Where are my keys?"
        val key = query(text).shareKey!!
        val request = Question("keys", key, text, day.toString(), 2L, author = "Nila")
        assertTrue(query(text, questions = listOf(request)).message.contains("waiting"))
        val receipt = query(text, questions = listOf(request.copy(reply = "In the blue bowl.", replyAt = 4L)))
        assertEquals("Nila replied: In the blue bowl.", receipt.message)
        assertEquals(Source("Nila", 4L, SourceKind.TRUSTED_REPLY), receipt.source)
        assertNull(query("Where are my glasses?", questions = listOf(request)).source)
        assertNotEquals(query("What is my next appointment").shareKey, query("Do I have an appointment today?").shareKey)
    }

    @Test fun guideOnlyRecognizesExplicitCommands() {
        assertEquals(GuideCommand.REPEAT, guideCommand("Repeat this step."))
        assertEquals(GuideCommand.NEXT, guideCommand("अगला कदम।"))
        assertEquals(GuideCommand.PAUSE, guideCommand("Pause the routine"))
        assertEquals(GuideCommand.RESUME, guideCommand("जारी रखें।"))
        assertNull(guideCommand("Don’t go to the next step"))
        assertNull(guideCommand("What’s next after this?"))
        assertNull(guideCommand("Next or pause"))
    }

    @Test fun routineCommandsDoNotSkipPausedOrFinishedSteps() {
        val first = Progress("ready", 0, false)
        val paused = Progress("ready", 0, true)
        val second = Progress("ready", 1, false)
        val done = Progress("ready", 2, false)
        assertEquals(paused, GuideCommand.PAUSE.updatedProgress(first, 2))
        assertNull(GuideCommand.NEXT.updatedProgress(paused, 2))
        assertEquals(first, GuideCommand.RESUME.updatedProgress(paused, 2))
        assertEquals(second, GuideCommand.NEXT.updatedProgress(first, 2))
        assertEquals(done, GuideCommand.NEXT.updatedProgress(second, 2))
        assertNull(GuideCommand.NEXT.updatedProgress(done, 2))
        assertNull(GuideCommand.RESUME.updatedProgress(first, 2))
        assertNull(GuideCommand.REPEAT.updatedProgress(first, 2))
    }
}
