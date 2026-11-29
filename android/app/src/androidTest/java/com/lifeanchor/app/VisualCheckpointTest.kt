package com.lifeanchor.app

import android.os.Build
import android.view.WindowInsets
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.By
import java.io.File
import java.util.regex.Pattern
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VisualCheckpointTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    @Before fun verifyCaptureRequested() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("qaVisual") == "true")
    }

    @Test fun onboarding() {
        ActivityScenario.launch(MainActivity::class.java).use {
            capture("01-welcome")
            tap("Get started")
            capture("02-answer-language")
            tap("Next")
            capture("03-tutorial-intro")
            tap("Start tutorial")
            capture("04a-ask-before-answer")
            tap("Where are the example glasses?")
            capture("04b-ask-after-answer")
            tap("Next", "Next practice")
            capture("05-missing-record")
            tap("Keep this private")
            tap("Next", "Next practice")
            capture("06-follow-a-routine")
            tap("Next routine step")
            tap("Next", "Next practice")
            capture("07-find-home")
            tap("Home", "Try Home")
            tap("Finish tutorial")
            capture("08-personal-helper-role")
            tap("I use Life Anchor", "For myself")
            tap("Open Life Anchor")
            capture("09-home")
        }
    }

    @Test fun everydayScreens() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.store.finishSetup()
                it.store.autoSpeak = false
                it.store.saveMemory(Memory(
                    "qa-image-memory", Category.OBJECT, "Glasses", "On the hallway shelf.", emptyList(),
                    null, 1_799_999_999_999,
                ))
            }
            val screens = listOf(
                Screen.REMEMBER to "10-remember",
                Screen.DAY to "11-my-day",
                Screen.GUIDE_LIST to "12-guide",
                Screen.PROFILE to "13-profile",
                Screen.SETTINGS to "14-settings",
                Screen.CONNECTED to "15-family-sharing",
            )
            screens.forEach { (screen, name) ->
                scenario.onActivity { it.navigate(screen) }
                capture(name)
            }
            scenario.onActivity { it.navigate(Screen.HOME) }
            tap("Type instead")
            capture("16-typed-question")
            device.findObject(UiSelector().className("android.widget.EditText")).setText("Where are my glasses?")
            tap("Ask")
            assertTrue(device.findObject(UiSelector().text("On the hallway shelf.")).waitForExists(5_000))
            capture("17-answer-receipt")
        }
    }

    @Test fun localTools() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.store.finishSetup()
                it.store.autoSpeak = false
                it.store.saveRoutine(Routine("qa-get-ready", "Get ready", emptyList(),
                    listOf(RoutineStep("Choose your clothes."), RoutineStep("Put on your shoes.")), 1_767_225_600_000))
                it.store.saveProgress(Progress("qa-get-ready", 1, true))
                it.navigate(Screen.DAY)
            }
            tap("Choose a date")
            val dayLabels = Pattern.compile("^(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday),.*")
            val days = device.findObjects(By.desc(dayLabels))
            assertTrue("Expected visible calendar choices", days.isNotEmpty())
            var minimum = 0
            scenario.onActivity { minimum = it.dp(48) }
            assertTrue("Calendar choices have at least 48 dp in both directions",
                days.take(2).all { it.visibleBounds.width() >= minimum && it.visibleBounds.height() >= minimum })
            capture("18-calendar")
            tap("Today")
            scenario.onActivity { it.navigate(Screen.LOCAL_MEMORY) }
            capture("19-add-memory")
            scenario.onActivity { it.navigate(Screen.GUIDE_DETAIL, "qa-get-ready") }
            capture("20-routine-paused")
            tap("Resume routine")
            assertTrue(device.findObject(UiSelector().text("Put on your shoes.")).waitForExists(5_000))
            capture("21-routine-playing")
            tap("Set reminder time")
            capture("22-reminder-time")
        }
    }

    @Test fun sharingTools() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.store.finishSetup() }
            val screens = listOf(
                Screen.SIGN_UP to "23-sign-up",
                Screen.SIGN_IN to "24-log-in",
                Screen.FAMILY_LOCK to "25-family-passcode",
                Screen.QUESTIONS to "26-questions-on-this-phone",
                Screen.ABOUT to "27-about",
                Screen.PLANS_PREVIEW to "28-plans-preview",
            )
            screens.forEach { (screen, name) ->
                scenario.onActivity { it.navigate(screen) }
                capture(name)
            }
            scenario.onActivity { it.navigate(Screen.HOME) }
            tap("Type instead")
            device.findObject(UiSelector().className("android.widget.EditText")).setText("Where is my bag?")
            tap("Ask")
            assertTrue(device.findObject(UiSelector().text("Share question")).waitForExists(5_000))
            capture("29-sharing-consent")
            tap("Keep this private")
            scenario.onActivity { assertTrue(it.store.questions().isEmpty()) }
        }
    }

    @Test fun layoutMatrix() {
        val originalScale = device.executeShellCommand("settings get system font_scale").trim().toFloatOrNull() ?: 1f
        try {
            device.executeShellCommand("wm density 160")
            device.executeShellCommand("settings put system accelerometer_rotation 0")
            device.executeShellCommand("settings put system user_rotation 0")
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity {
                    it.store.finishSetup()
                    it.navigate(Screen.HOME)
                }
                for ((width, height) in listOf(320 to 720, 360 to 760, 393 to 820, 412 to 820, 800 to 1000)) {
                    device.executeShellCommand("wm size ${width}x$height")
                    for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
                        device.executeShellCommand("settings put system font_scale $scale")
                        awaitViewport(scenario, width, height, scale)
                        verifyHomeControls()
                        if (width == 320 && scale == 2f) capture("30-home-320dp-200percent")
                        if (width == 800 && scale == 1.5f) capture("31-tablet-150percent")
                        println("Verified Home at $width × $height dp, font scale $scale")
                    }
                }
                device.executeShellCommand("settings put system font_scale 1.5")
                device.executeShellCommand("wm size 393x820")
                device.executeShellCommand("settings put system user_rotation 1")
                awaitViewport(scenario, 820, 393, 1.5f)
                verifyHomeControls()
                capture("32-landscape-150percent")
            }
        } finally {
            device.executeShellCommand("settings put system user_rotation 0")
            device.executeShellCommand("wm size reset")
            device.executeShellCommand("wm density reset")
            device.executeShellCommand("settings put system font_scale $originalScale")
        }
    }

    @Test fun keyboardAtLargeText() {
        if (Build.VERSION.SDK_INT < 30) return
        val setting = "show_ime_with_hard_keyboard"
        val previous = device.executeShellCommand("settings get secure $setting").trim()
        device.executeShellCommand("settings put secure $setting 1")
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity {
                    it.store.finishSetup()
                    it.store.autoSpeak = false
                    it.navigate(Screen.HOME)
                }
                tap("Type instead")
                var keyboardVisible = false
                for (attempt in 1..30) {
                    scenario.onActivity {
                        keyboardVisible = it.activePanel?.window?.decorView?.rootWindowInsets
                            ?.isVisible(WindowInsets.Type.ime()) == true
                    }
                    if (keyboardVisible) break
                    Thread.sleep(120)
                }
                assertTrue("Expected the on-screen keyboard in the question dialog", keyboardVisible)
                Thread.sleep(350)
                capture("33-typed-question-with-keyboard")
                val field = device.findObject(UiSelector().className("android.widget.EditText"))
                assertTrue(field.setText("What’s on today?"))
                assertTrue("The typed question should be visible in the form", field.text == "What’s on today?")
                tap("Ask")
                assertTrue("Expected the question dialog to close after Ask",
                    device.findObject(UiSelector().text("Type your question")).waitUntilGone(5_000))
                val answer = device.findObject(UiSelector().textContains("saved for today"))
                if (!answer.waitForExists(1_000)) {
                    UiScrollable(UiSelector().className("android.widget.ScrollView").scrollable(true)).scrollIntoView(answer)
                }
                assertTrue("Expected the result after submitting with the keyboard open", answer.waitForExists(5_000))
                capture("35-answer-after-keyboard")
            }
        } finally {
            if (previous == "null") device.executeShellCommand("settings delete secure $setting")
            else device.executeShellCommand("settings put secure $setting $previous")
        }
    }

    private fun awaitViewport(scenario: ActivityScenario<MainActivity>, width: Int, height: Int, scale: Float) {
        repeat(20) {
            device.waitForIdle(300)
            var ready = false
            scenario.onActivity {
                ready = it.resources.configuration.fontScale == scale && device.displayWidth == width &&
                    device.displayHeight == height
            }
            if (ready) return
            Thread.sleep(100)
        }
        throw AssertionError("The emulator did not apply ${width}x$height at font scale $scale")
    }

    private fun verifyHomeControls() {
        for (label in listOf("Home", "Remember", "My day", "Guide", "Profile", "Type instead")) {
            val control = device.findObject(UiSelector().text(label).clickable(true))
            assertTrue("Expected $label in the current viewport", control.waitForExists(2_000))
            val bounds = control.visibleBounds
            assertTrue("Expected a visible 48 dp target for $label, got $bounds", bounds.width() >= 48 && bounds.height() >= 48)
        }
    }

    private fun tap(vararg labels: String) {
        val controls = UiSelector().textMatches(labels.joinToString("|") { Regex.escape(it) })
        val view = device.findObject(controls)
        if (!view.waitForExists(2_000) || !view.click()) {
            UiScrollable(UiSelector().scrollable(true)).scrollIntoView(view)
            assertTrue("Expected to tap ${labels.joinToString(" or ")}", view.click())
        }
        device.waitForIdle(2_000)
    }

    private fun capture(name: String) {
        device.waitForIdle(2_000)
        val directory = File(instrumentation.targetContext.filesDir, "checkpoint")
        check(directory.isDirectory || directory.mkdirs())
        assertTrue(device.takeScreenshot(File(directory, "$name.png")))
    }
}
