package com.lifeanchor.app

import android.os.Build
import android.view.View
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
        if (iconOnly) button.accessoryIcon(
            if (value == VoiceInputPhase.LISTENING) R.drawable.ic_voice_finish else R.drawable.ic_step_voice,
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


internal class ListenControl(
    host: LinearLayout, private val label: String, private val language: Language?, private val text: () -> String,
) {
    private val activity = host.context as MainActivity
    private var playing = false
    private var played = false
    val button = host.action(label) {
        if (playing) activity.voice.stopPlayback() else play()
    }.apply {
        leadingIcon(R.drawable.ic_speaker)
        if (resources.configuration.fontScale > 1.4f) minLines = 2
    }
    private val feedback = host.status().apply { visibility = View.GONE }

    init {
        button.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                if (playing) activity.voice.stopPlayback()
            }
        })
    }

    fun play(preferred: Language? = null) {
        val words = text().trim()
        if (words.isBlank() || !button.isAttachedToWindow) return
        feedback.visibility = View.GONE
        val voiceLanguage = preferred ?: language ?: speechLanguage(null, words, activity.store.language)
        activity.voice.speak(words, voiceLanguage, onState = ::renderPlayback) {
            if (button.isAttachedToWindow) {
                feedback.text = it
                feedback.visibility = View.VISIBLE
            }
        }
    }

    internal fun renderPlayback(active: Boolean) {
        playing = active
        played = played || active
        button.text = when {
            active -> "Stop speaking"
            played -> "Listen again"
            else -> label
        }
        if (Build.VERSION.SDK_INT >= 30) button.stateDescription = if (active) "Speaking" else null
    }
}

internal fun LinearLayout.listenControl(label: String, language: Language? = null, text: () -> String): ListenControl =
    ListenControl(this, label, language, text)
