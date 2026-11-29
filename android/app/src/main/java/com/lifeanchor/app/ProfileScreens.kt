package com.lifeanchor.app

import android.content.res.ColorStateList
import android.graphics.Typeface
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
            val portrait = if (cloud.signedIn) cloud.profileAvatar else store.profileAvatar
            identity.illustration(portrait.artwork, if (compact) 52 else 62)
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
                        cloud.reconnectRequired -> "Log in again to see your family role and shared requests."
                        else -> "Your memories, day, and routines are saved on this phone."
                    })
                }
            }
            identity.addView(name, if (compact) LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = context.dp(5)
            } else LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginStart = context.dp(12)
            })
            addView(identity)
            if (!isTutorialVisible) action("Choose profile picture", Tone.TEXT) { chooseProfilePicture() }
            action("Family sharing") {
                if (isTutorialVisible) practiceFamilySharing() else navigate(Screen.CONNECTED)
            }.apply { if (isTutorialVisible) practiceHighlight() }
            if (cloud.signedIn && LifeStore.hasEarlierProfile(context)) {
                copy("Records saved before profiles were separated are in the phone profile. Sign out from Family sharing to find them.")
            }
        }
        if (isTutorialVisible) return@apply
        card(Palette.blue) {
            copy("Manage caregiver records and shared requests on this phone.")
            action("Family space on this phone") { navigate(Screen.FAMILY) }
        }
        card {
            profileLink("Settings") { navigate(Screen.SETTINGS) }
            profileDivider()
            profileLink("Plans & Subscription") { navigate(Screen.PLANS_PREVIEW) }
            profileDivider()
            profileLink("About LifeAnchor") { navigate(Screen.ABOUT) }
        }
    }
}

private fun LinearLayout.profileDivider() {
    addView(View(context).themed { setBackgroundColor(Palette.border.color and 0x00FFFFFF or 0x30000000) },
        LinearLayout.LayoutParams(MATCH_PARENT, context.dp(1)))
}

private fun LinearLayout.profileLink(label: String, open: () -> Unit) {
    addView(Button(context).apply {
        text = label
        isAllCaps = false
        textSize = 17f
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        minHeight = context.dp(52)
        setPadding(context.dp(4), context.dp(7), context.dp(4), context.dp(7))
        setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_profile_arrow, 0)
        compoundDrawablePadding = context.dp(8)
        themeControl(Palette.surface, border = 0)
        stateListAnimator = null
        setOnClickListener { open() }
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
}
fun MainActivity.renderSettings() {
    content.apply {
        heading("Settings")
        action("How to use LifeAnchor") { startTutorial(Screen.HOME) }
        action("Time format") { openClockPreference() }
        card {
            heading("Appearance")
            options(Appearance.entries.map { it to it.label }, appearance()) { mode ->
                saveAppearance(mode)
                refreshAppearance()
            }
        }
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
            if (voice.canRequestLanguageDetection) {
                action("Offline speech models") {
                    openPanel("Offline speech models") { dialog ->
                        copy("Ask Android to download a language for listening on this phone.")
                        val feedback = status()
                        action("Download English") { voice.downloadOfflineModel(Language.ENGLISH) { feedback.text = it } }
                        action("Download Hindi") { voice.downloadOfflineModel(Language.HINDI) { feedback.text = it } }
                        action("Done", Tone.TEXT) { dialog.dismiss() }
                    }
                }
            }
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
        notificationSettings()
    }
}

private fun MainActivity.notificationSettings() = with(content) {
    val notifications = LifeNotifications(this@notificationSettings)
    val scope = cloud.alertScope
    card {
        heading("Notifications")
        status(if (scope == null) "Connect a family to turn on family alerts." else
            "Family activity is checked periodically. Delivery can take longer when your phone is idle.")
        lateinit var family: android.widget.Switch
        val familyStatus = status()
        family = toggle("Family questions and replies", notifications.familyAlerts(scope)) { enabled ->
            familyStatus.text = ""
            if (enabled && scope != null) {
                requestNotifications { allowed ->
                    val saved = allowed && cloud.alertScope == scope && notifications.enableFamilyAlerts(scope)
                    family.isChecked = saved
                    familyStatus.text = when {
                        !allowed -> "Allow LifeAnchor notifications in Android Settings to receive family alerts."
                        !saved -> "Family alerts couldn’t be turned on. Try again."
                        else -> ""
                    }
                }
            } else {
                notifications.disableFamilyAlerts()
            }
        }.apply { isEnabled = scope != null }
        gap(10)
        status("Choose a reminder time from any saved routine in Guide.")
        val routineStatus = status()
        lateinit var routine: android.widget.Switch
        routine = toggle("Routine reminders", notifications.routineReminders) { enabled ->
            routineStatus.text = ""
            if (enabled) {
                requestNotifications { allowed ->
                    routine.isChecked = allowed
                    notifications.setRoutineReminders(allowed)
                    if (!allowed) routineStatus.text = "Allow LifeAnchor notifications in Android Settings to receive reminders."
                }
            } else {
                notifications.setRoutineReminders(false)
            }
        }
    }
}

internal fun <T> LinearLayout.options(entries: List<Pair<T, String>>, current: T, update: (T) -> Unit) {
    val group = RadioGroup(context).apply { orientation = RadioGroup.VERTICAL }
    entries.forEach { (value, label) ->
        group.addView(RadioButton(context).apply {
            id = View.generateViewId()
            text = label
            textLocale = Locale.forLanguageTag(if (label == "हिन्दी") "hi-IN" else "en-IN")
            textSize = 17f
            minHeight = context.dp(52)
            setPaddingRelative(context.dp(12), context.dp(8), context.dp(12), context.dp(8))
            compoundDrawablePadding = context.dp(10)
            themed {
                val labels = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(Palette.onAccent.color, Palette.ink.color),
                )
                setTextColor(labels)
                buttonTintList = labels
                background = android.graphics.drawable.StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_checked), context.controlBackground(Palette.mint, border = 2))
                    addState(intArrayOf(), context.controlBackground(Palette.surface))
                }
            }
            isChecked = value == current
            setOnClickListener { update(value) }
        }, RadioGroup.LayoutParams(RadioGroup.LayoutParams.MATCH_PARENT, RadioGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(6)
        })
    }
    addView(group)
}

