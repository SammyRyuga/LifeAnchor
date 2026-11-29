package com.lifeanchor.app

import android.graphics.Color
import android.view.View
import android.widget.Button
import android.widget.LinearLayout

internal data class TutorialSession(val destination: Screen, val step: Int)

internal data class TourStep(val screen: Screen, val heading: String, val instruction: String)

internal val tourSteps = listOf(
    TourStep(Screen.HOME, "Ask a question", "Try asking or typing “Where are the example glasses?”"),
    TourStep(Screen.REMEMBER, "Save a memory", "Tap Quick memory to try saving an example."),
    TourStep(Screen.DAY, "Check your day", "Tap Choose a date to explore the calendar."),
    TourStep(Screen.GUIDE_LIST, "Follow a routine", "Tap the example routine to try its controls."),
    TourStep(Screen.PROFILE, "Find Family sharing", "Tap Family sharing to see what connecting a trusted person does."),
)

internal fun MainActivity.renderTutorial(session: TutorialSession) {
    val step = tourSteps[session.step]
    content.card(Palette.blue) {
        eyebrow("Practice ${session.step + 1} of ${tourSteps.size}")
        heading(step.heading)
        gap(UiSpace.XS)
        copy(step.instruction)
        gap(UiSpace.S)
        supporting("Practice examples aren’t saved or shared.")
        val sideBySide = session.step > 0 && resources.configuration.fontScale <= 1.3f &&
            resources.configuration.screenWidthDp >= 360
        val controls = if (sideBySide) LinearLayout(context).apply { isBaselineAligned = false }.also { addView(it) } else this
        val advance = if (session.step < tourSteps.lastIndex) {
            controls.action("Next", Tone.PRIMARY) { moveTutorial(session.step + 1) }
        } else {
            controls.action("Finish tutorial", Tone.PRIMARY, ::finishTutorial)
        }
        val back = if (session.step > 0) controls.action("Back") { moveTutorial(session.step - 1) } else null
        if (sideBySide) listOfNotNull(advance, back).forEachIndexed { index, button: Button ->
            button.minimumHeight = dp(UiSpace.PRIMARY)
            button.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, if (index == 0) 1.4f else 1f)
                .apply {
                    topMargin = dp(UiSpace.S)
                    if (index > 0) marginStart = dp(UiSpace.S)
                }
        }
        action("Skip tutorial", Tone.TEXT, ::finishTutorial)
    }
    content.gap(16)
    when (step.screen) {
        Screen.HOME -> renderHome()
        Screen.REMEMBER -> renderRemember()
        Screen.DAY -> renderDay()
        Screen.GUIDE_LIST -> renderGuideList()
        Screen.PROFILE -> renderProfile()
        else -> Unit
    }
}

internal fun View.practiceHighlight() {
    foreground = context.surface(Color.TRANSPARENT, Palette.focus.color, 2)
}

internal fun MainActivity.practiceQuestion() = openPanel("Practice answer") { dialog ->
    eyebrow("From an example memory")
    val answer = if (store.language == Language.HINDI) "चश्मा मेज़ पर है।" else "The example glasses are on the table."
    copy(answer)
    listenControl("Listen", status()) { answer }
    action("Done", Tone.PRIMARY) { dialog.dismiss() }
}

internal fun MainActivity.practiceMemory() = openPanel("Practice saving a memory") { dialog ->
    field("What would you like to remember?", initial = "Example glasses")
    field("What should LifeAnchor tell you later?", initial = "On the table")
    val feedback = status()
    action("Save practice memory", Tone.PRIMARY) {
        feedback.text = "Practice complete. Your own memories haven’t changed."
    }
    action("Done", Tone.TEXT) { dialog.dismiss() }
}

internal fun MainActivity.practiceRoutine() = openPanel("Practice routine · Get ready") { dialog ->
    val instruction = heading("Step 1 of 2. Choose your clothes.")
    action("Next routine step", Tone.PRIMARY) {
        instruction.text = "Step 2 of 2. Put on your shoes."
    }
    listenControl("Repeat step", status()) { instruction.text.toString() }
    action("Done", Tone.TEXT) { dialog.dismiss() }
}

internal fun MainActivity.practiceFamilySharing() = openPanel("Practice Family sharing") { dialog ->
    illustration(R.drawable.illustration_family_invite, 66)
    copy("Choose Start a family to invite someone you trust. Choose Join a family if they’ve sent you an invitation. You decide which questions to send.")
    action("Done", Tone.PRIMARY) { dialog.dismiss() }
}
