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
    ) = answerQuestion(text, language, day, memories, events, routines, questions)

    @Test fun englishAndHindiMemoryQuestionsReturnTheSavedSource() {
        for ((text, language) in listOf("Where are my glasses?" to Language.ENGLISH, "मेरा चश्मा कहाँ है?" to Language.HINDI)) {
            val answer = query(text, language, memories = listOf(glasses))
            assertEquals(glasses.detail, answer.message)
            assertEquals(Source("Priya", 1L), answer.source)
        }
    }

    @Test fun expiredAndContradictoryMemoriesNeedConfirmation() {
        val expired = query("Where are my glasses?", memories = listOf(glasses.copy(expires = "2026-11-27")))
        assertNull(expired.source)
        assertNotNull(expired.shareKey)
        val conflict = query("Where are my glasses?", memories = listOf(glasses, glasses.copy(id = "2", detail = "On the desk.")))
        assertNull(conflict.source)
        assertTrue(conflict.message.contains("conflicting"))
    }

    @Test fun lunchRequiresExplicitReplyAndShowsItsSource() {
        val question = "Did I have lunch today?"
        val initial = query(question)
        assertEquals("meal:LUNCH", initial.shareKey)
        val pending = Question("1", initial.shareKey!!, question, day.toString(), 2L, author = "Priya")
        assertTrue(query(question, questions = listOf(pending)).message.contains("waiting"))
        val confirmed = pending.copy(lunchTime = "13:00", replyAt = 4L)
        val answer = query(question, questions = listOf(confirmed))
        assertEquals(Source("Priya", 4L), answer.source)
        assertTrue(answer.message.contains("1:00"))
        val unconfirmed = query(question, questions = listOf(pending.copy(replyAt = 4L, unconfirmed = true)))
        assertTrue(unconfirmed.message.contains("couldn’t confirm"))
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

    @Test fun dictationProducesEditableStepsAndDoesNotGuessAmbiguousTimes() {
        assertEquals(listOf("Brush your teeth", "Choose your clothes"), guideSteps("First, brush your teeth. Then choose your clothes.").map { it.replaceFirstChar(Char::uppercase) })
        val drafts = activityDrafts("Mom had breakfast at eight and has an appointment at five pm.")
        assertEquals(listOf(EventType.BREAKFAST, EventType.APPOINTMENT), drafts.map { it.type })
        assertEquals(listOf("", "17:00"), drafts.map { it.time })
        assertTrue(activityDrafts("Mom did not have breakfast at eight am.").isEmpty())
    }
}
