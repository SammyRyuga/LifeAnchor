package com.lifeanchor.app

import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Switch
import java.util.Locale

fun MainActivity.renderProfile() {
    val role = cloud.role
    content.apply {
        heading("Profile")
        card {
            heading(if (role == CloudRole.PRIYA) "Priya" else "Asha")
            copy(when {
                role != null -> "Connected to your fictional household."
                cloud.reconnectRequired -> "Sign in again to use shared lunch records."
                else -> "You’re using Life Anchor on this phone."
            })
            action("Connected sharing", Tone.PRIMARY) { navigate(Screen.CONNECTED) }
        }
        gap()
        action("Settings") { navigate(Screen.SETTINGS) }
        action("About Life Anchor") { navigate(Screen.ABOUT) }
        action("Family space on this phone") { navigate(Screen.FAMILY) }
    }
}

fun MainActivity.renderSettings() {
    content.apply {
        heading("Settings")
        card {
            heading("Voice input")
            copy(when {
                voice.canRequestLanguageDetection -> "Automatic listens for English or Hindi with the phone’s offline speech models."
                voice.canRecognize -> "Automatic uses your preferred language on this phone. You can also choose a language below."
                else -> "On-device speech is unavailable on this phone. You can type questions."
            })
            options(
                listOf(
                    SpeechMode.AUTOMATIC to "Automatic",
                    SpeechMode.ENGLISH to "English",
                    SpeechMode.HINDI to "हिन्दी",
                ), store.speechMode,
            ) { store.speechMode = it }
        }
        card {
            heading("Preferred language")
            copy("Used for typed answers and when Automatic has no language to use.")
            options(listOf(Language.ENGLISH to "English", Language.HINDI to "हिन्दी"), store.language) {
                store.language = it
            }
        }
        card {
            heading("Spoken replies")
            addView(Switch(context).apply {
                text = "Speak replies automatically"
                textSize = 17f
                minHeight = context.dp(48)
                isChecked = store.autoSpeak
                setOnCheckedChangeListener { _, checked -> store.autoSpeak = checked }
            })
        }
    }
}

private fun <T> LinearLayout.options(entries: List<Pair<T, String>>, current: T, update: (T) -> Unit) {
    val group = RadioGroup(context).apply { orientation = RadioGroup.VERTICAL }
    entries.forEach { (value, label) ->
        group.addView(RadioButton(context).apply {
            id = View.generateViewId()
            text = label
            textLocale = Locale.forLanguageTag(if (label == "हिन्दी") "hi-IN" else "en-IN")
            textSize = 17f
            minHeight = context.dp(48)
            isChecked = value == current
            setOnClickListener { update(value) }
        })
    }
    addView(group)
}

fun MainActivity.renderAbout() {
    content.apply {
        heading("About Life Anchor")
        gap(8)
        copy("Our mission is to help people stay independent by making everyday details easier to remember and check.")
        card {
            heading("Answers you can trace")
            copy("Life Anchor looks up what you or your family saved. When there’s no record, it says so. Shared replies show who answered and when.")
        }
        card {
            heading("You choose what to share")
            copy("Speech recognition runs on your phone. Connected sharing sends the lunch question only after you choose Ask Priya.")
        }
        gap(12)
        status("Life Anchor ${BuildConfig.VERSION_NAME} · Fictional preview")
    }
}
