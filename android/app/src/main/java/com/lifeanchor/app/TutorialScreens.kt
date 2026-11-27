package com.lifeanchor.app

import android.widget.LinearLayout

data class TutorialSession(val destination: Screen, val role: CloudRole?, val step: Int)
data class TutorialStep(val screen: Screen, val title: String, val detail: String)

fun tutorialSteps(role: CloudRole?): List<TutorialStep> = if (role == CloudRole.PRIYA) {
    listOf(
        TutorialStep(
            Screen.SHARED_LUNCH, "Check for a shared question",
            "Try Refresh requests. If a question is waiting, Review and reply opens it. Use I can’t confirm when you’re unsure.",
        ),
        TutorialStep(
            Screen.PROFILE, "Find your account controls",
            "Use Connected sharing to check your account. Settings has language and spoken reply preferences.",
        ),
    )
} else {
    listOf(
        TutorialStep(
            Screen.HOME, "Try asking",
            "Tap Ask aloud and wait for Listening, or use Type instead. If asked whether to share, choose what you want to do.",
        ),
        TutorialStep(
            Screen.REMEMBER, "Find your records",
            "Remember holds saved details. Try My day for activities or Guide for routines in the bottom bar.",
        ),
        TutorialStep(
            Screen.PROFILE, "Find sharing and settings",
            "Family space is where you add records on this phone. Connected sharing lets you pair with someone using another phone.",
        ),
    )
}

fun MainActivity.renderTutorial(role: CloudRole?) {
    content.apply {
        illustration(R.drawable.illustration_tutorial, if (resources.configuration.fontScale > 1.3f) 90 else 132)
        gap(8)
        heading("How to use Life Anchor")
        gap(8)
        copy(if (role == CloudRole.PRIYA) {
            "Follow the tips to find shared requests and learn how to reply."
        } else {
            "Follow the tips as you ask a question, open your records, and find your settings."
        })
        gap()
        action("Start tutorial", Tone.PRIMARY) { advanceTutorial() }
        action("Skip tutorial", Tone.TEXT) { finishTutorial() }
    }
}

fun LinearLayout.tutorialTip(step: TutorialStep, number: Int, total: Int, advance: () -> Unit) {
    card {
        eyebrow("Tutorial · $number of $total")
        heading(step.title)
        copy(step.detail)
        action(if (number == total) "Finish tutorial" else "Next step", Tone.TEXT, advance)
    }
    gap(12)
}
