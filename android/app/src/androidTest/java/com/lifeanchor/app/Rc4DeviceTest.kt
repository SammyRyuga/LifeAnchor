package com.lifeanchor.app

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import java.io.File
import java.time.LocalDate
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

    private fun MainActivity.button(label: String) = content.allViews().filterIsInstance<Button>()
        .single { it.text.toString() == label }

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
}
