package com.lifeanchor.app

import android.content.ComponentName
import android.view.inputmethod.InputMethodManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StabilizationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    @Test fun installedPackageHasItsOwnPrivateScanner() {
        val context = instrumentation.targetContext
        val expectedPackage = if (BuildConfig.BUILD_TYPE == "qa") "com.lifeanchor.app.qa" else "com.lifeanchor.app"
        assertEquals(expectedPackage, context.packageName)
        val scanner = ComponentName(context, FamilyInviteScannerActivity::class.java)
        @Suppress("DEPRECATION")
        val activity = context.packageManager.getActivityInfo(scanner, 0)
        assertEquals(expectedPackage, activity.packageName)
        assertFalse(activity.exported)
    }

    @Test fun freshInstallReachesPracticeBeforeAccountAndCanResumeOffline() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            verify("Welcome to Life Anchor")
            capture("welcome")
            tap("Get started")
            verify("Choose your answer language")
            device.pressBack()
            verify("Welcome to Life Anchor")
            tap("Get started")
            tap("Next")
            tap("Start tutorial")
            tap("Where are the example glasses?")
            verify("From the example memory")
            capture("practice-answer")
            tap("Next")
            verify("When a record is missing")
            scenario.recreate()
            verify("When a record is missing")
            tap("Keep this private")
            verify("The example question stayed private.")
            capture("practice-private")
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            verify("When a record is missing")
            tap("Next")
            tap("Next routine step")
            verify("Step 2 of 2. Put on your shoes.")
            tap("Next")
            tap("Finish tutorial")
            tap("I use Life Anchor")
            tap("Open Life Anchor")
            verify("What’s on your mind?")
            capture("home")
            tap("Type instead")
            verify("Type your question")
            capture("type-question")
            scenario.onActivity {
                assertEquals(SetupStage.COMPLETE, it.store.setupStage)
                assertTrue(it.store.memories().isEmpty())
                assertTrue(it.store.events().isEmpty())
                assertTrue(it.store.questions().isEmpty())
                assertTrue(it.store.routines().isEmpty())
            }
            device.pressBack()
            if (find("Type your question").exists()) device.pressBack()
            tap("Remember")
            tap("Add a memory")
            val fields = UiSelector().className("android.widget.EditText")
            device.findObject(fields.instance(0)).setText("Practice keys")
            device.findObject(fields.instance(1)).setText("On the hall shelf")
            scenario.onActivity { activity ->
                val input = activity.currentFocus ?: return@onActivity
                activity.getSystemService(InputMethodManager::class.java)
                    .hideSoftInputFromWindow(input.windowToken, 0)
            }
            device.waitForIdle()
            tap("Save memory")
            verify("On the hall shelf")
            verify("Recorded by you")
            capture("personal-memory")
            scenario.onActivity {
                assertTrue(it.store.memories().single().recordedByYou)
                val request = it.store.ask(LUNCH_KEY, "Did I have lunch today?", it.today())
                it.store.saveQuestion(request.copy(
                    replyAt = System.currentTimeMillis(), author = "Test trusted person", unconfirmed = true,
                ))
            }
            tap("Home")
            tap("Type instead")
            device.findObject(fields.instance(0)).setText("Did I have lunch today?")
            tap("Ask")
            verify("Trusted person’s reply")
            verify("Test trusted person couldn’t confirm this.")
            verify("Reported by Test trusted person")
            capture("trusted-reply")
        }
    }

    @Test fun personalRecordsAndProgressBelongToTheirSpace() {
        val context = instrumentation.targetContext
        val a = LocalSpace("test-${newId()}", false)
        val b = LocalSpace("test-${newId()}", false)
        val memory = Memory("sample", Category.OBJECT, "Test keys", "On the shelf", emptyList(), null, 1L)
        LifeStore(context, a).use {
            it.saveMemory(memory)
            it.saveProgress(Progress("sample", 1, true))
        }
        LifeStore(context, b).use {
            assertTrue(it.memories().isEmpty())
            assertEquals(Progress("sample", 0, false), it.progress("sample"))
        }
        LifeStore(context, a).use {
            assertEquals(memory, it.memories().single())
            assertEquals(Progress("sample", 1, true), it.progress("sample"))
        }
    }

    @Test fun planPreviewIsReadableWithoutPurchaseControls() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.navigate(Screen.PLANS_PREVIEW) }
            verify("Plan preview")
            capture("plans")
            verify("₹0")
            verify("Proposed price ₹149/month")
            verify("Planned offering. There is no purchase option yet.")
            assertTrue(!device.findObject(UiSelector().textMatches("Buy|Subscribe")).exists())
        }
    }

    private fun find(text: String) = device.findObject(UiSelector().text(text))

    private fun verify(text: String) {
        val item = find(text)
        if (!item.exists()) {
            UiScrollable(UiSelector().scrollable(true)).scrollIntoView(item)
        }
        assertTrue("Expected to see $text", item.waitForExists(5_000))
    }

    private fun tap(text: String) {
        verify(text)
        val item = find(text)
        if (item.click()) return
        val scroll = UiScrollable(UiSelector().scrollable(true))
        repeat(4) {
            if (scroll.scrollForward() && item.exists() && item.click()) return
        }
        throw AssertionError("Expected to tap $text after scrolling")
    }

    private fun capture(label: String) {
        if (InstrumentationRegistry.getArguments().getString("qaScreenshots") != "true") return
        val directory = File(instrumentation.targetContext.filesDir, "qa-screenshots")
        check(directory.isDirectory || directory.mkdirs())
        assertTrue("Could not capture $label", device.takeScreenshot(File(directory, "$label.png")))
    }
}
