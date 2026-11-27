package com.lifeanchor.app

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.text.InputFilter
import android.widget.Button
import android.widget.LinearLayout

fun MainActivity.renderConnectedSharing() {
    val role = cloud.role
    content.apply {
        heading("Connected sharing")
        copy("Share today’s lunch question between two connected accounts.")

        if (cloud.signedIn) {
            card {
                heading(cloud.displayName?.let { "Signed in as $it" } ?: "Signed in")
                if (role == null) {
                    copy("Start or join a household to share between phones.")
                    action("Connect a household", Tone.PRIMARY) { navigate(Screen.HOUSEHOLD) }
                } else {
                    action("Shared lunch requests", Tone.PRIMARY) { navigate(Screen.SHARED_LUNCH) }
                    if (role == CloudRole.ASHA) action("Invite someone you trust") { openInvitation() }
                }
            }
            val feedback = status()
            lateinit var signOut: Button
            signOut = action("Sign out", Tone.TEXT) {
                signOut.isEnabled = false
                feedback.text = "Signing out…"
                cloudWork(feedback, cloud::signOut) { result ->
                    signOut.isEnabled = true
                    result.onSuccess { clearAnswerAndOpenConnection() }
                        .onFailure { feedback.text = cloudFeedback(it) }
                }
            }
        } else {
            card {
                if (cloud.reconnectRequired) {
                    copy("Your shared lunch records are available when you sign in again.")
                }
                action(if (cloud.reconnectRequired) "Sign in again" else "Sign in", Tone.PRIMARY) { navigate(Screen.SIGN_IN) }
                val feedback = status()
                if (cloud.reconnectRequired) action("Disconnect and use this phone", Tone.TEXT) {
                    feedback.text = "Disconnecting…"
                    cloudWork(feedback, cloud::signOut) { result ->
                        result.onSuccess { clearAnswerAndOpenConnection() }.onFailure { feedback.text = cloudFeedback(it) }
                    }
                }
            }
        }
    }
}

fun MainActivity.renderHouseholdSetup() {
    content.apply {
        heading("Connect a household")
        copy("Start a household to ask questions, or enter an invitation from the person you’ll help.")
        val name = field("Your display name", initial = store.profileName.takeUnless { it == "My space" }.orEmpty())
        name.filters = arrayOf(InputFilter.LengthFilter(40))
        val invite = field("Invitation code · optional")
        invite.filters = arrayOf(InputFilter.LengthFilter(40))
        val feedback = status()
        lateinit var start: Button
        lateinit var join: Button
        fun connect(joining: Boolean) {
            val display = name.text.toString().trim()
            val code = invite.text.toString().trim()
            if (joining && code.isBlank()) {
                feedback.text = "Enter the invitation code you received."
                invite.requestFocus()
                return
            }
            start.isEnabled = false
            join.isEnabled = false
            feedback.text = "Connecting your household…"
            cloudWork(feedback, { cloud.connectHousehold(display, code.takeIf { joining }) }) { result ->
                start.isEnabled = true
                join.isEnabled = true
                result.onSuccess { openAfterSetup(if (cloud.role == CloudRole.PRIYA) Screen.SHARED_LUNCH else Screen.CONNECTED) }
                    .onFailure { feedback.text = cloudFeedback(it) }
            }
        }
        start = action("Start my household", Tone.PRIMARY) { connect(false) }
        join = action("Join with a code") { connect(true) }
        action("Back to Connected sharing", Tone.TEXT) { navigate(Screen.CONNECTED) }
    }
}

private fun MainActivity.openInvitation() {
    openPanel("Invite someone you trust") { dialog ->
        copy("Share the code privately with the person you want to connect. It works once and expires after 24 hours.")
        val feedback = status("Making an invitation…")
        val display = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(display)
        action("Close", Tone.TEXT) { dialog.dismiss() }
        cloudWork(feedback, cloud::createInvite) { result ->
            result.onSuccess { code ->
                feedback.text = ""
                display.copy(code)
                display.action("Copy invitation code", Tone.PRIMARY) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("Life Anchor invitation", code)
                    if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply {
                        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                    }
                    clipboard.setPrimaryClip(clip)
                    feedback.text = "Invitation copied."
                }
            }.onFailure { feedback.text = cloudFeedback(it) }
        }
    }
}

private fun MainActivity.clearAnswerAndOpenConnection() {
    lastQuestion = ""
    lastAnswer = null
    lastAnswerLanguage = null
    navigate(Screen.CONNECTED)
}

fun MainActivity.renderSharedLunch() {
    val host = content
    val role = cloud.role
    cloud.displayName?.let { host.eyebrow(it) }
    host.heading("Shared lunch requests")
    if (role == null) {
        host.copy("Sign in to see shared lunch requests.")
        host.action("Connected sharing") { navigate(Screen.CONNECTED) }
        return
    }
    host.copy("Only questions someone chose to share appear here.")
    val feedback = host.status()
    val records = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    lateinit var refresh: Button

    fun loadRequests() {
        refresh.isEnabled = false
        feedback.text = "Checking for shared lunch requests…"
        cloudWork(feedback, { cloud.questions() }) { result ->
            refresh.isEnabled = true
            result.onSuccess { requests ->
                feedback.text = ""
                records.removeAllViews()
                if (requests.isEmpty()) records.card {
                    heading("No shared questions yet")
                }
                val review: ((Question) -> Unit)? = if (role == CloudRole.PRIYA) {
                    { request -> renderFamilyReply(request, connected = true) }
                } else null
                renderRequestCards(records, requests, review)
            }.onFailure { feedback.text = cloudFeedback(it) }
        }
    }

    refresh = host.action("Refresh requests") { loadRequests() }
    host.addView(records)
    host.action("Back to Connected sharing", Tone.TEXT) { navigate(Screen.CONNECTED) }
    loadRequests()
}
