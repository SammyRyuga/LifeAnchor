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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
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
            capture("03-optional-name")
            tap("Open LifeAnchor")
            capture("04-tour-home")
            tap("Next")
            capture("05-tour-remember")
            tap("Next")
            capture("06-tour-day")
            tap("Next")
            capture("07-tour-guide")
            tap("Next")
            capture("08-tour-family")
            tap("Finish tutorial")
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
                it.store.saveEvent(DayEvent("qa-image-event", EventType.ACTIVITY, "Morning walk",
                    it.today().toString(), "07:30", System.currentTimeMillis()))
                it.store.saveRoutine(Routine("qa-image-routine", "Get ready", emptyList(),
                    listOf(RoutineStep("Choose your clothes."), RoutineStep("Put on your shoes.")), System.currentTimeMillis()))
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
            capture("16-typed-question")
            device.findObject(UiSelector().className("android.widget.EditText")).setText("Where are my glasses?")
            tap("Ask")
            assertTrue(device.findObject(UiSelector().text("Last recorded location for Glasses: On the hallway shelf.")).waitForExists(5_000))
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
            tap("Use this date")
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
            device.findObject(UiSelector().className("android.widget.EditText")).setText("Where is my bag?")
            tap("Ask")
            val share = device.findObject(UiSelector().text("Share question"))
            if (!share.waitForExists(500)) UiScrollable(UiSelector().scrollable(true)).scrollIntoView(share)
            assertTrue(share.waitForExists(5_000))
            capture("29-sharing-consent")
            tap("Keep this private")
            scenario.onActivity { assertTrue(it.store.questions().isEmpty()) }
        }
    }

    @Test fun rc3AccountAndPlans() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var configured = false
            scenario.onActivity {
                it.store.finishSetup("Alex")
                it.navigate(Screen.PROFILE)
                configured = familyConnectionAvailable
            }
            tap("Family sharing")
            if (configured) {
                tap("Create account")
                assertTrue(device.findObject(UiSelector().text("Account email")).exists())
                assertFalse(device.findObject(UiSelector().text("Supabase project URL")).exists())
                assertFalse(device.findObject(UiSelector().text("Publishable key")).exists())
                capture("36-create-account")
                tap("Back to Family sharing")
                tap("Join a family")
                tap("Enter an invitation code")
                assertTrue(device.findObject(UiSelector().text("Review invitation")).exists())
                scenario.onActivity { it.activePanel?.cancel() }
            } else {
                assertTrue(device.findObject(UiSelector().textContains("Family sharing is temporarily unavailable")).exists())
                assertFalse(device.findObject(UiSelector().text("Create account")).exists())
                capture("36-offline-family-sharing")
                scenario.onActivity { it.navigate(Screen.SIGN_IN) }
                assertFalse(device.findObject(UiSelector().text("Supabase project URL")).exists())
                assertFalse(device.findObject(UiSelector().text("Publishable key")).exists())
            }
            scenario.onActivity { it.navigate(Screen.PROFILE) }
            device.swipe(device.displayWidth / 2, device.displayHeight * 7 / 10,
                device.displayWidth / 2, device.displayHeight * 4 / 10, 20)
            tap("Plans & Subscription")
            assertTrue(device.findObject(UiSelector().text("LifeAnchor Free")).exists())
            capture("37-plans")
            val planned = device.findObject(UiSelector().text("Planned"))
            assertTrue(planned.exists() || UiScrollable(UiSelector().scrollable(true)).scrollIntoView(planned))
            val future = device.findObject(UiSelector().text("Family Plus is unavailable for purchase."))
            assertTrue(future.exists() || UiScrollable(UiSelector().scrollable(true)).scrollIntoView(future))
            assertFalse(device.findObject(UiSelector().textMatches("Buy|Subscribe")).exists())
            capture("38-plans-family-plus")
            device.pressBack()
            assertTrue(device.findObject(UiSelector().text("Family sharing")).exists())
        }
    }

    @Test fun rc3MicrophoneCancellation() {
        val permission = "android.permission.RECORD_AUDIO"
        val pkg = instrumentation.targetContext.packageName
        device.executeShellCommand("pm revoke $pkg $permission")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var cancelled = 0
            var rejected = 0
            scenario.onActivity {
                it.store.finishSetup()
                it.familyUnlocked = true
                it.navigate(Screen.FAMILY_GUIDES)
                it.voice.record({}) { file -> assertEquals(null, file); cancelled++ }
                assertTrue(it.voice.captureBusy)
                it.voice.record({}) { file -> assertEquals(null, file); rejected++ }
                assertEquals(1, rejected)
                assertTrue(it.voice.captureBusy)
            }
            capture("39-microphone-permission")
            scenario.onActivity { it.activePanel?.cancel() }
            scenario.onActivity {
                assertEquals(1, cancelled)
                assertFalse(it.voice.captureBusy)
                it.voice.record({}) { file -> assertEquals(null, file); cancelled++ }
                it.navigate(Screen.DAY)
                it.voice.permissionResult(true)
                assertEquals(2, cancelled)
                assertFalse(it.voice.captureBusy)
                assertFalse(it.voice.recording)
            }
        }
    }

    @Test fun rc3RoutineRecordingControls() {
        val permission = "android.permission.RECORD_AUDIO"
        val pkg = instrumentation.targetContext.packageName
        device.executeShellCommand("pm grant $pkg $permission")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.store.finishSetup()
                it.familyUnlocked = true
                it.store.saveRoutine(Routine("qa-mic-routine", "Fold a towel", emptyList(),
                    listOf(RoutineStep("Fold it in half.")), System.currentTimeMillis()))
                it.navigate(Screen.FAMILY_GUIDES)
            }
            tap("Edit Fold a towel")
            tap("Keep new recordings in this routine")
            tap("Record this step")
            scenario.onActivity { assertTrue(it.voice.recording) }
            val cancel = device.findObject(UiSelector().description("Cancel recording step 1"))
            device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4,
                device.displayWidth / 2, device.displayHeight * 3 / 5, 18)
            assertTrue(cancel.waitForExists(2_000))
            capture("43-routine-recording")
            assertTrue(cancel.click())
            scenario.onActivity {
                assertFalse(it.voice.captureBusy)
                assertTrue(it.store.routines().single { saved -> saved.id == "qa-mic-routine" }.steps.single().audio == null)
            }
        }
    }

    @Test fun layoutMatrix() {
        val originalScale = device.executeShellCommand("settings get system font_scale").trim().toFloatOrNull() ?: 1f
        try {
            device.executeShellCommand("wm density 160")
            device.executeShellCommand("settings put system accelerometer_rotation 0")
            device.setOrientationNatural()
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
                device.setOrientationLeft()
                awaitViewport(scenario, 820, 393, 1.5f)
                verifyHomeControls()
                capture("32-landscape-150percent")
            }
        } finally {
            device.setOrientationNatural()
            device.unfreezeRotation()
            device.executeShellCommand("wm user-rotation lock 0")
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
                device.findObject(UiSelector().className("android.widget.EditText")).click()
                var keyboardVisible = false
                for (attempt in 1..30) {
                    scenario.onActivity {
                        keyboardVisible = it.window.decorView.rootWindowInsets
                            ?.isVisible(WindowInsets.Type.ime()) == true
                    }
                    if (keyboardVisible) break
                    Thread.sleep(120)
                }
                assertTrue("Expected the on-screen keyboard for the question field", keyboardVisible)
                Thread.sleep(350)
                capture("33-typed-question-with-keyboard")
                val field = device.findObject(UiSelector().className("android.widget.EditText"))
                assertTrue(field.setText("What’s on today?"))
                assertTrue("The typed question should be visible in the form", field.text == "What’s on today?")
                tap("Ask")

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
        var observed = ""
        repeat(45) {
            device.waitForIdle(300)
            var ready = false
            scenario.onActivity {
                val actualScale = it.resources.configuration.fontScale
                val actualWidth = device.displayWidth
                val actualHeight = device.displayHeight
                observed = "${actualWidth}x$actualHeight at font scale $actualScale"
                ready = actualScale == scale && actualWidth == width && actualHeight == height
            }
            if (ready) return
            Thread.sleep(100)
        }
        throw AssertionError("The emulator did not apply ${width}x$height at font scale $scale. Observed $observed")
    }

    private fun verifyHomeControls() {
        for (label in listOf("Home", "Remember", "My day", "Guide", "Profile", "Ask")) {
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
