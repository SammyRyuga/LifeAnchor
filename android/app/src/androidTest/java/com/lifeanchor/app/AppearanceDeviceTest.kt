package com.lifeanchor.app

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext

    private fun View.children(): Sequence<View> = sequence {
        yield(this@children)
        if (this@children is ViewGroup) for (i in 0 until childCount) yieldAll(getChildAt(i).children())
    }

    @Test fun switchesInPlaceAndKeepsLocalDataAndDraft() {
        val original = context.appearance()
        context.saveAppearance(Appearance.SYSTEM)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity {
                    it.store.finishSetup("My space")
                    it.store.saveRoutine(Routine("theme-routine", "Get ready", emptyList(),
                        listOf(RoutineStep("Choose your clothes."), RoutineStep("Put on your shoes.")), 1))
                    it.store.saveProgress(Progress("theme-routine", 1, true))
                    it.navigate(Screen.SETTINGS)
                    val content = it.content
                    val options = content.children().filterIsInstance<RadioButton>().associateBy { radio -> radio.text.toString() }
                    assertTrue(options.getValue("Use device settings").isChecked)
                    options.getValue("Dark").performClick()
                    assertSame(content, it.content)
                    assertTrue(options.getValue("Dark").isChecked)
                    assertEquals(0xFFF6F2E5.toInt(), content.children().filterIsInstance<TextView>().first().currentTextColor)
                    assertEquals(Progress("theme-routine", 1, true), it.store.progress("theme-routine"))
                    it.navigate(Screen.LOCAL_MEMORY)
                    val editor = it.content
                    val field = editor.children().filterIsInstance<EditText>().first()
                    field.setText("Unsaved glasses note")
                    field.setSelection(4)
                    it.saveAppearance(Appearance.LIGHT)
                    it.refreshAppearance()
                    assertSame(editor, it.content)
                    assertEquals("Unsaved glasses note", field.text.toString())
                    assertEquals(4, field.selectionStart)
                    assertEquals(0xFF21271F.toInt(), field.currentTextColor)
                    it.saveAppearance(Appearance.DARK)
                }
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity {
                    assertEquals(Appearance.DARK, it.appearance())
                    assertTrue(Palette.dark)
                    assertEquals(Progress("theme-routine", 1, true), it.store.progress("theme-routine"))
                }
            }
        } finally {
            context.saveAppearance(original)
        }
    }

    @Test fun capturesBothThemes() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("captureAppearance") == "true")
        val original = context.appearance()
        val folder = File(context.filesDir, "appearance-evidence")
        check(folder.isDirectory || folder.mkdirs())
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity {
                    it.store.finishSetup()
                    it.store.autoSpeak = false
                    it.store.saveMemory(Memory("theme-glasses", Category.OBJECT, "Glasses", "On the hall shelf.",
                        emptyList(), null, 1, recordedByYou = true))
                }
                for (mode in listOf(Appearance.LIGHT, Appearance.DARK)) {
                    for ((name, screen) in listOf("home" to Screen.HOME, "remember" to Screen.REMEMBER, "settings" to Screen.SETTINGS)) {
                        scenario.onActivity {
                            it.saveAppearance(mode)
                            it.refreshAppearance()
                            it.navigate(screen)
                        }
                        device.waitForIdle(1_000)
                        Thread.sleep(250)
                        assertTrue(device.takeScreenshot(File(folder, "${mode.name.lowercase()}-$name.png")))
                    }
                }
            }
        } finally {
            context.saveAppearance(original)
        }
    }

    @Test fun systemChangesRecolorAnOpenEditor() {
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("testSystemAppearance") == "true")
        val original = context.appearance()
        val originalSystem = device.executeShellCommand("cmd uimode night").trim().substringAfterLast(' ')
        org.junit.Assume.assumeTrue(originalSystem in setOf("yes", "no", "auto"))
        context.saveAppearance(Appearance.SYSTEM)
        try {
            device.executeShellCommand("cmd uimode night no")
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var field: EditText
                scenario.onActivity {
                    it.store.finishSetup()
                    it.navigate(Screen.LOCAL_MEMORY)
                    field = it.content.children().filterIsInstance<EditText>().first()
                    field.setText("Unsubmitted system-theme note")
                }
                for (dark in listOf(true, false)) {
                    device.executeShellCommand("cmd uimode night ${if (dark) "yes" else "no"}")
                    val expected = if (dark) 0xFFF6F2E5.toInt() else 0xFF21271F.toInt()
                    var updated = false
                    for (attempt in 1..20) {
                        scenario.onActivity { updated = field.currentTextColor == expected }
                        if (updated) break
                        Thread.sleep(150)
                    }
                    assertTrue("The editor recolors without recreation", updated)
                    scenario.onActivity {
                        assertSame(field, it.content.children().filterIsInstance<EditText>().first())
                        assertEquals("Unsubmitted system-theme note", field.text.toString())
                    }
                }
            }
        } finally {
            context.saveAppearance(original)
            device.executeShellCommand("cmd uimode night $originalSystem")
        }
    }
}
