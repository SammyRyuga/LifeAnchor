package com.lifeanchor.app

import android.content.ComponentName
import android.graphics.Rect
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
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

    @Test fun singleMicrophoneKeepsOneButtonAcrossPhases() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val host = android.widget.LinearLayout(activity)
                var starts = 0
                lateinit var mic: MicrophoneControl
                mic = MicrophoneControl(host, activity.voice, "Ask aloud") {
                    starts++
                    mic.update(VoiceInputPhase.PREPARING)
                }
                val button = mic.button
                button.performClick()
                assertFalse(button.isEnabled)
                mic.update(VoiceInputPhase.LISTENING)
                assertTrue(button.isEnabled)
                assertEquals("Finish listening", button.contentDescription)
                mic.update(VoiceInputPhase.PROCESSING)
                assertFalse(button.isEnabled)
                mic.update(null)
                assertEquals("Ask aloud", button.contentDescription)
                assertEquals(1, host.childCount)
                assertTrue(host.getChildAt(0) === button)
                assertEquals(1, starts)
            }
        }
    }

    @Test fun settingsCanReplayAndSkipWithoutTouchingRecords() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val memory = Memory(newId(), Category.OBJECT, "Example umbrella", "In the hall",
                emptyList(), null, System.currentTimeMillis())
            scenario.onActivity {
                it.store.finishSetup()
                it.store.saveMemory(memory)
                it.navigate(Screen.SETTINGS)
            }
            val visible = Rect()
            scenario.onActivity { activity ->
                val matches = arrayListOf<View>()
                activity.content.findViewsWithText(matches, "How to use LifeAnchor", View.FIND_VIEWS_WITH_TEXT)
                val replay = matches.filterIsInstance<Button>().single { it.text == "How to use LifeAnchor" }
                replay.requestRectangleOnScreen(Rect(0, 0, replay.width, replay.height), true)
                assertTrue(replay.getGlobalVisibleRect(visible))
                assertTrue(visible.height() >= activity.dp(48))
            }
            assertTrue(device.click(visible.centerX(), visible.centerY()))
            verify("Practice 1 of 5")
            tap("Skip tutorial")
            scenario.onActivity {
                assertFalse(it.isTutorialVisible)
                assertEquals(memory, it.store.memories().single { saved -> saved.id == memory.id })
            }
        }
    }

    @Test fun familyEntryRetainsTheInvitationAcrossActivityRecreation() {
        org.junit.Assume.assumeTrue(familyConnectionAvailable)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.store.finishSetup()
                it.navigate(Screen.CONNECTED)
            }
            verify("Start a family")
            verify("Join a family")
            tap("Start a family")
            tap("Log in to continue")
            scenario.recreate()
            verify("Log in to continue starting your family.")
            scenario.onActivity { it.navigate(Screen.CONNECTED) }
            tap("Join a family")
            device.executeShellCommand("pm grant ${instrumentation.targetContext.packageName} android.permission.CAMERA")
            tap("Scan a family invitation")
            verify("Line up the QR code from the other phone inside the frame.")
            tap("Enter a code instead")
            val code = "d".repeat(32)
            assertTrue(device.findObject(UiSelector().className(EditText::class.java.name)).setText(code))
            tap("Review invitation")
            verify("Family invitation found")
            tap("Log in to continue")
            scenario.recreate()
            verify("Review the invitation after signing in.")
            scenario.onActivity { assertEquals(code, it.pendingFamilyInvitation) }
        }
    }

    @Test fun freshInstallOpensTheGuidedTourAndKeepsPracticePrivate() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            verify("Welcome to LifeAnchor")
            capture("welcome")
            tap("Get started")
            verify("Choose your answer language")
            device.pressBack()
            verify("Welcome to LifeAnchor")
            tap("Get started")
            tap("Next")
            verify("Add your name")
            tap("Open LifeAnchor")
            verify("Practice 1 of 5")
            val fields = UiSelector().className("android.widget.EditText")
            device.findObject(fields.instance(0)).setText("Where are the example glasses?")
            tap("Ask")
            verify("From an example memory")
            capture("practice-answer")
            device.pressBack()
            tap("Next")
            verify("Practice 2 of 5")
            scenario.recreate()
            verify("Practice 2 of 5")
            tap("Quick memory")
            tap("Save practice memory")
            verify("Practice complete. Your own memories haven’t changed.")
            capture("practice-memory")
            device.pressBack()
            tap("Next")
            verify("Practice 3 of 5")
            tap("Next")
            tap("Open example routine")
            tap("Next routine step")
            verify("Step 2 of 2. Put on your shoes.")
            device.pressBack()
            tap("Next")
            tap("Family sharing")
            verify("Practice Family sharing")
            device.pressBack()
            tap("Finish tutorial")
            scenario.onActivity { assertFalse(it.isTutorialVisible) }
            capture("home")
            scenario.onActivity {
                assertEquals(SetupStage.COMPLETE, it.store.setupStage)
                assertTrue(it.store.memories().isEmpty())
                assertTrue(it.store.events().isEmpty())
                assertTrue(it.store.questions().isEmpty())
                assertTrue(it.store.routines().isEmpty())
            }
            tap("Remember")
            tap("Add a memory")
            scenario.onActivity { activity ->
                val editor = activity.content
                val controls = (0 until editor.childCount).map(editor::getChildAt)
                val labels = controls.filterIsInstance<TextView>()
                fun labelledField(label: String): EditText =
                    editor.findViewById<EditText>(labels.single { it.text == label }.labelFor)
                labelledField("Name").setText("Practice keys")
                labelledField("Answer to read aloud").setText("On the hall shelf")
                val save = controls.filterIsInstance<Button>().single { it.text == "Save memory" }
                save.requestRectangleOnScreen(Rect(0, 0, save.width, save.height), true)
                val visible = Rect()
                assertTrue(save.getGlobalVisibleRect(visible) && visible.height() >= activity.dp(48))
                assertTrue(save.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, null))
            }
            assertTrue("Expected to return to Remember after saving",
                device.findObject(UiSelector().text("Add a memory").clickable(true)).waitForExists(5_000))
            scenario.onActivity { assertTrue(it.store.memories().single().recordedByYou) }
            verify("On the hall shelf")
            verify("Recorded by you")
            capture("personal-memory")
            scenario.onActivity {
                val request = it.store.ask(LUNCH_KEY, "Did I have lunch today?", it.today())
                it.store.saveQuestion(request.copy(
                    replyAt = System.currentTimeMillis(), author = "Test trusted person", unconfirmed = true,
                ))
            }
            tap("Home")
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
            verify("Plans & Subscription")
            capture("plans")
            verify("₹0")
            verify("Proposed price ₹149/month")
            verify("Planned")
            verify("Family Plus is unavailable for purchase.")
            assertTrue(!device.findObject(UiSelector().textMatches("Buy|Subscribe")).exists())
        }
    }

    private fun find(text: String) = device.findObject(UiSelector().text(text))

    private fun verify(text: String) {
        val item = find(text)
        if (!item.waitForExists(500)) {
            val scroll = UiScrollable(UiSelector().className("android.widget.ScrollView").scrollable(true))
            if (scroll.exists()) scroll.scrollIntoView(item)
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
