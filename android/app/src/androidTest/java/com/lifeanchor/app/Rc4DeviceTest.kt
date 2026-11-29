package com.lifeanchor.app

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiSelector
import java.io.File
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Rc4DeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    private fun View.allViews(): Sequence<View> = sequence {
        yield(this@allViews)
        if (this@allViews is ViewGroup) {
            for (i in 0 until childCount) yieldAll(getChildAt(i).allViews())
        }
    }

    private fun MainActivity.button(label: String, description: String? = null) =
        content.allViews().filterIsInstance<Button>().single {
            it.text.toString() == label && (description == null || it.contentDescription?.toString() == description)
        }

    private fun MainActivity.shows(label: String) =
        content.allViews().filterIsInstance<TextView>().any { it.text.toString() == label }

    private fun MainActivity.enter(label: String, words: String) {
        val fieldLabel = content.allViews().filterIsInstance<TextView>().single { it.text.toString() == label }
        content.findViewById<EditText>(fieldLabel.labelFor).setText(words)
    }

    private fun capture(name: String) {
        device.waitForIdle(2_000)
        val folder = File(instrumentation.targetContext.filesDir, "rc4-evidence")
        check(folder.isDirectory || folder.mkdirs())
        assertTrue(device.takeScreenshot(File(folder, "$name.png")))
    }

    @Test fun privateLegacyDataSurvivesUpgrade() {
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("upgradeFixture") == "true")
        LifeStore(instrumentation.targetContext).use { store ->
            assertEquals("An upgrade fixture on the hall shelf", store.memories().single().detail)
            assertEquals("Fixture appointment", store.events().single().title)
            assertEquals("Asia/Kolkata", store.events().single().zone)
            assertEquals(2, store.routines().single().steps.size)
            assertEquals(Progress("fixture-routine", 1, true), store.progress("fixture-routine"))
        }
    }

    @Test fun quickMemoryAndLocationHistoryStayPrivateAndEditable() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.store.finishSetup("Alex")
                it.store.autoSpeak = false
                it.navigate(Screen.REMEMBER)
                it.button("Quick memory").performClick()
                it.button("Type something to remember").performClick()
                it.enter("What would you like to remember?", "Glasses")
                it.enter("What should LifeAnchor tell you later?", "On the bedside table.")
            }
            capture("quick-memory")
            scenario.onActivity {
                assertFalse(it.store.memories().any { item -> item.name == "Glasses" })
                it.button("Save memory").performClick()
                val original = it.store.memories().single { item -> item.name == "Glasses" }
                assertTrue(original.recordedByYou)
                it.enter("Find a memory", "Glasses")
                it.button("Update location").performClick()
                it.enter("New location", "In the kitchen drawer.")
                assertEquals(original, it.store.memories().single { item -> item.id == original.id })
            }
            capture("update-location")
            scenario.onActivity {
                it.button("Save location").performClick()
                val saved = it.store.memories().single { item -> item.name == "Glasses" }
                assertEquals("In the kitchen drawer.", saved.detail)
                assertEquals("On the bedside table.", it.store.locationHistory(saved.id).single().first)
                it.navigate(Screen.HOME)
            }
            capture("home")
            scenario.onActivity {
                it.store.saveRoutine(Routine("rc4-ready", "Get ready", emptyList(),
                    listOf(RoutineStep("Choose your clothes."), RoutineStep("Put on your shoes.")), System.currentTimeMillis()))
                it.navigate(Screen.GUIDE_DETAIL, "rc4-ready")
            }
            capture("guide")
            scenario.onActivity {
                val next = it.button("Next step")
                val bounds = Rect(0, 0, next.width, next.height)
                assertTrue(bounds.height() >= it.dp(48))
                assertNotNull(next.compoundDrawablesRelative[0])
                it.navigate(Screen.SETTINGS)
                it.button("Region and time").performClick()
            }
            capture("regional-settings")
        }
    }

    @Test fun protectedAccessRetainsPinAndRequiresItToChangeMethods() {
        val context = instrumentation.targetContext
        val space = LocalSpace("rc4-access-${newId()}", false)
        LifeStore(context, space).use { store ->
            store.setPin("635217", "Alex")
            assertFalse(store.allowsDeviceUnlock)
            assertFalse(store.changeFamilyAccess("111111", "Fixture91", true, true))
            assertFalse(store.allowsDeviceUnlock)
            assertTrue(store.changeFamilyAccess("635217", "Fixture91", true, false))
            assertTrue(store.usesPassword)
            assertFalse(store.checkPin("635217"))
            assertTrue(store.checkPin("Fixture91"))
            assertEquals("Alex", store.helperName)
        }
        LifeStore(context, space).use { store -> assertTrue(store.checkPin("Fixture91")) }
    }

    @Test fun categoryHintsChangeWithoutClearingText() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val name = "Keepsake"
            scenario.onActivity {
                it.store.finishSetup()
                it.navigate(Screen.LOCAL_MEMORY)
                it.enter("Name", name)
            }
            for ((from, to) in listOf(Category.OBJECT to Category.PERSON, Category.PERSON to Category.PLACE,
                Category.PLACE to Category.OBJECT)) {
                scenario.onActivity {
                    assertTrue(it.button(from.label).performClick())
                    val panel = checkNotNull(it.activePanel?.window?.decorView)
                    val choice = panel.allViews().filterIsInstance<Button>().single { button -> button.text.toString() == to.label }
                    assertTrue(choice.performClick())
                    val label = it.content.allViews().filterIsInstance<TextView>().single { view -> view.text.toString() == "Name" }
                    val field = it.content.findViewById<EditText>(label.labelFor)
                    assertEquals(name, field.text.toString())
                    assertEquals(memoryExamples(to).name, field.hint.toString())
                }
            }
            capture("detailed-memory")
        }
    }

    @Test fun captureReviewedTranscriptAndAgenda() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.store.finishSetup("Alex")
                it.store.autoSpeak = false
                it.navigate(Screen.REMEMBER)
                val transcript = "My glasses are on the bedside table."
                it.reviewQuickMemory(proposeMemory(transcript), Screen.REMEMBER, transcript)
            }
            capture("voice-memory-draft")
            scenario.onActivity {
                val tomorrow = it.today().plusDays(1)
                it.store.saveEvent(DayEvent("rc4-meet", EventType.APPOINTMENT, "Meet Sammy",
                    tomorrow.toString(), "16:00", System.currentTimeMillis(), zone = it.localZone.id))
                it.navigate(Screen.DAY, tomorrow.toString())
            }
            capture("agenda")
        }
    }

    @Test fun phoneOnlyProfileCanSaveActivitiesAndRecordARecurringRoutine() {
        val pkg = instrumentation.targetContext.packageName
        device.executeShellCommand("pm grant $pkg android.permission.RECORD_AUDIO")
        device.executeShellCommand("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                assertFalse(it.cloud.signedIn)
                assertFalse(it.store.hasPin)
                assertFalse(it.familyUnlocked)
                it.store.finishSetup()
                it.store.autoSpeak = false
                it.navigate(Screen.HOME)
            }
            capture("personal-home")
            scenario.onActivity {
                it.button("Save a memory").performClick()
                it.button("Type something to remember").performClick()
                it.enter("What would you like to remember?", "Umbrella")
                it.enter("What should LifeAnchor tell you later?", "Beside the front door.")
                it.button("Save memory").performClick()
                it.button("Add a memory").performClick()
                it.enter("Name", "Porch light")
                it.enter("Answer to read aloud", "The switch is beside the door.")
                it.button("Save memory").performClick()
                val light = it.store.memories().single { record -> record.name == "Porch light" }
                assertTrue(light.recordedByYou)
                it.navigate(Screen.LOCAL_MEMORY, light.id)
                it.enter("Answer to read aloud", "The switch is by the window.")
                it.button("Save memory").performClick()
                assertEquals("The switch is by the window.", it.store.memories().single { record -> record.id == light.id }.detail)
            }
            capture("personal-remember")
            scenario.onActivity {
                it.navigate(Screen.HOME)
                it.button("Type instead").performClick()
                val question = checkNotNull(it.activePanel?.window?.decorView)
                question.allViews().filterIsInstance<EditText>().single().setText("Where is my umbrella?")
                question.allViews().filterIsInstance<Button>().single { button -> button.text.toString() == "Ask" }.performClick()
                assertTrue(it.lastAnswer?.message.orEmpty().contains("Beside the front door."))
                assertEquals(SourceKind.PERSONAL_RECORD, it.lastAnswer?.source?.kind)
                val words = "My keys are on the hook."
                it.reviewQuickMemory(proposeMemory(words), Screen.REMEMBER, words)
                assertFalse(it.store.memories().any { record -> record.name.equals("keys", true) })
                it.button("Save memory").performClick()
                val keys = it.store.memories().single { record -> record.name.equals("keys", true) }
                assertTrue(keys.recordedByYou)
                val newLocation = proposeMemory("My keys are in the drawer.").detail
                it.renderLocationUpdate(keys, newLocation, Screen.REMEMBER)
                it.button("Save location").performClick()
                assertEquals(newLocation, it.store.memories().single { record -> record.id == keys.id }.detail)
                it.navigate(Screen.DAY)
                it.button("Record an activity").performClick()
                it.button("Add an activity or appointment").performClick()
                it.enter("Title", "Read the newspaper")
                it.enter("Date", it.today().minusDays(1).toString())
                it.enter("Time", "08:15")
                it.button("Save activity").performClick()
                assertEquals("You", it.store.events().single { event -> event.title == "Read the newspaper" }.author)
                it.button("Record an activity").performClick()
                it.button("Edit Read the newspaper").performClick()
                it.enter("Title", "Read a magazine")
                it.button("Save activity").performClick()
                assertTrue(it.store.events().single { event -> event.title == "Read a magazine" }.recordedByYou)
                it.button("Record an activity").performClick()
                it.renderActivityReview("Meet Morgan tomorrow at four PM", Screen.DAY)
                assertFalse(it.store.events().any { event -> event.title == "Meet Morgan" })
                it.button("Save reviewed activity").performClick()
                val appointment = it.store.events().single { event -> event.title == "Meet Morgan" }
                assertEquals(EventType.APPOINTMENT, appointment.type)
                assertEquals("16:00", appointment.time)
                assertTrue(appointment.recordedByYou)
                it.navigate(Screen.GUIDE_LIST)
                it.button("Create routine").performClick()
                it.enter("Routine name", "Get the mail")
                it.enter("Draft steps", "Take the keys.\nWalk to the mailbox.")
                it.button("Use these draft steps").performClick()
                it.content.allViews().filterIsInstance<CheckBox>().single().performClick()
                assertTrue(it.button("Record this step", "Record step 1").performClick())
                assertTrue(it.voice.recording)
            }
            android.os.SystemClock.sleep(1_000)
            var repeatTop = 0
            scenario.onActivity {
                it.button("Finish recording", "Finish recording step 1").performClick()
                assertTrue(it.button("Preview recording", "Preview recording for step 1").isEnabled)
                it.button("Save routine").performClick()
                val routine = it.store.routines().single { item -> item.name == "Get the mail" }
                assertTrue(routine.recordedByYou)
                assertEquals("You", routine.author)
                assertTrue(checkNotNull(it.store.audio(routine.steps.first().audio)).length() > 0)
            }
            scenario.onActivity {
                repeatTop = it.button("Repeat step").top
                assertTrue(repeatTop > 0)
                it.button("Next step").performClick()
            }
            scenario.onActivity {
                val routine = it.store.routines().single { item -> item.name == "Get the mail" }
                assertEquals(repeatTop, it.button("Repeat step").top)
                assertEquals(1, it.store.progress(routine.id).index)
                it.button("Set reminder time").performClick()
                val panel = checkNotNull(it.activePanel?.window?.decorView)
                val save = panel.allViews().filterIsInstance<Button>().single { button ->
                    button.text.toString() in setOf("Save and turn on reminders", "Save reminder")
                }
                save.performClick()
                assertEquals(LocalTime.of(9, 0), LifeNotifications(it).reminderTime(routine.id))
                assertFalse(it.familyUnlocked)
                assertFalse(it.store.hasPin)
            }
        }
    }

    @Test fun existingProfilesKeepLocalDataAndCaregiverAccessStaysProtected() {
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("legacyProfileFixture") == "true")
        val context = instrumentation.targetContext
        val prefs = context.getSharedPreferences("life-anchor", android.content.Context.MODE_PRIVATE)
        val key = "legacy-fixture-${newId()}"
        val memory = Memory("$key-memory", Category.OBJECT, "Telescope", "In the shed",
            emptyList(), null, 1, recordedByYou = false)
        val event = DayEvent("$key-event", EventType.ACTIVITY, "Watered the plants", "2025-01-12", "16:00", 1)
        val routine = Routine("$key-routine", "Close the shutters", emptyList(),
            listOf(RoutineStep("Check the windows.")), 1)
        LifeStore(context).use {
            it.finishSetup("Casey")
            it.setFamilyPassword("Fixture709", "Alex")
            it.saveMemory(memory)
            it.saveEvent(event)
            it.saveRoutine(routine)
        }
        for (legacyRole in listOf("PERSONAL", "HELPER")) {
            assertTrue(prefs.edit().putString("profile-role", legacyRole).commit())
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity {
                    assertEquals(SetupStage.COMPLETE, it.store.setupStage)
                    assertEquals("Casey", it.store.profileName)
                    assertTrue(it.shows("Save a memory"))
                    assertTrue(it.store.usesPassword)
                    assertFalse(it.familyUnlocked)
                    assertFalse(it.cloud.signedIn)
                    assertEquals("Alex", it.store.memories().single { item -> item.id == memory.id }.author)
                    assertFalse(it.store.events().single { item -> item.id == event.id }.recordedByYou)
                    assertFalse(it.store.routines().single { item -> item.id == routine.id }.recordedByYou)
                    it.navigate(Screen.LOCAL_MEMORY, memory.id)
                    assertTrue(it.shows("Quick memory"))
                    it.renderLocationUpdate(memory, "By the back door", Screen.REMEMBER)
                    assertFalse(it.shows("Save location"))
                    it.navigate(Screen.DAY)
                    it.button("Record an activity").performClick()
                    assertFalse(it.shows("Edit ${event.title}"))
                    it.navigate(Screen.LOCAL_ROUTINE, routine.id)
                    assertTrue(it.shows("Create routine"))
                    assertFalse(it.shows("Edit ${routine.name}"))
                    it.navigate(Screen.REMEMBER)
                    it.button("Add a memory").performClick()
                    it.enter("Name", "$legacyRole keepsake")
                    it.enter("Answer to read aloud", "On the desk.")
                    it.button("Save memory").performClick()
                    assertTrue(it.store.memories().single { item -> item.name == "$legacyRole keepsake" }.recordedByYou)
                }
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.navigate(Screen.FAMILY_MEMORY)
                assertTrue(it.shows("Unlock family space"))
                assertFalse(it.shows("Add a memory"))
                it.enter("Family passcode", "Fixture709")
                it.button("Unlock").performClick()
            }
            assertTrue(device.findObject(UiSelector().text("Manage memories")).waitForExists(5_000))
            scenario.onActivity {
                assertTrue(it.familyUnlocked)
                it.button("Manage memories").performClick()
                assertFalse(it.shows("Edit HELPER keepsake"))
                it.button("Edit ${memory.name}").performClick()
                it.enter("Answer to read aloud", "In the cupboard.")
                it.button("Save memory").performClick()
                val updated = it.store.memories().single { item -> item.id == memory.id }
                assertEquals("In the cupboard.", updated.detail)
                assertFalse(updated.recordedByYou)
                assertEquals("Alex", updated.author)
                it.navigate(Screen.FAMILY_EVENTS)
                assertTrue(it.shows("Edit ${event.title}"))
                it.navigate(Screen.FAMILY_GUIDES)
                assertTrue(it.shows("Edit ${routine.name}"))
                it.navigate(Screen.HOME)
                assertFalse(it.familyUnlocked)
            }
        }
        LifeStore(context, LocalSpace("rc4-isolated-$key", false)).use {
            assertTrue(it.memories().isEmpty())
            assertTrue(it.events().isEmpty())
            assertTrue(it.routines().isEmpty())
            assertFalse(it.hasPin)
        }
    }
}
