package com.lifeanchor.app

import android.content.res.ColorStateList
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
            val portraitRow = if (compact) LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                identity.addView(this)
            } else identity
            portraitRow.illustration(portrait.artwork, if (compact) 52 else 60)
            if (!isTutorialVisible && compact) portraitRow.iconAction("Edit profile picture", R.drawable.ic_context_edit) {
                chooseProfilePicture()
            }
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
            if (!isTutorialVisible && !compact) identity.iconAction("Edit profile picture", R.drawable.ic_context_edit) {
                chooseProfilePicture()
            }
            gap(UiSpace.S)
            action("Family sharing") {
                if (isTutorialVisible) practiceFamilySharing() else navigate(Screen.CONNECTED)
            }.apply { if (isTutorialVisible) practiceHighlight() }
            if (cloud.signedIn && LifeStore.hasEarlierProfile(context)) {
                copy("Records saved before profiles were separated are in the phone profile. Sign out from Family sharing to find them.")
            }
        }
        if (isTutorialVisible) return@apply
        card(Palette.blue) {
            heading("Family space")
            gap(UiSpace.XS)
            supporting("Manage caregiver records and shared requests on this phone.")
            action("Family space on this phone") { navigate(Screen.FAMILY) }
        }
        card {
            profileLink("Settings", R.drawable.ic_context_settings) { navigate(Screen.SETTINGS) }
            profileDivider()
            profileLink("Plans & Subscription", R.drawable.ic_plan_check) { navigate(Screen.PLANS_PREVIEW) }
            profileDivider()
            profileLink("About LifeAnchor", R.drawable.ic_context_info) { navigate(Screen.ABOUT) }
        }
    }
}

private fun LinearLayout.profileDivider() {
    addView(View(context).themed { setBackgroundColor(Palette.border.color and 0x00FFFFFF or 0x30000000) },
        LinearLayout.LayoutParams(MATCH_PARENT, context.dp(1)))
}

private fun LinearLayout.profileLink(label: String, icon: Int = 0, open: () -> Unit) {
    addView(Button(context).apply {
        text = label
        isAllCaps = false
        textSize = UiType.BODY
        typeface = semibold
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        minHeight = context.dp(52)
        setPadding(context.dp(4), context.dp(7), context.dp(4), context.dp(7))
        setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, R.drawable.ic_profile_arrow, 0)
        compoundDrawablePadding = context.dp(8)
        themeControl(Palette.surface, border = 0)
        stateListAnimator = null
        setOnClickListener { open() }
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
}
fun MainActivity.renderSettings() {
    content.apply {
        heading("Settings")
        card {
            sectionTitle("Preferences")
            action("Time format") { openClockPreference() }
        }
        card {
            sectionTitle("Appearance")
            gap(UiSpace.S)
            options(Appearance.entries.map { it to it.label }, appearance()) { mode ->
                saveAppearance(mode)
                refreshAppearance()
            }
        }
        card {
            sectionTitle("Voice and language")
            gap(UiSpace.M)
            eyebrow("Voice input")
            supporting(when {
                voice.canRequestLanguageDetection -> "Automatic detects English or Hindi using your phone’s offline models."
                voice.canRecognize -> "Automatic uses your preferred language on this phone. You can also choose a language below."
                else -> "On-device speech is unavailable on this phone. You can type questions."
            })
            gap(UiSpace.S)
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
                        action("Done", Tone.SECONDARY) { dialog.dismiss() }
                    }
                }
            }
            gap(UiSpace.L)
            eyebrow("Preferred language")
            supporting("Used for typed answers and when Automatic has no language to use.")
            gap(UiSpace.S)
            options(listOf(Language.ENGLISH to "English", Language.HINDI to "हिन्दी"), store.language) {
                store.language = it
            }
        }
        card {
            heading("Spoken replies")
            toggle("Speak replies automatically", store.autoSpeak) { store.autoSpeak = it }
        }
        notificationSettings()
        card {
            sectionTitle("Help")
            action("How to use LifeAnchor") { startTutorial(Screen.HOME) }
        }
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
            textSize = UiType.BODY
            minHeight = context.dp(54)
            compoundDrawablePadding = context.dp(UiSpace.M)
            themed {
                val colors = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(Palette.onAccent.color, Palette.ink.color),
                )
                setTextColor(colors)
                buttonTintList = colors
                if (backgroundTintList != null) backgroundTintList = null
                background = android.graphics.drawable.StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_checked), context.controlBackground(Palette.mint, border = 2))
                    addState(intArrayOf(), context.controlBackground(Palette.surface))
                }
                setPaddingRelative(context.dp(UiSpace.L), context.dp(UiSpace.S), context.dp(UiSpace.L), context.dp(UiSpace.S))
            }
            isChecked = value == current
            setOnClickListener { update(value) }
        }, RadioGroup.LayoutParams(RadioGroup.LayoutParams.MATCH_PARENT, RadioGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(UiSpace.S)
        })
    }
    addView(group)
}

fun MainActivity.renderAbout() {
    content.apply {
        heading("About LifeAnchor")
        card(Palette.mint) {
            illustratedHeading("Support everyday independence", R.drawable.illustration_mission)
            gap(UiSpace.S)
            supporting("LifeAnchor helps people experiencing memory difficulties find saved details, check their day, and follow familiar routines. They can invite someone they trust to help.")
        }
        card(Palette.lavender) {
            sectionTitle("What’s new")
            gap(UiSpace.L)
            updateEntry("Ask from one place", "Type or speak on Home. Review a transcript before using dictated notes, activities, or routines.")
            updateEntry("Find your family", "Start or join a family. Review the invitation before connecting and choose which questions to send.")
            updateEntry("Make LifeAnchor easier to use", "Adjust appearance, voice, and time format in Settings. Replay the guided tour there whenever you need it.")
            status(if (BuildConfig.BUILD_TYPE == "qa") {
                "Testing build ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
            } else {
                "Version ${BuildConfig.VERSION_NAME}"
            })
        }
        card(Palette.blue) {
            illustratedHeading("Answers you can trace", R.drawable.illustration_listen)
            gap(UiSpace.S)
            supporting("See what was saved, who answered, and when. Phone-only memories, activities, and routines stay on this phone. Family sharing sends questions only when you choose to send them.")
        }
    }
}

private fun LinearLayout.updateEntry(title: String, description: String) {
    eyebrow(title)
    gap(UiSpace.XS)
    supporting(description)
    gap(UiSpace.L)
}
