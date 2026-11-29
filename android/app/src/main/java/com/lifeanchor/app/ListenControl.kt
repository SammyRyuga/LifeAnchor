package com.lifeanchor.app

import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

internal class MicrophoneControl(
    host: LinearLayout,
    private val voice: VoiceController,
    private val label: String,
    private val finishLabel: String = "Finish listening",
    private val iconOnly: Boolean = false,
    start: () -> Unit,
) {
    private var phase: VoiceInputPhase? = null
    val button = host.action(label, Tone.MIC) {
        when (phase) {
            null -> start()
            VoiceInputPhase.LISTENING -> voice.stopListening()
            else -> Unit
        }
    }

    init { update(null) }

    fun update(value: VoiceInputPhase?) {
        phase = value
        val next = when (value) {
            null -> label
            VoiceInputPhase.PREPARING -> "Getting ready…"
            VoiceInputPhase.LISTENING -> finishLabel
            VoiceInputPhase.PROCESSING -> "Checking your words…"
        }
        button.isEnabled = value == null || value == VoiceInputPhase.LISTENING
        button.text = if (iconOnly) "" else next
        button.contentDescription = next
        if (iconOnly) button.setCompoundDrawablesRelativeWithIntrinsicBounds(
            if (value == VoiceInputPhase.LISTENING) R.drawable.ic_voice_finish else R.drawable.ic_step_voice,
            0, 0, 0,
        )
    }

    fun cancel() {
        voice.cancelPendingPermission()
        voice.cancelListening()
        update(null)
    }
}

internal fun MainActivity.spokenAnswer(answer: Answer): String {
    val source = answer.source ?: return answer.message
    val attribution = if (speechLanguage(null, answer.message, store.language) == Language.HINDI) {
        "${if (source.kind == SourceKind.PERSONAL_RECORD) "आपने" else "${source.name} ने"} ${regionalTimestamp(source.at)} को दर्ज किया।"
    } else if (source.kind == SourceKind.PERSONAL_RECORD) {
        "You recorded this on ${regionalTimestamp(source.at)}."
    } else {
        "Recorded by ${source.name} on ${regionalTimestamp(source.at)}."
    }
    return "${answer.message}. $attribution"
}

internal fun LinearLayout.listenControl(label: String, feedback: TextView, text: () -> String): Button {
    val activity = context as MainActivity
    feedback.minLines = maxOf(1, feedback.minLines)
    var playing = false
    var played = false
    lateinit var control: Button
    control = action(label) {
        if (playing) {
            activity.voice.stopPlayback()
        } else {
            val words = text().trim()
            if (words.isBlank()) return@action
            val language = speechLanguage(null, words, activity.store.language)
            feedback.text = ""
            activity.voice.speak(words, language, onState = { active ->
                playing = active
                played = played || active
                control.text = if (active) "Stop speaking" else if (played) "Listen again" else label
                if (control.isAttachedToWindow && active) feedback.text = "Speaking…"
                else if (control.isAttachedToWindow) feedback.text = ""
            }) { feedback.text = it }
        }
    }
    control.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_speaker, 0, 0, 0)
    control.compoundDrawablePadding = context.dp(8)
    if (resources.configuration.fontScale > 1.4f) control.minLines = 2
    return control
}
