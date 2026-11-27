package com.lifeanchor.app

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.PersistableBundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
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
                    copy("Start a family or join with an invitation.")
                    action("Set up family sharing", Tone.PRIMARY) { navigate(Screen.HOUSEHOLD) }
                    action("Scan a family invitation") { scanFamilyInvitation() }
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
                action("Scan a family invitation") { scanFamilyInvitation() }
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
        heading("Set up family sharing")
        card(Palette.mint) {
            heading("Start a family")
            copy("Invite one person you trust to answer the lunch questions you choose to share.")
            action("Start my family", Tone.PRIMARY) { openFamilySetup(joining = false) }
        }
        card {
            heading("Join a family")
            copy("Use the invitation from the person you’ll help.")
            action("Scan a family invitation", Tone.BLUE) { scanFamilyInvitation() }
            action("Enter an invitation code", Tone.TEXT) { openFamilySetup(joining = true) }
        }
        action("Back to Connected sharing", Tone.TEXT) { navigate(Screen.CONNECTED) }
    }
}

@Suppress("DEPRECATION") // The app uses framework Activity without AndroidX navigation.
private fun MainActivity.scanFamilyInvitation() {
    startActivityForResult(Intent(this, FamilyInviteScannerActivity::class.java), FamilyInviteScannerActivity.REQUEST)
}

internal fun MainActivity.reviewFamilyInvitation(code: String?) {
    if (cloud.role != null) {
        showError("This account is already connected to a family.")
    } else if (!cloud.signedIn) {
        openPanel(if (code == null) "Use an invitation code" else "Family invitation found") { dialog ->
            copy("Sign in with your own Life Anchor account to review and join the family.")
            action("Sign in to continue", Tone.PRIMARY) {
                pendingFamilyInvitation = code
                navigate(Screen.SIGN_IN, "family-invite")
            }
            action("Cancel", Tone.TEXT) { dialog.dismiss() }
        }
    } else {
        openFamilySetup(joining = true, scannedCode = code)
    }
}

private fun MainActivity.openFamilySetup(joining: Boolean, scannedCode: String? = null) {
    openPanel(if (joining) "Join this family?" else "Start a family") { dialog ->
        if (joining) copy("You’ll be able to see and reply to lunch questions they choose to share with you. Your records on this phone stay private.")
        val name = field("Your display name", initial = store.profileName.takeUnless { it == "My space" }.orEmpty())
        name.filters = arrayOf(InputFilter.LengthFilter(40))
        val invite = if (joining && scannedCode == null) field(
            "Invitation code", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
        ).apply {
            filters = arrayOf(InputFilter.LengthFilter(64))
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
        } else null
        val feedback = status()
        lateinit var confirm: Button
        lateinit var cancel: Button
        confirm = action(if (joining) "Join family" else "Create family", Tone.PRIMARY) {
            val display = name.text.toString().trim()
            if (display.isEmpty()) {
                feedback.text = "Enter the name the other person will see."
                name.requestFocus()
                return@action
            }
            val code = scannedCode ?: invite?.text?.toString()?.let(FamilyInvitation::parseCode)
            if (joining && code == null) {
                feedback.text = "Enter the 32-character code you received."
                invite?.requestFocus()
                return@action
            }
            confirm.isEnabled = false
            cancel.isEnabled = false
            dialog.setCancelable(false)
            feedback.text = if (joining) "Joining the family…" else "Creating your family…"
            cloudWork(feedback, { cloud.connectHousehold(display, code) }) { result ->
                confirm.isEnabled = true
                cancel.isEnabled = true
                dialog.setCancelable(true)
                result.onSuccess { openAfterSetup(if (cloud.role == CloudRole.PRIYA) Screen.SHARED_LUNCH else Screen.CONNECTED) }
                    .onFailure { feedback.text = cloudFeedback(it) }
            }
        }
        cancel = action("Cancel", Tone.TEXT) { dialog.dismiss() }
    }
}

private fun MainActivity.openInvitation() {
    openPanel("Invite someone you trust") { dialog ->
        copy("On their phone, open Life Anchor and choose Profile → Connected sharing → Scan a family invitation.")
        gap(6)
        copy("Share this privately. Each invitation works once, expires after 24 hours, and replaces the previous one.")
        val feedback = status("Making an invitation…")
        val display = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(display)
        cloudWork(feedback, cloud::createInvite) { result ->
            result.onSuccess { code ->
                feedback.text = ""
                display.addInviteQr(code)
                display.eyebrow("Invitation code")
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
        action("Close", Tone.TEXT) { dialog.dismiss() }
    }
}

private fun LinearLayout.addInviteQr(code: String) {
    val size = 246
    val qr = FamilyInvitation.qr(code, size)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        val pixels = IntArray(size * size) { index ->
            if (qr[index % size, index / size]) Color.BLACK else Color.WHITE
        }
        setPixels(pixels, 0, size, 0, 0, size, size)
    }
    val side = context.dp((resources.configuration.screenWidthDp - 64).coerceAtMost(size))
    addView(ImageView(context).apply {
        setImageBitmap(bitmap)
        contentDescription = "Family invitation QR code. A text code is available below."
        scaleType = ImageView.ScaleType.FIT_CENTER
    }, LinearLayout.LayoutParams(side, side).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        topMargin = context.dp(8)
        bottomMargin = context.dp(8)
    })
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
