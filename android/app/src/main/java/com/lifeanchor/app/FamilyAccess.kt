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
        copy("This protects editing on this phone. It is separate from your online password.")
        val current = secretField("Current family passcode", store.usesPassword)
        var method = if (store.usesPassword) "password" else "pin"
        options(listOf("pin" to "Six-digit PIN", "password" to "Password with letters and numbers"), method) { method = it }
        val replacement = secretField("New passcode, optional", true)
        val confirmation = secretField("Repeat new passcode", true)
        val manager = getSystemService(KeyguardManager::class.java)
        var deviceUnlock = store.allowsDeviceUnlock
        if (Build.VERSION.SDK_INT >= 30 && manager.isDeviceSecure) {
            copy("Device unlock lets anyone who can unlock this phone open Family space. Keep this off on a shared phone unless you trust everyone who can unlock it.")
            options(listOf(false to "Use the family passcode only", true to "Also allow device unlock"), deviceUnlock) { deviceUnlock = it }
        }
        val feedback = status()
        lateinit var save: android.widget.Button
        save = action("Save access settings", Tone.PRIMARY) {
            val old = current.text.toString()
            val next = replacement.text.toString().takeIf(String::isNotEmpty)
            val password = method == "password"
            if (old.isBlank() || next != null && (!validFamilySecret(next, password) || confirmation.text.toString() != next)) {
                feedback.text = "Enter the current passcode. If changing it, enter a valid replacement twice."
                return@action
            }
            if (next == null && password != store.usesPassword) {
                feedback.text = "Enter a new passcode to change its type."
                return@action
            }
            val profile = store
            val enable = deviceUnlock
            save.isEnabled = false
            Thread {
                val verified = runCatching { profile.changeFamilyAccess(old, next, password, enable) }.getOrDefault(false)
                runOnUiThread {
                    if (store !== profile || activePanel !== dialog || !familyUnlocked) return@runOnUiThread
                    save.isEnabled = true
                    if (verified) {
                        dialog.dismiss()
                        familyUnlocked = false
                        navigate(Screen.FAMILY_LOCK)
                    } else feedback.text = "The current passcode couldn’t be verified. Try again in a moment."
                }
            }.start()
        }
        action("Cancel", Tone.TEXT) { dialog.cancel() }
    }
}

internal fun MainActivity.deviceUnlockControl(host: LinearLayout, feedback: TextView) {
    if (Build.VERSION.SDK_INT < 30 || !store.allowsDeviceUnlock ||
        !getSystemService(KeyguardManager::class.java).isDeviceSecure) return
    lateinit var launch: Button
    launch = host.action("Use device unlock") {
        if (System.currentTimeMillis() < store.lockedUntil) {
            feedback.text = "Too many attempts. Try again in a moment."
            return@action
        }
        val profile = store
        val signal = CancellationSignal()
        launch.isEnabled = false
        val detach = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) { signal.cancel() }
        }
        host.addOnAttachStateChangeListener(detach)
        val prompt = BiometricPrompt.Builder(this).setTitle("Unlock Family space")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                host.removeOnAttachStateChangeListener(detach)
                launch.isEnabled = true
                if (!host.isAttachedToWindow || store !== profile || !profile.allowsDeviceUnlock ||
                    System.currentTimeMillis() < profile.lockedUntil) return
                familyUnlocked = true
                navigate(Screen.FAMILY)
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                host.removeOnAttachStateChangeListener(detach)
                launch.isEnabled = true
                if (host.isAttachedToWindow) feedback.text = "Use the family passcode if device unlock is unavailable."
            }
        })
    }
}
