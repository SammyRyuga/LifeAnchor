package com.lifeanchor.app

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import java.util.Locale

fun MainActivity.renderProfile() {
    val role = cloud.role
    content.apply {
        heading("Profile")
        card(Palette.mint) {
            val compact = resources.configuration.fontScale > 1.35f ||
                resources.configuration.screenWidthDp < 350
            val identity = LinearLayout(context).apply {
                orientation = if (compact) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            identity.illustration(R.drawable.ic_profile, if (compact) 52 else 62)
            val name = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                tag = "card"
                eyebrow(if (cloud.signedIn) "Connected account" else "Local profile")
                heading(displayName)
                if (role != null) {
                    familyRole(role)
                } else {
                    copy(when {
                        cloud.signedIn -> "Start or join a family to set your role."
                        cloud.reconnectRequired -> "Sign in again to see your family role and shared requests."
                        else -> "Your records are saved on this phone."
                    })
                }
            }
            identity.addView(name, if (compact) LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = context.dp(5)
            } else LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginStart = context.dp(12)
            })
            addView(identity)
            action("Connected sharing") { navigate(Screen.CONNECTED) }
        }
        card(Palette.blue) {
            copy("Add and manage memories, activities, and routines.")
            action("Family space on this phone") { navigate(Screen.FAMILY) }
        }
        card {
            profileLink("Settings") { navigate(Screen.SETTINGS) }
            if (!isTutorialVisible) {
                profileDivider()
                profileLink("How to use Life Anchor") { startTutorial(Screen.PROFILE) }
            }
            profileDivider()
            profileLink("About Life Anchor") { navigate(Screen.ABOUT) }
        }
    }
}

private fun LinearLayout.profileDivider() {
    addView(View(context).apply { setBackgroundColor(0x3021271F) }, LinearLayout.LayoutParams(MATCH_PARENT, context.dp(1)))
}

private fun LinearLayout.profileLink(label: String, open: () -> Unit) {
    addView(Button(context).apply {
        text = label
        isAllCaps = false
        textSize = 17f
        setTextColor(Palette.ink)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        minHeight = context.dp(52)
        setPadding(context.dp(4), context.dp(7), context.dp(4), context.dp(7))
        setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_profile_arrow, 0)
        compoundDrawablePadding = context.dp(8)
        background = RippleDrawable(ColorStateList.valueOf(0x261859A5), context.surface(Palette.surface, thickness = 0), null)
        stateListAnimator = null
        setOnClickListener { open() }
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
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
            toggle("Speak replies automatically", store.autoSpeak) { store.autoSpeak = it }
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
        card(Palette.mint) {
            illustration(R.drawable.illustration_mission, if (resources.configuration.fontScale > 1.3f) 76 else 104)
            gap(8)
            eyebrow("Our mission")
            heading("Support everyday independence")
            copy("Life Anchor helps you check everyday details, follow familiar routines, and ask someone you trust when you need help.")
        }
        card(Palette.lavender) {
            heading("What’s new")
            eyebrow("Version ${BuildConfig.VERSION_NAME}")
            gap(8)
            eyebrow("Clearer family setup")
            copy("Choose your path at sign-in and see your assigned family role in Profile and Connected sharing.")
            gap(8)
            eyebrow("QR invitation review")
            copy("Line up the QR code in the rounded scanner frame. After signing in, check who invited you before joining.")
            gap(8)
            eyebrow("A simpler way to type")
            copy("Type instead opens a question panel with the keyboard ready.")
        }
        card(Palette.blue) {
            heading("Answers you can trace")
            copy("See what was saved, who answered, and when. If there’s no record, Life Anchor says so.")
        }
        card {
            heading("You choose what to share")
            copy("Your speech is processed on this phone. A lunch question is shared only when you choose to send it.")
        }
    }
}
