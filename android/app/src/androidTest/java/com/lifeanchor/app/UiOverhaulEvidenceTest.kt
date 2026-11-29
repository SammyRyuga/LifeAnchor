package com.lifeanchor.app

import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import android.widget.TimePicker
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.File
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiOverhaulEvidenceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val fixtures = File(instrumentation.targetContext.filesDir, "ui-overhaul")
    private val demoInvitation = "0123456789abcdef0123456789abcdef"

    @Test fun primaryAndMicUseTheOriginalStampAndFocus() {
        val context = instrumentation.targetContext
        instrumentation.runOnMainSync {
            for (fill in listOf(Palette.mint, Palette.yellow)) {
                val ripple = context.controlBackground(fill, offset = 2) as RippleDrawable
                val states = ripple.getDrawable(0) as StateListDrawable
                val enabled = android.R.attr.state_enabled
                for (state in listOf(intArrayOf(enabled), intArrayOf(enabled, android.R.attr.state_pressed))) {
                    ripple.state = state
                    val stamp = states.current as LayerDrawable
                    val depth = context.dp(2)
                    assertEquals(depth, stamp.getLayerInsetLeft(0))
                    assertEquals(depth, stamp.getLayerInsetTop(0))
                    assertEquals(depth, stamp.getLayerInsetRight(1))
                    assertEquals(depth, stamp.getLayerInsetBottom(1))
                    assertEquals(context.dp(11).toFloat(), (stamp.getDrawable(1) as GradientDrawable).cornerRadius, 0f)
                }
                ripple.state = intArrayOf(enabled, android.R.attr.state_focused)
                assertEquals(context.dp(11).toFloat(), (states.current as GradientDrawable).cornerRadius, 0f)
            }
        }
    }

    @Test fun settingsRendersTheOriginalMintOutlineAndShadow() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            for ((mode, label) in listOf(Appearance.LIGHT to "Light", Appearance.DARK to "Dark")) {
                val row = Rect()
                val card = Rect()
                var stroke = 0
                var sampleInset = 0
                scenario.onActivity { activity ->
                    activity.store.finishSetup("Alex")
                    activity.saveAppearance(mode)
                    activity.refreshAppearance()
                    activity.navigate(Screen.SETTINGS)
                }
                val file = "${mode.name.lowercase()}-settings"
                capture(file)
                scenario.onActivity { activity ->
                    val selected = activity.content.views().filterIsInstance<RadioButton>().single { it.text == label }
                    assertTrue(selected.isChecked)
                    val appearanceCard = generateSequence(selected.parent) { it.parent }
                        .filterIsInstance<View>().first { it.tag == "card" }
                    assertTrue(selected.getGlobalVisibleRect(row))
                    assertTrue(appearanceCard.getGlobalVisibleRect(card))
                    stroke = activity.dp(2)
                    sampleInset = activity.dp(8)
                }
                val screenshot = checkNotNull(BitmapFactory.decodeFile(File(fixtures, "$file.png").absolutePath))
                try {
                    val border = if (mode == Appearance.LIGHT) 0xFF21271F else 0xFF8B9D88
                    val shadow = if (mode == Appearance.LIGHT) 0xFF21271F else 0xFF101610
                    val y = row.centerY()
                    assertEquals("Selected radio fill", 0xFFB9E9A2.toInt(), screenshot.getPixel(row.right - sampleInset, y))
                    assertEquals("Card outline", border.toInt(), screenshot.getPixel(card.right - stroke - 1, y))
                    assertEquals("Card shadow", shadow.toInt(), screenshot.getPixel(card.right - 1, y))
                } finally {
                    screenshot.recycle()
                }
            }
        }
    }

    @Test fun activityEditorUsesMatchingDateAndTimeButtons() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.store.finishSetup("Alex")
                activity.store.autoSpeak = false
                activity.navigate(Screen.LOCAL_ACTIVITY)
                activity.content.control("Add an activity or appointment").performClick()
            }
            capture("19-add-activity")
            val selected = Rect()
            scenario.onActivity { activity ->
                val tab = activity.window.decorView.control("My day")
                assertTrue(tab.isSelected)
                assertTrue(tab.getGlobalVisibleRect(selected))
            }
            val screenshot = checkNotNull(BitmapFactory.decodeFile(File(fixtures, "19-add-activity.png").absolutePath))
            try {
                assertEquals("Selected tab fill", 0xFFB9E9A2.toInt(),
                    screenshot.getPixel(selected.left + selected.width() / 8, selected.centerY()))
            } finally {
                screenshot.recycle()
            }
            lateinit var time: EditText
            scenario.onActivity { activity ->
                val dateButton = activity.content.control("Choose date")
                val timeButton = activity.content.control("Choose time")
                for (button in listOf(dateButton, timeButton)) {
                    val row = button.parent as LinearLayout
                    val field = row.getChildAt(0) as EditText
                    assertEquals(activity.dp(48), button.measuredWidth)
                    assertEquals(activity.dp(48), button.measuredHeight)
                    assertEquals(activity.dp(8), (button.layoutParams as LinearLayout.LayoutParams).marginStart)
                    assertEquals(field.top, button.top)
                    assertEquals("", button.text.toString())
                }
                time = (timeButton.parent as LinearLayout).getChildAt(0) as EditText
                timeButton.performClick()
            }
            capture("20-activity-time-picker")
            scenario.onActivity { activity ->
                val dialog = checkNotNull(activity.activePanel?.window?.decorView)
                val picker = dialog.views().filterIsInstance<TimePicker>().single()
                picker.hour = 16
                picker.minute = 20
                dialog.control("Use this time").performClick()
                assertEquals(LocalTime.of(16, 20), activity.readTime(time.text.toString()))
                activity.content.control("Choose date").performClick()
            }
            capture("21-activity-date-picker")
            scenario.onActivity { activity ->
                val dialog = checkNotNull(activity.activePanel?.window?.decorView)
                dialog.control("Use this date").performClick()
            }
        }
    }

    @Test fun capturesHomeWithoutTutorial() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.store.finishSetup("Alex")
                activity.store.autoSpeak = false
                activity.navigate(Screen.HOME)
            }
            capture("17-home")
        }
    }

    @Test fun capturesCompactMicrophoneAppearance() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.openPanel("Compact microphone controls") {
                    val examples = listOf("Ready to listen" to null, "Listening" to VoiceInputPhase.LISTENING,
                        "Reviewing words" to VoiceInputPhase.PROCESSING)
                    examples.forEach { (label, phase) ->
                        eyebrow(label)
                        val input = field("Question", "Type a question")
                        val row = accessoryRow(input)
                        MicrophoneControl(row, activity.voice, "Ask aloud", iconOnly = true) {}.update(phase)
                        gap(UiSpace.S)
                    }
                }
            }
            capture("18-compact-microphone")
            scenario.onActivity { activity ->
                val decor = checkNotNull(activity.activePanel?.window?.decorView)
                val ready = decor.control("Ask aloud")
                assertEquals(activity.dp(48), ready.measuredWidth)
                assertEquals(activity.dp(48), ready.measuredHeight)
                assertTrue(ready.isEnabled)
                assertTrue(decor.control("Finish listening").isEnabled)
                assertTrue(!decor.control("Checking your words…").isEnabled)
            }
        }
    }

    @Test fun capturesMarkedSurfacesAndVerifiesActionBounds() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun screen(destination: Screen, file: String) {
                scenario.onActivity { it.navigate(destination) }
                capture(file)
            }

            scenario.onActivity { activity ->
                activity.store.finishSetup("Alex")
                activity.store.autoSpeak = false
                activity.navigate(Screen.HOME)
                activity.openPanel("Invite someone you trust") { dialog ->
                    renderInvitationContent(demoInvitation, "Alex", ProfileAvatar.SUNRISE) {}
                    action("Close") { dialog.dismiss() }
                }
            }
            capture("01-invitation")
            scenario.onActivity { activity ->
                val decor = checkNotNull(activity.activePanel?.window?.decorView)
                val image = decor.views().filterIsInstance<ImageView>().single {
                    it.contentDescription?.startsWith("Family invitation QR code") == true
                }
                val bitmap = (image.drawable as BitmapDrawable).bitmap
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val decoded = QRCodeReader().decode(BinaryBitmap(
                    HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)),
                ))
                assertEquals(demoInvitation, FamilyInvitation.fromQr(decoded.text))
                assertEquals(android.graphics.Color.WHITE, bitmap.getPixel(0, 0))
                val area = checkNotNull(decor.views().filterIsInstance<ScrollView>().firstOrNull())
                area.scrollTo(0, area.getChildAt(0).height)
            }
            capture("02-invitation-footer")
            scenario.onActivity { activity ->
                val decor = checkNotNull(activity.activePanel?.window?.decorView)
                val close = decor.control("Close")
                val visible = Rect()
                assertTrue("Close must be reachable within the dialog", close.getGlobalVisibleRect(visible))
                assertTrue(visible.height() >= activity.dp(48))
                close.performClick()
                activity.navigate(Screen.CONNECTED)
                activity.content.removeAllViews()
                with(activity.content) {
                    illustratedHeading("Shared questions", R.drawable.illustration_trusted)
                    gap(UiSpace.XS)
                    supporting("Review and answer the questions shared with you.")
                    sharedConnection(CloudRole.PRIYA, "Morgan")
                    action("Refresh requests") {}
                    emptySharedQuestions()
                    action("Back to Family sharing") {}
                }
            }
            capture("03-shared-questions")
            screen(Screen.WELCOME, "04-welcome")
            screen(Screen.LANGUAGE, "05-answer-language")
            scenario.onActivity { activity ->
                activity.content.views().filterIsInstance<RadioButton>().forEach {
                    assertTrue("Language choices have a 48 dp touch target", it.measuredHeight >= activity.dp(48))
                }
                activity.startTutorial(Screen.HOME)
            }
            capture("06-tutorial-home")
            scenario.onActivity { it.moveTutorial(1) }
            capture("07-tutorial-remember")
            scenario.onActivity { it.moveTutorial(2) }
            capture("08-tutorial-day")
            scenario.onActivity { it.finishTutorial() }
            screen(Screen.SETTINGS, "09-settings")
            screen(Screen.PLANS_PREVIEW, "10-plans")
            screen(Screen.ABOUT, "11-about")
            screen(Screen.PROFILE, "12-profile")
            scenario.onActivity { activity ->
                activity.content.control("Edit profile picture").performClick()
                assertTrue("Avatar chooser should remain available", activity.activePanel != null)
                activity.activePanel?.dismiss()
            }

            screen(Screen.LOCAL_MEMORY, "13-memory-editor")
            scenario.onActivity { activity ->
                val nameMic = activity.content.views().filterIsInstance<Button>().single {
                    it.contentDescription?.startsWith("Dictate name") == true
                }
                assertTrue(nameMic.measuredWidth >= activity.dp(48) && nameMic.measuredHeight >= activity.dp(48))
                assertTrue(activity.content.views().filterIsInstance<TextView>().none {
                    it.text == "Review transcript" && it.visibility == View.VISIBLE
                })
                activity.content.control("Choose date").requestRectangleOnScreen(Rect(0, 0, 40, activity.dp(48)), true)
            }
            capture("14-memory-date")
            screen(Screen.LOCAL_ACTIVITY, "15-activities")
            screen(Screen.LOCAL_ROUTINE, "16-routine-editor")
        }
    }

    private fun View.control(name: String): Button =
        views().filterIsInstance<Button>().single { it.text == name || it.contentDescription == name }

    private fun View.views(): Sequence<View> = sequence {
        yield(this@views)
        if (this@views is ViewGroup) for (index in 0 until childCount) yieldAll(getChildAt(index).views())
    }

    private fun capture(label: String) {
        instrumentation.waitForIdleSync()
        device.waitForIdle(2_500)
        // The screenshot reads the compositor, which can still have the previous UI frame.
        Thread.sleep(180)
        assertTrue("Could not capture $label", (fixtures.isDirectory || fixtures.mkdirs()) &&
            device.takeScreenshot(File(fixtures, "$label.png")))
    }
}
