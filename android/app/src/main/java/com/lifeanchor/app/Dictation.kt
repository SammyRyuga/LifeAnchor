package com.lifeanchor.app

import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout

private typealias LayoutParams = LinearLayout.LayoutParams

internal fun LinearLayout.transcriptPreview(
    words: String,
    onReview: (() -> Unit)? = null,
): LinearLayout = voicePanel().apply {
    renderTranscript(words, onReview)
}

private fun LinearLayout.renderTranscript(words: String, onReview: (() -> Unit)?) {
    val hindi = (context as MainActivity).store.language == Language.HINDI
    eyebrow(if (hindi) "आपने कहा" else "What you said")
    copy(words).apply {
        if (onReview != null) {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
    }
    if (onReview != null) {
        supporting("Ready to review").apply { setPadding(0, context.dp(UiSpace.XS), 0, 0) }
        action("Review transcript", onClick = onReview)
    }
}

private fun LinearLayout.voicePanel(): LinearLayout =
    LinearLayout(context).apply { attachVoicePanel(this@voicePanel) }

private fun LinearLayout.attachVoicePanel(host: LinearLayout, after: View? = null) {
    orientation = LinearLayout.VERTICAL
    themed { background = context.surface(Palette.blue.cardColor, thickness = 1) }
    val inset = context.dp(UiSpace.S)
    setPadding(inset, inset, inset, inset)
    val params = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    params.topMargin = inset
    host.addView(this, after?.let { host.indexOfChild(it) + 1 } ?: -1, params)
}

/** The status and transcript belong to the field that started capture. */
internal class CapturePresentation(
    host: LinearLayout,
    after: View? = null,
    cancelLabel: String = "Cancel dictation",
    cancelCaption: String = "Cancel",
    private val meter: MicLevelMeter? = null,
    private val phaseLabel: (VoiceInputPhase) -> String = {
        when (it) {
            VoiceInputPhase.PREPARING -> "Preparing…"
            VoiceInputPhase.LISTENING -> "Listening…"
            VoiceInputPhase.PROCESSING -> "Processing…"
        }
    },
    private val phaseChanged: (VoiceInputPhase?) -> Unit = {},
    private val review: ((String) -> Unit)? = null,
    onCancel: () -> Unit,
) : LinearLayout(host.context) {
    init {
        attachVoicePanel(host, after)
        visibility = View.GONE
    }

    private val row = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        isBaselineAligned = false
        this@CapturePresentation.addView(this)
    }
    private val labels = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        row.addView(this, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }
    private val feedback = labels.status()
    private val cancel = row.action(cancelCaption, onClick = onCancel).apply {
        contentDescription = cancelLabel
        layoutParams = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(UiSpace.S)
        }
    }
    private val partial = labels.supporting("").apply {
        minLines = 1
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    init {
        meter?.let { addView(it, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(24))) }
    }

    private var preview: LinearLayout? = null
    private var phase: VoiceInputPhase? = null
    private var message = ""

    fun phase(value: VoiceInputPhase?) {
        phase = value
        message = ""
        if (value == null || value == VoiceInputPhase.PREPARING) partial.text = ""
        phaseChanged(value)
        render()
    }

    fun status(value: String) {
        if (phase != null) return
        message = value
        render()
    }

    fun partial(words: String) {
        if (phase != null) partial.text = words
    }

    fun transcript(words: String) {
        val openReview = review ?: return
        preview?.let(::removeView)
        preview = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            renderTranscript(words) { openReview(words) }
            this@CapturePresentation.addView(this)
        }
        message = ""
        render()
    }

    fun clearTranscript() {
        preview?.let(::removeView)
        preview = null
        render()
    }

    private fun render() {
        val active = phase != null
        visibility = if (active || message.isNotBlank() || preview != null) View.VISIBLE else View.GONE
        row.visibility = if (active || message.isNotBlank()) View.VISIBLE else View.GONE
        feedback.minLines = when {
            !active -> 0
            resources.configuration.fontScale > 1.25f -> 2
            else -> 1
        }
        feedback.maxLines = if (active) feedback.minLines else Int.MAX_VALUE
        feedback.ellipsize = if (active) TextUtils.TruncateAt.END else null
        feedback.text = phase?.let(phaseLabel) ?: message
        cancel.visibility = if (active) View.VISIBLE else View.GONE
        partial.visibility = if (active && meter == null) View.VISIBLE else View.GONE
        preview?.visibility = if (active) View.GONE else View.VISIBLE
    }
}

internal fun MainActivity.dictation(
    host: LinearLayout,
    label: String,
    anchor: View,
    review: (String) -> Unit,
): CapturePresentation {
    val row = host.accessoryRow(anchor)
    lateinit var mic: MicrophoneControl
    var active = false
    lateinit var presentation: CapturePresentation
    mic = MicrophoneControl(row, voice, label, iconOnly = true) {
        voice.listen(
            store.language, store.speechMode,
            status = { if (mic.button.isAttachedToWindow) presentation.status(it) },
            onPhase = { phase ->
                if (mic.button.isAttachedToWindow) {
                    presentation.phase(phase)
                }
            },
            onPartial = { if (mic.button.isAttachedToWindow) presentation.partial(it) },
            onNoSpeech = {
                if (mic.button.isAttachedToWindow) presentation.status("Couldn’t hear you. Try again or type instead.")
            },
        ) { words, _ ->
            if (mic.button.isAttachedToWindow) presentation.transcript(words)
        }
    }
    presentation = CapturePresentation(host, row, phaseChanged = { phase ->
        active = phase != null
        mic.update(phase)
    }, review = review) {
        mic.cancel()
        presentation.phase(null)
        presentation.status("Cancelled.")
    }
    if (!voice.canRecognize) {
        mic.button.isEnabled = false
        mic.button.contentDescription = "$label. Voice input unavailable. You can type instead."
    }
    mic.button.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            if (active) {
                active = false
                mic.cancel()
            }
        }
    })
    return presentation
}

internal fun MainActivity.reviewSpokenText(words: String, apply: (String) -> Unit) {
    openPanel("Review transcript") { dialog ->
        transcriptPreview(words)
        action("Use these words", Tone.PRIMARY) {
            dialog.dismiss()
            apply(words)
        }
        action("Cancel") { dialog.cancel() }
    }
}

internal fun MainActivity.dictateField(
    host: LinearLayout,
    label: String,
    field: EditText,
    apply: (String) -> Unit = { field.setText(it) },
) {
    lateinit var capture: CapturePresentation
    capture = dictation(host, label, field) { words ->
        reviewSpokenText(words) {
            if (field.isAttachedToWindow) {
                apply(it)
                capture.clearTranscript()
            }
        }
    }
}
