package com.lifeanchor.app

import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinalUiPolishTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val fixtures = File(instrumentation.targetContext.filesDir, "final-ui-polish")
    private val dentist = "go to the dentist"

    @Test fun capturePhasesStayAttachedAndReviewPreservesTheWholeTranscript() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val phrase = dentist
            for (theme in listOf(Appearance.LIGHT, Appearance.DARK)) {
                val suffix = theme.name.lowercase()
                lateinit var capture: CapturePresentation
                var buttonBounds = Rect()
                var activeHeight = 0
                scenario.onActivity { activity ->
                    activity.store.finishSetup("Alex")
                    activity.saveAppearance(theme)
                    activity.refreshAppearance()
                    activity.navigate(Screen.LOCAL_ACTIVITY)
                    capture = activity.content.nodes().filterIsInstance<CapturePresentation>().single()
                    assertEquals(View.GONE, capture.visibility)
                }
                instrumentation.waitForIdleSync()
                scenario.onActivity { activity ->
                    buttonBounds = activity.content.control("Add an activity or appointment").bounds()
                    capture.phase(VoiceInputPhase.PREPARING)
                }
                instrumentation.waitForIdleSync()
                scenario.onActivity { activeHeight = capture.height; capture.phase(VoiceInputPhase.LISTENING) }
                scenario.onActivity { activity ->
                    assertTrue(activeHeight > 0)
                    assertEquals(activeHeight, capture.height)
                    assertEquals(buttonBounds, activity.content.control("Add an activity or appointment").bounds())
                    val cancel = capture.control("Cancel dictation")
                    assertTrue(cancel.height >= activity.dp(48) && cancel.width >= activity.dp(48))
                    val stop = activity.content.control("Finish listening")
                    assertEquals(activity.dp(48), stop.width)
                    capture.requestRectangleOnScreen(Rect(0, 0, capture.width, capture.height), true)
                    capture.partial("Example partial words ".repeat(35))
                }
                capture("09-activities-listening-$suffix")
                scenario.onActivity { capture.phase(VoiceInputPhase.PROCESSING) }
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    assertEquals(activeHeight, capture.height)
                    capture.control("Cancel dictation").performClick()
                    assertTrue(capture.hasText("Cancelled."))
                    assertFalse(capture.nodes().filterIsInstance<Button>().any { it.text == "Review transcript" })
                    capture.status("Couldn’t hear you. Try again or type instead.")
                    assertTrue(capture.hasText("Couldn’t hear you. Try again or type instead."))
                    capture.status("On-device speech isn’t available on this phone.")
                    assertTrue(capture.hasText("On-device speech isn’t available on this phone."))
                    capture.status("Microphone access was denied. You can type instead.")
                    assertTrue(capture.hasText("Microphone access was denied. You can type instead."))
                    capture.transcript(phrase)
                }
                capture("07-activities-ready-$suffix")
                scenario.onActivity { activity ->
                    val before = activity.store.events().size
                    capture.control("Review transcript").performClick()
                    assertTrue(activity.content.hasText(phrase))
                    assertTrue(activity.content.hasText("No activity to save"))
                    assertEquals(before, activity.store.events().size)
                }
                capture("08-activity-review-$suffix")
                scenario.onActivity { activity ->
                    activity.content.control("Enter details by hand").performClick()
                    assertTrue(activity.content.nodes().filterIsInstance<EditText>().any { it.text.toString() == phrase })
                    assertTrue(activity.content.control("Choose date").isEnabled)
                    assertTrue(activity.content.control("Choose time").isEnabled)
                    val timeLabel = activity.content.nodes().filterIsInstance<TextView>().first { it.text == "Time" }
                    assertTrue(activity.content.findViewById<EditText>(timeLabel.labelFor).text.isEmpty())
                }
                capture("11-manual-activity-$suffix")
            }
        }
    }

    @Test fun routineAndMemoryCapturesApplyOnlyToTheirOwnField() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.store.finishSetup("Alex")
                activity.saveAppearance(Appearance.LIGHT)
                activity.refreshAppearance()
                activity.navigate(Screen.LOCAL_ROUTINE)
            }
            capture("05-routine-editor-light")
            scenario.onActivity { activity ->
                val host = activity.content
                val name = host.captureFor("Dictate routine name")
                val aliases = host.captureFor("Dictate other routine names")
                val steps = host.captureFor("Dictate a draft")
                name.input().setText("Morning tea")
                aliases.input().setText("First cup")
                steps.input().setText("Set out the cup.")
                val transcript = "Set the kettle by the blue mug. ".repeat(20).trim()
                name.transcript(transcript)
                assertEquals(2, name.nodes().filterIsInstance<TextView>().single { it.text.toString() == transcript }.maxLines)
                name.control("Review transcript").performClick()
                val panel = checkNotNull(activity.activePanel?.window?.decorView)
                assertEquals(Int.MAX_VALUE, panel.nodes().filterIsInstance<TextView>().single { it.text.toString() == transcript }.maxLines)
                panel.control("Cancel").performClick()
                assertEquals("Morning tea", name.input().text.toString())
                val expectedAlias = "Breakfast tea, Cup of tea"
                aliases.transcript(expectedAlias)
                aliases.control("Review transcript").performClick()
                checkNotNull(activity.activePanel?.window?.decorView).control("Use these words").performClick()
                assertEquals(expectedAlias, aliases.input().text.toString())
                assertEquals("Morning tea", name.input().text.toString())
                assertEquals("Set out the cup.", steps.input().text.toString())
                assertTrue(name.hasText(transcript))
                name.transcript("Tea time")
                name.control("Review transcript").performClick()
                checkNotNull(activity.activePanel?.window?.decorView).control("Use these words").performClick()
                assertEquals("Tea time", name.input().text.toString())
                steps.transcript("Put on your shoes")
                steps.control("Review transcript").performClick()
                checkNotNull(activity.activePanel?.window?.decorView).control("Use these words").performClick()
                assertTrue(steps.input().text.toString().contains("Put on your shoes"))
                assertTrue(steps.input().text.toString().startsWith("Set out the cup."))
                host.control("Use these draft steps").performClick()
                val step = host.captureFor("Dictate step 1 instructions")
                step.transcript("Lay out the mug.")
                step.control("Review transcript").performClick()
                checkNotNull(activity.activePanel?.window?.decorView).control("Use these words").performClick()
                assertEquals("Lay out the mug.", step.input().text.toString())
                assertEquals(expectedAlias, aliases.input().text.toString())
                assertTrue(activity.store.routines().none { it.name == "Tea time" })
                activity.navigate(Screen.LOCAL_MEMORY)
                val memoryName = activity.content.captureFor("Dictate name")
                val memoryDetails = activity.content.captureFor("Dictate answer")
                memoryName.input().setText("Blue mug")
                memoryDetails.transcript("On the kitchen shelf")
                memoryDetails.control("Review transcript").performClick()
                checkNotNull(activity.activePanel?.window?.decorView).control("Use these words").performClick()
                assertEquals("Blue mug", memoryName.input().text.toString())
                assertEquals("On the kitchen shelf", memoryDetails.input().text.toString())
                assertTrue(activity.store.memories().none { it.name == "Blue mug" })
            }
            capture("12-memory-fields-light")
            scenario.onActivity { activity ->
                activity.saveAppearance(Appearance.DARK)
                activity.refreshAppearance()
                activity.navigate(Screen.LOCAL_ROUTINE)
            }
            capture("05-routine-editor-dark")
        }
    }

    @Test fun activityQuickMemoryLocationAndReplyKeepDictationLocalUntilSave() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val memory = Memory("polish-location", Category.OBJECT, "Wallet", "On the table", emptyList(),
                null, System.currentTimeMillis(), recordedByYou = true, locationKnown = true)
            scenario.onActivity { activity ->
                activity.store.finishSetup("Alex")
                activity.saveAppearance(Appearance.LIGHT)
                activity.refreshAppearance()
                activity.navigate(Screen.LOCAL_ACTIVITY)
                activity.content.control("Add an activity or appointment").performClick()
                val title = activity.content.captureFor("Dictate activity title")
                title.applyTranscript(activity, "Morning walk")
                assertEquals("Morning walk", title.input().text.toString())
                assertFalse(activity.store.events().any { it.title == "Morning walk" })
                activity.navigate(Screen.QUICK_MEMORY)
                activity.content.control("Type something to remember").performClick()
                val name = activity.content.captureFor("Dictate what to remember")
                val detail = activity.content.captureFor("Dictate what LifeAnchor should say")
                name.applyTranscript(activity, "Green bag")
                detail.applyTranscript(activity, "Beside the front door")
                assertEquals("Green bag", name.input().text.toString())
                assertEquals("Beside the front door", detail.input().text.toString())
                activity.store.saveMemory(memory)
                activity.renderLocationUpdate(memory, "", Screen.REMEMBER)
                val location = activity.content.captureFor("Say the new location")
                location.applyTranscript(activity, "Inside the desk drawer")
                assertEquals("Inside the desk drawer", location.input().text.toString())
                assertEquals("On the table", activity.store.memories().single { it.id == memory.id }.detail)
                activity.navigate(Screen.HOME)
                val request = Question("polish-reply", "memory:wallet", "Where is my wallet?",
                    activity.today().toString(), System.currentTimeMillis())
                activity.renderFamilyReply(request)
                val reply = activity.content.captureFor("Dictate reply")
                reply.applyTranscript(activity, "Inside the desk drawer")
                assertEquals("Inside the desk drawer", reply.input().text.toString())
                assertFalse(activity.store.questions().any { it.id == request.id })
            }
            capture("14-shared-reply-light")
        }
    }

    @Test fun quickMemoryEditorAndItsCancelButtonAreBoxed() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            for (theme in listOf(Appearance.LIGHT, Appearance.DARK)) {
                val suffix = theme.name.lowercase()
                scenario.onActivity { activity ->
                    activity.store.finishSetup("Alex")
                    activity.saveAppearance(theme)
                    activity.refreshAppearance()
                    activity.navigate(Screen.QUICK_MEMORY)
                    assertEquals(Palette.surface.color, activity.content.control("Open detailed editor").fill())
                }
                capture("10-quick-memory-$suffix")
                scenario.onActivity { activity ->
                    val capture = activity.content.nodes().filterIsInstance<CapturePresentation>().single()
                    capture.phase(VoiceInputPhase.LISTENING)
                    capture.partial("My glasses are on the shelf")
                }
                capture("01-quick-memory-listening-$suffix")
                scenario.onActivity { activity ->
                    activity.content.control("Cancel dictation").performClick()
                    assertTrue(activity.content.hasText("Cancelled."))
                    assertTrue(activity.store.memories().none { it.name == "Example glasses" })
                    activity.content.control("Open detailed editor").performClick()
                    assertTrue(activity.content.hasText("Add a memory"))
                }
            }
        }
    }

    @Test fun homeActionConsentAndRememberCardStayAligned() {
        val memory = Memory("final-polish-mug", Category.OBJECT, "Example mug", "On the shelf.",
            emptyList(), null, 1_799_999_999_999, recordedByYou = true, locationKnown = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            for (theme in listOf(Appearance.LIGHT, Appearance.DARK)) {
                val suffix = theme.name.lowercase()
                var questions = 0
                scenario.onActivity { activity ->
                    activity.store.finishSetup("Alex")
                    activity.store.autoSpeak = false
                    activity.saveAppearance(theme)
                    activity.refreshAppearance()
                    activity.navigate(Screen.HOME)
                    questions = activity.store.questions().size
                    val input = activity.content.nodes().filterIsInstance<EditText>().first()
                    input.setText("Where is my raincoat?")
                    activity.content.control("Ask").performClick()
                }
                scenario.onActivity { activity ->
                    val keepPrivate = activity.content.control("Keep this private")
                    val listen = activity.content.control("Listen")
                    listen.requestRectangleOnScreen(Rect(0, 0, listen.width, listen.height), true)
                    assertEquals(questions, activity.store.questions().size)
                    assertAligned(activity.content.control("Share question"), keepPrivate, listen)
                }
                capture("02-home-consent-$suffix")
                scenario.onActivity { activity ->
                    activity.content.control("Keep this private").performClick()
                    assertEquals(questions, activity.store.questions().size)
                    activity.store.saveMemory(memory)
                    activity.navigate(Screen.REMEMBER)
                }
                scenario.onActivity { activity ->
                    val card = activity.content.nodes().filterIsInstance<LinearLayout>()
                        .first { it.tag == "card" && it.hasText("Example mug") }
                    val update = card.control("Update location")
                    update.requestRectangleOnScreen(Rect(0, 0, update.width, update.height), true)
                    assertAligned(card.control("Listen"), card.control("Edit memory"), update)
                }
                capture("04-remember-actions-$suffix")
            }
        }
    }

    @Test fun playbackStateAndConfirmedSignOutUseTheirOwnControls() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            for (theme in listOf(Appearance.LIGHT, Appearance.DARK)) {
                val suffix = theme.name.lowercase()
                var accepted = 0
                lateinit var listen: ListenControl
                lateinit var question: EditText
                lateinit var keepPrivate: Button
                var listenBounds = Rect()
                var questionBounds = Rect()
                scenario.onActivity { activity ->
                    activity.store.finishSetup("Alex")
                    activity.store.autoSpeak = false
                    activity.saveAppearance(theme)
                    activity.refreshAppearance()
                    activity.navigate(Screen.HOME)
                    activity.content.removeAllViews()
                    question = activity.content.field("Your question", "Type a question")
                    activity.content.card {
                        eyebrow("No clear record")
                        heading("I don’t have that saved.")
                        copy("Where is my raincoat?")
                        action("Share question") {}
                        keepPrivate = action("Keep this private") {}
                        listen = listenControl("Listen") { "I don’t have that saved." }
                    }
                }
                scenario.onActivity {
                    assertAligned(keepPrivate, listen.button)
                    listenBounds = listen.button.bounds()
                    questionBounds = question.bounds()
                    listen.renderPlayback(true)
                }
                scenario.onActivity {
                    assertEquals("Stop speaking", listen.button.text)
                    if (android.os.Build.VERSION.SDK_INT >= 30) assertEquals("Speaking", listen.button.stateDescription)
                    assertEquals(listenBounds, listen.button.bounds())
                    assertEquals(questionBounds, question.bounds())
                }
                capture("03-home-playback-state-$suffix")
                scenario.onActivity { activity ->
                    listen.renderPlayback(false)
                    assertEquals("Listen again", listen.button.text)
                    activity.navigate(Screen.CONNECTED)
                    activity.content.removeAllViews()
                    activity.content.illustratedHeading("Family sharing", R.drawable.illustration_family_invite)
                    activity.content.card {
                        heading("Signed in as Alex")
                        familyRole(CloudRole.ASHA)
                        action("Shared questions", Tone.PRIMARY) {}
                        action("Invite someone you trust") {}
                    }
                    activity.familySignOutAction(activity.content) { accepted++ }
                }
                capture("06-family-sign-out-$suffix")
                scenario.onActivity { activity ->
                    val signOut = activity.content.control("Sign out")
                    assertEquals(Palette.rose.color, signOut.fill())
                    assertTrue(signOut.height >= activity.dp(48))
                    signOut.performClick()
                    assertEquals(0, accepted)
                    val dialog = checkNotNull(activity.activePanel?.window?.decorView)
                    assertEquals(Palette.rose.color, dialog.control("Sign out").fill())
                    assertEquals(Palette.surface.color, dialog.control("Stay signed in").fill())
                }
                capture("13-sign-out-confirmation-$suffix")
                scenario.onActivity { activity ->
                    checkNotNull(activity.activePanel?.window?.decorView).control("Stay signed in").performClick()
                    assertEquals(0, accepted)
                    activity.content.control("Sign out").performClick()
                    checkNotNull(activity.activePanel?.window?.decorView).control("Sign out").performClick()
                    assertEquals(1, accepted)
                }
            }
        }
    }

    private fun capture(label: String) {
        instrumentation.waitForIdleSync()
        device.waitForIdle(2_500)
        Thread.sleep(180)
        assertTrue((fixtures.exists() || fixtures.mkdirs()) && device.takeScreenshot(File(fixtures, "$label.png")))
    }

    private fun View.nodes(): Sequence<View> = sequence {
        yield(this@nodes)
        if (this@nodes is ViewGroup) for (index in 0 until childCount) yieldAll(getChildAt(index).nodes())
    }

    private fun View.hasText(label: String): Boolean = nodes().filterIsInstance<TextView>().any { it.text.toString() == label }

    private fun View.control(label: String): Button = nodes().filterIsInstance<Button>().first {
        it.text.toString() == label || it.contentDescription?.toString() == label
    }

    private fun View.captureFor(label: String): CapturePresentation = nodes().filterIsInstance<CapturePresentation>().first {
        val parent = it.parent as LinearLayout
        val row = parent.getChildAt(parent.indexOfChild(it) - 1)
        row.nodes().filterIsInstance<Button>().any { button -> button.contentDescription?.startsWith(label) == true }
    }

    private fun CapturePresentation.applyTranscript(activity: MainActivity, words: String) {
        transcript(words)
        control("Review transcript").performClick()
        checkNotNull(activity.activePanel?.window?.decorView).control("Use these words").performClick()
    }

    private fun CapturePresentation.input(): EditText {
        val parent = parent as LinearLayout
        return parent.getChildAt(parent.indexOfChild(this) - 1).nodes().filterIsInstance<EditText>().single()
    }

    private fun View.bounds(): Rect = Rect(left, top, right, bottom)

    private fun Button.fill(): Int {
        val states = (background as RippleDrawable).getDrawable(0) as StateListDrawable
        return (states.current as GradientDrawable).color!!.defaultColor
    }

    private fun assertAligned(vararg buttons: Button) {
        val first = buttons.first()
        buttons.forEach {
            assertEquals(first.left, it.left)
            assertEquals(first.right, it.right)
            assertEquals(first.height, it.height)
            if (it.compoundDrawablesRelative[0] != null) {
                assertEquals(it.compoundPaddingStart, it.compoundPaddingEnd)
            }
        }
    }
}
