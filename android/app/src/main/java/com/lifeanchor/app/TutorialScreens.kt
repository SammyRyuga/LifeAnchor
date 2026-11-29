package com.lifeanchor.app

import android.view.View
import android.widget.Button
import android.widget.LinearLayout

internal enum class PracticeAction { ANSWER, ASK, PRIVATE, ROUTINE_STEP, HOME }

internal data class TutorialSession(
    val destination: Screen,
    val step: Int,
    val actions: Set<PracticeAction> = emptySet(),
)

private val practiceTitles = listOf("Ask and listen", "When there’s no saved answer", "Follow a routine", "Find Home")

internal fun MainActivity.renderTutorial(session: TutorialSession) = with(content) {
    if (session.step < 0) {
        setupHeading("How to use LifeAnchor", "Try a question and follow a familiar routine. These examples stay in practice.",
            R.drawable.illustration_tutorial)
        gap(12)
        action("Start tutorial", Tone.PRIMARY) { moveTutorial(0) }
        backAndSkip({ moveTutorial(-2) }, ::finishTutorial)
        return@with
    }

    val index = session.step.coerceIn(practiceTitles.indices)
    val finalStep = index == practiceTitles.lastIndex
    val ready = when (index) {
        0 -> PracticeAction.ANSWER in session.actions
        2 -> PracticeAction.ROUTINE_STEP in session.actions
        3 -> PracticeAction.HOME in session.actions
        else -> true
    }
    eyebrow("Practice ${index + 1} of ${practiceTitles.size}")
    gap(4)
    heading(practiceTitles[index])
    lateinit var advance: Button
    fun promoteNext() {
        advance.background = controlBackground(Palette.mint, offset = 2)
    }
    card {
        when (index) {
            0 -> practiceQuestion(this, session, ::promoteNext)
            1 -> practiceMissing(this, session)
            2 -> practiceRoutine(this, session, ::promoteNext)
            3 -> practiceHome(this, session, ::promoteNext)
        }
    }
    advance = action(if (finalStep) "Finish tutorial" else "Next practice", if (ready) Tone.PRIMARY else Tone.TEXT) {
        if (finalStep) finishTutorial() else moveTutorial(index + 1)
    }
    backAndSkip({ moveTutorial(index - 1) }, if (finalStep) null else ::finishTutorial)
}

private fun MainActivity.practiceQuestion(host: LinearLayout, session: TutorialSession, complete: () -> Unit) = with(host) {
    copy("Tap the example question to see a saved answer.")
    lateinit var reply: LinearLayout
    lateinit var question: Button
    question = action("Where are the example glasses?", if (PracticeAction.ANSWER in session.actions) Tone.SECONDARY else Tone.PRIMARY) {
        markPractice(PracticeAction.ANSWER)
        question.background = controlBackground(Palette.surface)
        reply.visibility = View.VISIBLE
        complete()
    }
    reply = card(Palette.mint) {
        eyebrow("From the example memory")
        gap(5)
        val answer = if (store.language == Language.HINDI) "चश्मा मेज़ पर है।" else "The glasses are on the table."
        copy(answer)
        val playback = status()
        listenControl("Listen", playback) { answer }
    }.apply {
        visibility = if (PracticeAction.ANSWER in session.actions) View.VISIBLE else View.GONE
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
}

private fun MainActivity.practiceMissing(host: LinearLayout, session: TutorialSession) = with(host) {
    eyebrow("Example question")
    gap(4)
    heading("Did I have lunch today?")
    gap(8)
    val instruction = "LifeAnchor has no lunch record. You can ask someone you trust or keep the question private."
    copy(instruction)
    listenControl("Listen to instructions", status()) { instruction }
    fun response(choice: PracticeAction) = when (choice) {
        PracticeAction.ASK -> "You would review your question before sharing. No one was contacted in this practice."
        else -> "The example question stayed private."
    }
    val previous = session.actions.firstOrNull { it == PracticeAction.ASK || it == PracticeAction.PRIVATE }
    val feedback = status(previous?.let(::response).orEmpty())
    action("Practice asking someone") {
        markPractice(PracticeAction.ASK)
        feedback.text = response(PracticeAction.ASK)
    }
    action("Keep this private") {
        markPractice(PracticeAction.PRIVATE)
        feedback.text = response(PracticeAction.PRIVATE)
    }
}

private fun MainActivity.practiceRoutine(host: LinearLayout, session: TutorialSession, complete: () -> Unit) = with(host) {
    eyebrow("Example routine · Get ready")
    gap(5)
    val nextStep = "Step 2 of 2. Put on your shoes."
    val advanced = PracticeAction.ROUTINE_STEP in session.actions
    val instruction = status(if (advanced) nextStep else "Step 1 of 2. Choose your clothes.")
    lateinit var next: Button
    next = action("Next routine step", Tone.PRIMARY) {
        markPractice(PracticeAction.ROUTINE_STEP)
        instruction.text = nextStep
        next.visibility = View.GONE
        complete()
    }.apply { visibility = if (advanced) View.GONE else View.VISIBLE }
    val playback = status()
    action("Repeat step", Tone.TEXT) { speak(instruction.text.toString(), playback, Language.ENGLISH) }
}

private fun MainActivity.practiceHome(host: LinearLayout, session: TutorialSession, complete: () -> Unit) = with(host) {
    copy("Home is the first tab. Use it whenever you want to get back to the main screen.")
    val foundHome = "Home is where you can ask a question or open your records."
    val feedback = status(if (PracticeAction.HOME in session.actions) foundHome else "")
    lateinit var home: Button
    home = action("Try Home", if (PracticeAction.HOME in session.actions) Tone.SECONDARY else Tone.PRIMARY) {
        markPractice(PracticeAction.HOME)
        home.background = controlBackground(Palette.surface)
        feedback.text = foundHome
        complete()
    }.apply {
        val icon = NavigationIcon(Screen.HOME).apply { setBounds(0, 0, dp(22), dp(22)) }
        setCompoundDrawablesRelative(icon, null, null, null)
        compoundDrawablePadding = dp(8)
    }
}
