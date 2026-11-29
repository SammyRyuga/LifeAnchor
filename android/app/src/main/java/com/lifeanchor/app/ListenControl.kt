package com.lifeanchor.app

import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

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
    return control
}
