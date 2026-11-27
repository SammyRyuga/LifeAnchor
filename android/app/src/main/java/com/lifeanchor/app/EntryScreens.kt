package com.lifeanchor.app

import android.content.Context
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button

fun MainActivity.renderWelcome() {
    content.apply {
        illustration(R.drawable.illustration_voice, 86)
        gap(8)
        heading("A little help remembering.")
        gap(6)
        copy("Ask Life Anchor about an everyday detail, like where your glasses are or whether you had lunch.")
        card {
            heading("Ask in your own words")
            copy("Speak or type your question. If there’s no lunch record, Life Anchor says so.")
        }
        card {
            heading("Share only if you choose")
            copy("Ask Priya, then come back for a reply that shows who recorded it and when.")
        }
        gap(12)
        action("Continue to sign in", Tone.PRIMARY) { navigate(Screen.SIGN_IN) }
        action("Try on this phone", Tone.SECONDARY) {
            store.finishedOnboarding = true
            navigate(Screen.HOME)
        }
        gap(8)
        status("Use fictional information for this preview.")
    }
}

fun MainActivity.renderSignIn() {
    val host = content
    host.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
    host.heading("Sign in to Life Anchor")
    host.copy("Use your assigned Asha or Priya account to share lunch questions across phones.")
    host.card {
        val hasPreset = BuildConfig.LIFE_ANCHOR_URL.isNotBlank() &&
            BuildConfig.LIFE_ANCHOR_PUBLISHABLE_KEY.isNotBlank()
        val project = if (hasPreset) null else field("Supabase project URL", "https://project.supabase.co",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val key = if (hasPreset) null else field("Publishable key", "sb_publishable_…",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        val email = field("Fictional account email", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val password = field("Account password", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        email.imeOptions = EditorInfo.IME_ACTION_NEXT
        email.nextFocusForwardId = password.id
        password.imeOptions = EditorInfo.IME_ACTION_DONE
        val feedback = status()
        lateinit var connect: Button
        connect = action("Sign in", Tone.PRIMARY) {
            val addr = project?.text?.toString() ?: BuildConfig.LIFE_ANCHOR_URL
            val publicKey = key?.text?.toString()?.trim() ?: BuildConfig.LIFE_ANCHOR_PUBLISHABLE_KEY
            val account = email.text.toString().trim()
            val secret = password.text.toString()
            connect.isEnabled = false
            feedback.text = "Checking your connection…"
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(password.windowToken, 0)
            cloudWork(feedback, { cloud.signIn(addr, publicKey, account, secret) }) { result ->
                connect.isEnabled = true
                result.onSuccess {
                    password.text.clear()
                    store.finishedOnboarding = true
                    lastQuestion = ""
                    lastAnswer = null
                    lastAnswerLanguage = null
                    navigate(if (cloud.role == CloudRole.PRIYA) Screen.SHARED_LUNCH else Screen.HOME)
                }.onFailure { feedback.text = cloudFeedback(it) }
            }
        }
        password.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                if (connect.isEnabled) connect.performClick()
                true
            } else false
        }
    }
    val returning = store.finishedOnboarding
    host.action(if (returning) "Back to Connected sharing" else "Back to welcome", Tone.TEXT) {
        navigate(if (returning) Screen.CONNECTED else Screen.WELCOME)
    }
}
