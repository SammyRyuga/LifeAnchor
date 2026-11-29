package com.lifeanchor.app

import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

internal fun MainActivity.dictation(
    host: LinearLayout,
    label: String,
    review: (String) -> Unit,
) = with(host) {
    var transcript: String? = null
    var active = false
    lateinit var feedback: TextView
    lateinit var interim: TextView
    lateinit var mic: MicrophoneControl
    lateinit var cancel: Button
    lateinit var inspect: Button
    fun updateControls(capturing: Boolean) {
        active = capturing
        cancel.visibility = if (capturing) View.VISIBLE else View.INVISIBLE
        inspect.isEnabled = !capturing && transcript != null
    }
    mic = MicrophoneControl(this, voice, label) {
        voice.listen(
            store.language, store.speechMode,
            status = { if (isAttachedToWindow) feedback.text = it },
            onPhase = { phase ->
                if (isAttachedToWindow) {
                    if (phase == VoiceInputPhase.PREPARING) {
                        transcript = null
                        interim.text = ""
                        interim.visibility = View.GONE
                    }
                    mic.update(phase)
                    updateControls(phase != null)
                }
            },
            onPartial = { if (isAttachedToWindow) {
                interim.text = it
                interim.visibility = View.VISIBLE
            } },
            onNoSpeech = { if (isAttachedToWindow) feedback.text = "Couldn’t hear you. Try again or type instead." },
        ) { words, _ ->
            if (isAttachedToWindow && mic.button.isAttachedToWindow) {
                transcript = words
                interim.text = words
                interim.visibility = View.VISIBLE
                inspect.isEnabled = true
                feedback.text = "Ready to review."
            }
        }
    }
    cancel = action("Cancel dictation", Tone.TEXT) {
        mic.cancel()
        feedback.text = "Cancelled."
    }.apply { visibility = View.INVISIBLE }
    inspect = action("Review transcript") {
        transcript?.let { words ->
            transcript = null
            inspect.isEnabled = false
            feedback.text = "Dictation completed."
            review(words)
        }
    }.apply { isEnabled = false }
    feedback = status()
    interim = copy("").apply {
        visibility = View.GONE
        maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
    }
    mic.button.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            if (active) {
                voice.cancelPendingPermission()
                voice.cancelListening()
            }
        }
    })
}