fun MainActivity.renderAbout() {
    content.apply {
        heading("About LifeAnchor")
        card(Palette.mint) {
            illustration(R.drawable.illustration_mission, if (resources.configuration.fontScale > 1.3f) 76 else 104)
            gap(8)
            eyebrow("Our mission")
            heading("Support everyday independence")
            copy("LifeAnchor helps people with early-stage dementia or other memory difficulties check everyday details and follow familiar routines with support from someone they trust.")
        }
        card(Palette.lavender) {
            heading("What’s new")
            eyebrow("More ways to ask and remember")
            copy("Ask everyday questions in your own words, review quick memory drafts, or listen to an answer. Set the region and clock in Settings.")
            eyebrow("Connect with family")
            copy("Create an account from Family sharing. Scan a QR code or enter an invitation code, then review who invited you before joining.")
            gap(8)
            eyebrow("Save your everyday details")
            copy("Use Save a memory on Home, Record an activity in My day, and Create routine in Guide. You can review dictated drafts before saving. Family space is optional.")
            gap(8)
            eyebrow("See the plans")
            copy("Plans & Subscription is in Profile. Essential help stays free. Family Plus is planned.")
            gap(12)
            eyebrow("Easier to follow")
            copy("Choose your answer language and region, try the tutorial, and add a name if you like. Practice remembers the example answer and routine step when you return.")
            gap(12)
            eyebrow("Ask from one place")
            copy("Home keeps speaking and typing together. Suggested questions have more room at larger text sizes.")
            gap(8)
            eyebrow("Learn before setting up")
            copy("Try a practice question or routine first. Find the tutorial again on Home.")
            gap(8)
            eyebrow("Use this phone offline")
            copy("Use memories, your day, and routines with a phone profile. Each connected account has its own space.")
            gap(8)
            eyebrow("Keep the text in view")
            copy("Type a question or correct the words LifeAnchor heard. You can read the answer if the phone can’t speak it.")
            gap(8)
            status(if (BuildConfig.BUILD_TYPE == "qa") "Testing build ${BuildConfig.VERSION_NAME}" else "Version ${BuildConfig.VERSION_NAME}")
        }
        card(Palette.blue) {
            heading("Answers you can trace")
            copy("See what was saved, who answered, and when. If there’s no record, LifeAnchor says so.")
        }
        card {
            heading("You choose what to share")
            copy("Your speech is processed on this phone. A question is shared only when you choose to send it.")
        }
    }
}
