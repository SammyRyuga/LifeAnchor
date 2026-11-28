package com.lifeanchor.app

import android.widget.LinearLayout
import android.view.View

internal data class TutorialSession(val destination: Screen, val step: Int)

private val practiceTitles = listOf("Ask and listen", "When a record is missing", "Follow a routine", "Find Home")

internal fun MainActivity.renderTutorial(step: Int) = with(content) {
    if (step < 0) {
        illustratedHeading("How to use Life Anchor", R.drawable.illustration_tutorial)
        copy("Practice asking, listening, and following a routine. The examples stay here in the tutorial.")
        action("Start tutorial", Tone.PRIMARY) { moveTutorial(0) }
    } else {
        val current = step.coerceIn(practiceTitles.indices)
        eyebrow("Practice · ${current + 1} of ${practiceTitles.size}")
        heading(practiceTitles[current])
        card {
            eyebrow("Practice example")
            when (current) {
                0 -> practiceQuestion(this)
                1 -> practiceMissing()
                2 -> practiceRoutine(this)
                3 -> {
                    copy("Tap Home whenever you want to return to the main screen.")
                    val feedback = status()
                    action("Home", Tone.PRIMARY) {
                        feedback.text = "Example Home. This is where you can ask a question or open your records."
                    }
                }
            }
        }
        action(if (current == practiceTitles.lastIndex) "Finish tutorial" else "Next", Tone.TEXT) {
            if (current == practiceTitles.lastIndex) finishTutorial() else moveTutorial(current + 1)
        }
    }
    action("Back", Tone.TEXT) { moveTutorial(step - 1) }
    action("Skip tutorial", Tone.TEXT) { finishTutorial() }
}

private fun MainActivity.practiceQuestion(host: LinearLayout) = with(host) {
    copy("Tap the practice question to see how a saved answer looks.")
    val reply = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    action("Where are the example glasses?", Tone.PRIMARY) {
        if (reply.childCount == 0) reply.apply {
            val answer = if (store.language == Language.HINDI) {
                "अभ्यास का उदाहरण। चश्मा मेज़ पर है।"
            } else "Practice example. The glasses are on the table."
            copy(answer)
            copy("From the example memory")
            val feedback = status()
            action("Listen again") { speak(answer, feedback) }
        }
    }
    addView(reply)
}

private fun LinearLayout.practiceMissing() {
    copy("Example question: Did I have lunch today?")
    copy("There’s no lunch entry for today. You can ask someone you trust or keep the question private.")
    val feedback = status()
    action("Practice asking someone", Tone.PRIMARY) {
        feedback.text = "In the app, you review your question before sharing. This example stayed private."
    }
    action("Keep this private") { feedback.text = "The example question stayed private." }
}

private fun MainActivity.practiceRoutine(host: LinearLayout) = with(host) {
    copy("Example routine: Get ready")
    val step = status("Step 1 of 2. Choose your clothes.")
    lateinit var next: android.widget.Button
    next = action("Next routine step", Tone.PRIMARY) {
        step.text = "Step 2 of 2. Put on your shoes."
        next.isEnabled = false
    }
    val playback = status()
    action("Repeat step") { speak(step.text.toString(), playback, Language.ENGLISH) }
}
