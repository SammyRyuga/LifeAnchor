package com.lifeanchor.app

import android.text.InputFilter
import android.text.InputType
import android.util.Patterns
import android.widget.Button

internal fun MainActivity.openPasswordRecovery(initialEmail: String) {
    openPanel("Reset your password") { panel ->
        val instruction = "Enter the email you use for LifeAnchor."
        copy(instruction)
        listenControl("Listen to instructions", status()) { instruction }
        val email = field("Account email", initial = initialEmail,
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val feedback = status()
        lateinit var send: Button
        send = action("Send a code", Tone.PRIMARY) {
            val address = email.text.toString().trim()
            if (!Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
                feedback.text = "Check the email address and try again."
                email.requestFocus()
                return@action
            }
            send.isEnabled = false
            feedback.text = "Sending a code…"
            cloudWork(feedback, { cloud.sendRecoveryCode(address) }) { result ->
                send.isEnabled = true
                result.onSuccess {
                    if (panel.isShowing) openPasswordChange(address)
                }.onFailure { feedback.text = "Couldn’t send a code right now. Try again later." }
            }
        }
        action("Cancel", Tone.TEXT) { panel.cancel() }
    }
}

private fun MainActivity.openPasswordChange(address: String) {
    openPanel("Choose a new password") { panel ->
        copy("If an account uses $address, a code will arrive in that inbox.")
        listenControl("Listen to instructions", status()) { "Get the code from your email, then enter a new password." }
        val code = field("Code from email", inputType = InputType.TYPE_CLASS_NUMBER).apply {
            filters = arrayOf(InputFilter.LengthFilter(6))
            isSaveEnabled = false
        }
        val passwordType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val password = field("New password", inputType = passwordType).apply { isSaveEnabled = false }
        val confirm = field("Confirm new password", inputType = passwordType).apply { isSaveEnabled = false }
        val feedback = status()
        lateinit var update: Button
        update = action("Change password", Tone.PRIMARY) {
            val otp = code.text.toString().trim()
            val secret = password.text.toString()
            when {
                !otp.matches(Regex("[0-9]{6}")) -> {
                    feedback.text = "Enter the six-digit code from your email."
                    code.requestFocus()
                }
                secret.length < 8 -> {
                    feedback.text = "Use at least eight characters for the password."
                    password.requestFocus()
                }
                secret != confirm.text.toString() -> {
                    feedback.text = "The passwords don’t match."
                    confirm.requestFocus()
                }
                else -> {
                    update.isEnabled = false
                    feedback.text = "Checking your code…"
                    cloudWork(feedback, { cloud.changePasswordWithCode(address, otp, secret) }) { result ->
                        update.isEnabled = true
                        result.onSuccess {
                            if (panel.isShowing) openPanel("Password changed") { summary ->
                                copy("Log in with your new password.")
                                action("Return to login", Tone.PRIMARY) { summary.dismiss() }
                            }
                        }.onFailure { feedback.text = cloudFeedback(it) }
                    }
                }
            }
        }
        action("Request a new code", Tone.TEXT) { openPasswordRecovery(address) }
        action("Cancel", Tone.TEXT) { panel.cancel() }
    }
}
