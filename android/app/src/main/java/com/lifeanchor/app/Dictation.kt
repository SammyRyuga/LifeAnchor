package com.lifeanchor.app

import android.view.View
import android.widget.Button
import android.widget.LinearLayout

internal fun MainActivity.dictation(
    host: LinearLayout,
    label: String,
    review: (String) -> Unit,
) = with(host) {
    var transcript: String? = null
    var active = false
    val feedback = status("Ready.").apply {
        minLines = if (resources.configuration.fontScale > 1.35f) 3 else 2
    }
    lateinit var start: Button
    lateinit var cancel: Button
    lateinit var inspect: Button
    fun updateControls(capturing: Boolean) {
        active = capturing
        start.isEnabled = !capturing
        cancel.isEnabled = capturing
        inspect.isEnabled = !capturing && transcript != null
    }
    start = action(label, Tone.MIC) {
        voice.listen(
            store.language, store.speechMode,
            status = { if (isAttachedToWindow) feedback.text = it },
            onPhase = { phase ->
                if (isAttachedToWindow) {
                    if (phase == VoiceInputPhase.PREPARING) transcript = null
                    updateControls(phase != null)
                }
            },
            onNoSpeech = { if (isAttachedToWindow) feedback.text = "Couldn’t hear you. Try again or type instead." },
        ) { words, _ ->
            if (isAttachedToWindow && start.isAttachedToWindow) {
                transcript = words
                inspect.isEnabled = true
                feedback.text = "Ready to review."
            }
        }
    }
    cancel = action("Cancel dictation", Tone.TEXT) {
        voice.cancelPendingPermission()
        voice.cancelListening()
        feedback.text = "Cancelled."
    }.apply { isEnabled = false }
    inspect = action("Review transcript") {
        transcript?.let { words ->
            transcript = null
            inspect.isEnabled = false
            feedback.text = "Dictation completed."
            review(words)
        }
    }.apply { isEnabled = false }
    start.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            if (active) {
                voice.cancelPendingPermission()
                voice.cancelListening()
            }
        }
    })
}
