package com.lifeanchor.app

import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

internal fun validFamilySecret(value: String, password: Boolean): Boolean =
    if (password) value.length in 8..64 && value.any(Char::isLetter) && value.any(Char::isDigit)
    else value.matches(Regex("[0-9]{6}"))

internal fun MainActivity.openFamilyAccess() {
    openPanel("Family space access") { dialog ->
        copy("Device unlock uses your phone’s screen lock. A six-digit LifeAnchor PIN is optional.")
        val profile = store
        val current = if (profile.hasPin) secretField("Current family passcode", profile.usesPassword) else null
        val replacement = secretField("New six-digit PIN, optional", false)
        val confirmation = secretField("Repeat new PIN", false)
        val feedback = status()
        lateinit var save: Button

        fun commit(pin: String?, enableDevice: Boolean) {
            val old = current?.text?.toString()
            save.isEnabled = false
            Thread {
                val verified = runCatching {
                    if (old != null) profile.changeFamilyAccess(old, pin, false, enableDevice)
                    else if (pin != null) { profile.setPin(pin, profile.helperName); true }
                    else false
                }.getOrDefault(false)
                runOnUiThread {
                    if (store !== profile || activePanel !== dialog) return@runOnUiThread
                    save.isEnabled = true
                    if (verified) navigate(Screen.FAMILY_LOCK)
                    else feedback.text = "The current passcode couldn’t be verified. Try again in a moment."
                }
            }.start()
        }
        save = action("Save PIN", Tone.SECONDARY) {
            val pin = replacement.text.toString()
            if (!validFamilySecret(pin, false) || confirmation.text.toString() != pin) {
                feedback.text = "Enter the same six digits twice."
            } else commit(pin, profile.allowsDeviceUnlock)
        }
        if (current != null && !profile.allowsDeviceUnlock) {
            val host = this
            action("Use device unlock", Tone.PRIMARY) {
                if (current.text.isEmpty()) {
                    feedback.text = "Enter your current family passcode first."
                    current.requestFocus()
                } else authenticateFamilyDevice(host, feedback) { commit(null, true) }
            }
        }
        action("Cancel", Tone.TEXT) { dialog.cancel() }
    }
}

internal fun MainActivity.deviceUnlockControl(host: LinearLayout, feedback: TextView) {
    if (store.hasPin && !store.allowsDeviceUnlock) {
        host.action("Set up device unlock") { navigate(Screen.FAMILY_LOCK) }
        return
    }
    host.action(if (store.allowsDeviceUnlock) "Use device unlock" else "Set up device unlock", Tone.PRIMARY) {
        val profile = store
        if (System.currentTimeMillis() < profile.lockedUntil) {
            feedback.text = "Too many attempts. Try again in a moment."
            return@action
        }
        authenticateFamilyDevice(host, feedback) {
            if (store !== profile || !host.isAttachedToWindow ||
                System.currentTimeMillis() < profile.lockedUntil) return@authenticateFamilyDevice
            if (!profile.allowsDeviceUnlock &&
                !profile.enrollDeviceUnlock(profile.profileName.takeUnless { it == "My space" } ?: profile.helperName)) {
                feedback.text = "Device unlock couldn’t be saved."
                return@authenticateFamilyDevice
            }
            familyUnlocked = true
            navigate(Screen.FAMILY)
        }
    }
}

private fun MainActivity.authenticateFamilyDevice(host: LinearLayout, feedback: TextView, success: () -> Unit) {
    if (deviceAuthenticationPending) return
    val manager = getSystemService(KeyguardManager::class.java)
    if (!manager.isDeviceSecure) {
        confirmAction("Set up a phone screen lock", "Add a PIN, pattern or password in Android Settings, then return here.",
            "Open Android Settings", "Cancel") {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
        }
        return
    }
    val signal = CancellationSignal()
    deviceAuthenticationPending = true
    val detach = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) { signal.cancel() }
    }
    host.addOnAttachStateChangeListener(detach)
    fun complete(authenticated: Boolean) {
        deviceAuthenticationPending = false
        host.removeOnAttachStateChangeListener(detach)
        if (!host.isAttachedToWindow) return
        if (authenticated) success() else feedback.text = "Device unlock was not completed."
    }
    if (Build.VERSION.SDK_INT >= 30) {
        val prompt = BiometricPrompt.Builder(this).setTitle("Unlock Family space")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = complete(true)
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = complete(false)
        })
    } else {
        @Suppress("DEPRECATION")
        val credential = manager.createConfirmDeviceCredentialIntent("Unlock Family space", "Use your phone’s screen lock")
        if (credential == null) complete(false) else launchFamilyCredential(credential, ::complete)
    }
}
