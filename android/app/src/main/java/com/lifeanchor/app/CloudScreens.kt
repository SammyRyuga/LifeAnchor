package com.lifeanchor.app

import android.widget.Button
import android.widget.LinearLayout

fun MainActivity.renderConnectedSharing() {
    val role = cloud.role
    content.apply {
        eyebrow("Asha and Priya")
        heading("Connected sharing")
        copy("Use separate fictional accounts to share today’s lunch question between phones.")

        if (role != null) {
            card {
                eyebrow("Connected")
                heading("Signed in as ${role.label}")
                copy(if (role == CloudRole.ASHA) {
                    "Ask about lunch on Home. Priya receives it only when you choose to share."
                } else {
                    "Review the lunch questions Asha chose to share with you."
                })
                action("Shared lunch requests", Tone.PRIMARY) { navigate(Screen.SHARED_LUNCH) }
                if (role == CloudRole.ASHA) action("Ask about lunch") { navigate(Screen.HOME) }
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

private fun MainActivity.clearAnswerAndOpenConnection() {
    lastQuestion = ""
    lastAnswer = null
    lastAnswerLanguage = null
    navigate(Screen.CONNECTED)
}

fun MainActivity.renderSharedLunch() {
    val host = content
    val role = cloud.role
    host.eyebrow(if (role == CloudRole.PRIYA) "Priya’s view" else "Asha’s view")
    host.heading("Shared lunch requests")
    if (role == null) {
        host.copy("Sign in to see shared lunch requests.")
        host.action("Connected sharing") { navigate(Screen.CONNECTED) }
        return
    }
    host.copy("Only lunch questions Asha chose to share appear here.")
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
