package com.lifeanchor.app

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class AssistanceCorpusTest {
    private val today = LocalDate.of(2026, 11, 29)
    private val glasses = Memory("glasses", Category.OBJECT, "Glasses", "On the bedside table.", listOf("चश्मा"), null, 1)
    private val maya = Memory("maya", Category.PERSON, "Maya", "Maya is your friend.", listOf("Maya Rao"), null, 2)
    private val appointment = DayEvent("meeting", EventType.APPOINTMENT, "Meet Ryan", today.plusDays(1).toString(), "16:00", 2)
    private val routine = Routine("ready", "Get ready", listOf("Morning routine"), listOf(RoutineStep("Choose your clothes.")), 2)

    private fun ask(phrase: String, records: List<Memory> = listOf(glasses, maya), reference: Memory? = null) =
        answerQuestion(phrase, Language.ENGLISH, today, LocalTime.NOON, records, listOf(appointment),
            listOf(routine), emptyList(), reference, setOf(routine.id))

    @Test fun personAndObjectVariantsSelectOnlyMatchingRecords() {
        val questions = mapOf(
            maya.id to listOf("Who is Maya?", "Maya who?", "Who's Maya?", "Tell me about Maya.",
                "Maya is who?", "Remind me who Maya is.", "Do I know Maya?", "Maya?", "Please, who is Maya Rao?"),
            glasses.id to listOf("Where are my glasses?", "Glasses where?", "Where did I keep my glasses?",
                "My spectacles?", "Can't find my glasses.", "Help me find my glasses.",
                "मेरा चश्मा कहाँ है?", "Glasses kahan hai?", "Could you help me find the eyeglasses please?"),
        )
        questions.forEach { (id, phrases) -> phrases.forEach { assertEquals(it, id, ask(it).memoryId) } }
    }

    @Test fun boundedContextAndUncertaintyDoNotGuess() {
        assertNull(ask("Where did I put them?").memoryId)
        assertEquals(glasses.id, ask("Where did I put them?", reference = glasses).memoryId)
        assertEquals(maya.id, ask("Who is she?", reference = maya).memoryId)
        assertNull(ask("Where are my glasses?", listOf(glasses, glasses.copy(id = "different", detail = "Kitchen"))).source)
        assertNull(ask("Where are my glasses?", listOf(glasses.copy(expires = "2026-11-28"))).source)
        assertTrue(ask("Where are my glasses?", listOf(glasses.copy(locationOutdated = true))).message.contains("outdated"))
        assertNull(ask("Who is Maya or Ryan?").source)
        assertNull(ask("Don't tell me where my glasses are").source)
        assertNull(ask("Where is my umbrella?").source)
        val typo = ask("Where did I leave my glases?")
        assertNull(typo.source)
        assertEquals(listOf(glasses), typo.memoryChoices)
        assertNull(ask("Did I take my pills?").shareKey)
    }

    @Test fun agendaMealsAndRoutinesKeepDistinctIntent() {
        listOf("What do I need to do today?", "What's on today?", "What's my plan today?", "What am I doing today?",
            "Anything planned today?", "What should I do next?", "Aaj kya hai?").forEach {
            assertEquals(it, today, ask(it).agendaDay)
        }
        assertEquals(today.plusDays(1), ask("Do I have anything tomorrow?").agendaDay)
        assertTrue(ask("What's my next appointment?").message.contains("Meet Ryan"))
        assertEquals("meal:LUNCH", ask("Lunch done?").shareKey)
        assertEquals("meal:BREAKFAST", ask("Did I have breakfast?").shareKey)
        listOf("Have I eaten?", "Did I eat already?").forEach { assertTrue(ask(it).message.contains("Which meal")) }
        listOf("Help me get ready.", "Guide me through getting ready.", "Start my morning routine.",
            "Morning routine.", "What do I do next in my routine?", "Continue where I left off.", "Resume my routine.")
            .forEach { assertEquals(it, routine.id, ask(it).routineId) }
    }

    @Test fun activityDraftsRetainDateTimeTitleAndUncertainty() {
        val tomorrow = today.plusDays(1)
        listOf("I want to meet Sammy tomorrow at 1600", "Meet Sammy tomorrow at four PM",
            "Tomorrow at sixteen hundred, meet Sammy").forEach {
            assertEquals(it, ActivityDraft(EventType.APPOINTMENT, "Meet Sammy", "16:00", tomorrow), activityDrafts(it, today).single())
        }
        assertEquals("10:00", activityDrafts("Meeting Ryan next Monday at ten in the morning.", today).single().time)
        assertEquals("08:30", activityDrafts("I had breakfast at eight thirty AM.", today).single().time)
        assertEquals("07:00", activityDrafts("I went for a walk this morning at seven.", today).single().time)
        assertEquals("13:00", activityDrafts("I finished lunch at one PM.", today).single().time)
        assertEquals("", activityDrafts("Meet Sammy tomorrow at four.", today).single().time)
        assertTrue(activityDrafts("I might have lunch at one PM.", today).isEmpty())
    }
}
