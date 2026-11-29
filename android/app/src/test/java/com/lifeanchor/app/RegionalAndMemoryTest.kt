package com.lifeanchor.app

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class RegionalAndMemoryTest {
    @Test fun datesAndTimesRoundTripAndRejectInvalidInput() {
        val leapDay = LocalDate.of(2028, 2, 29)
        val british = phoneDateFormat(Locale.UK)
        val american = phoneDateFormat(Locale.US)
        assertEquals(leapDay, LocalDate.parse("29/02/2028", british))
        assertEquals(leapDay, LocalDate.parse("2/29/28", american))
        assertThrows(java.time.format.DateTimeParseException::class.java) { LocalDate.parse("2/30/28", american) }
        assertEquals(LocalTime.of(16, 0), readClock("4:00 PM"))
        assertEquals(readClock("4:00 PM"), readClock("16:00"))
        assertEquals(LocalTime.MIDNIGHT, readClock("12:00 AM"))
        assertNull(readClock("4:00"))
    }

    @Test fun legacyIndiaEventsRetainTheirInstantAcrossMidnightAndDst() {
        val event = DayEvent("1", EventType.APPOINTMENT, "Visit", "2026-12-01", "02:00", 0)
        val newYork = ZoneId.of("America/New_York")
        val shown = event.inZone(newYork)
        assertEquals("2026-11-30", shown.day)
        assertEquals("15:30", shown.time)
        assertEquals(event, shown.inZone(ZoneId.of("Asia/Kolkata")))
        assertNotNull(eventError(event.copy(day = "2026-03-08", time = "02:30", zone = newYork.id),
            LocalDate.of(2026, 3, 7), LocalTime.NOON))
    }

    @Test fun draftUsesOnlySpokenDetailsAndAllCategoryExamplesAreDistinct() {
        assertEquals(MemoryDraft("Glasses", "on the bedside table", Category.OBJECT),
            proposeMemory("My glasses are on the bedside table."))
        assertEquals(MemoryDraft("Keys", "in the kitchen drawer", Category.OBJECT),
            proposeMemory("I kept my keys in the kitchen drawer."))
        assertEquals(MemoryDraft("Ryan", "Ryan is your grandson.", Category.PERSON), proposeMemory("Ryan is my grandson."))
        assertEquals(Category.PERSON, proposeMemory("Sammy is my friend.").category)
        assertEquals(Category.PLACE, proposeMemory("The community centre is next to the park.").category)
        assertEquals("Kitchen", proposeMemory("I moved my glasses to Kitchen.").detail)
        assertNull(proposeMemory("My glasses are maybe on the table.").category)
        assertEquals("Blue bag remember tomorrow", proposeMemory("Blue bag remember tomorrow").detail)
        val examples = Category.entries.map(::memoryExamples)
        assertEquals(3, examples.map { it.name }.toSet().size)
        assertEquals(3, examples.map { it.answer }.toSet().size)
        assertEquals(3, examples.map { it.alias }.toSet().size)
    }

    @Test fun localSecretRulesRetainLegacyPinWithoutTreatingItAsPassword() {
        assertTrue(validFamilySecret("123456", false))
        assertFalse(validFamilySecret("123456", true))
        assertFalse(validFamilySecret("OnlyLetters", true))
        assertTrue(validFamilySecret("Fictional7", true))
    }

    @Test fun routineVoiceUsesCurrentStateAndAbstainsOnConflictingCommands() {
        assertEquals(GuideCommand.NEXT, guideCommand("continue", paused = false))
        assertEquals(GuideCommand.RESUME, guideCommand("continue", paused = true))
        assertEquals(GuideCommand.REPEAT, guideCommand("Can you repeat that?"))
        assertEquals(GuideCommand.PAUSE, guideCommand("Stop for now"))
        assertNull(guideCommand("Next or pause"))
        assertNull(guideCommand("Don’t repeat"))
    }
}
