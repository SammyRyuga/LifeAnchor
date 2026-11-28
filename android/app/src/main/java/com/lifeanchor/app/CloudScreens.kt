package com.lifeanchor.app

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.PersistableBundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout

fun MainActivity.renderConnectedSharing() {
    val role = cloud.role
    content.apply {
        heading("Family sharing")
        copy("Ask someone you trust about lunch and see their reply here.")
        status("Memories, daily activities, and routines stay on this phone.")

        if (cloud.signedIn) {
            card {
                heading(cloud.displayName?.let { "Signed in as $it" } ?: "Signed in")
                if (role == null) {
                    copy("Start a family or join with an invitation.")
                    action("Set up family sharing", Tone.PRIMARY) { navigate(Screen.HOUSEHOLD) }
                    action("Scan a family invitation") { scanFamilyInvitation() }
                } else {
                    familyRole(role)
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
                    copy("Your shared lunch records are available when you log in again.")
                }
                action(if (cloud.reconnectRequired) "Log in again" else "Log in", Tone.PRIMARY) { navigate(Screen.SIGN_IN) }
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

internal fun LinearLayout.familyRole(role: CloudRole) {
    gap(8)
    eyebrow("Family role")
    heading(role.title)
    copy(role.description)
}

fun MainActivity.renderHouseholdSetup(preferredRole: CloudRole?) {
    content.apply {
        heading("Set up family sharing")
        if (preferredRole != CloudRole.PRIYA) {
            card(Palette.mint) {
                eyebrow("Start a family")
                heading(CloudRole.ASHA.title)
                copy(CloudRole.ASHA.description)
                action("Start my family", Tone.PRIMARY) { openFamilySetup() }
            }
        }
        if (preferredRole != CloudRole.ASHA) {
            card(Palette.blue) {
                eyebrow("Join a family")
                heading(CloudRole.PRIYA.title)
                copy(CloudRole.PRIYA.description)
                action("Scan a family invitation") { scanFamilyInvitation() }
                action("Enter an invitation code", Tone.TEXT) { openInvitationEntry() }
            }
        }
        if (preferredRole != null) {
            action("Show both family roles", Tone.TEXT) { navigate(Screen.HOUSEHOLD) }
        }
        action("Back to Family sharing", Tone.TEXT) { navigate(Screen.CONNECTED) }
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
        openPanel(if (code == null) "Use an invitation code" else "Family invitation found", animateEntry = true) { dialog ->
            invitationSummary("Review before joining", "Log in with your own Life Anchor account to see what joining shares.")
            action("Log in to continue", Tone.PRIMARY) {
                pendingFamilyInvitation = code
                navigate(Screen.SIGN_IN, FAMILY_INVITE_SIGN_IN)
            }
            action("Cancel", Tone.TEXT) { dialog.dismiss() }
        }
    } else {
        if (code == null) openInvitationEntry() else openFamilySetup(code)
    }
}

private fun MainActivity.openInvitationEntry() {
    openPanel("Enter an invitation code", animateEntry = true) { dialog ->
        val input = field("Invitation code", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
            .apply {
                filters = arrayOf(InputFilter.LengthFilter(64))
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            }
        val feedback = status()
        action("Review invitation", Tone.PRIMARY) {
            val code = FamilyInvitation.parseCode(input.text.toString())
            if (code == null) {
                feedback.text = "Enter the 32-character code you received."
                input.requestFocus()
            } else {
                openFamilySetup(code)
            }
        }
        action("Cancel", Tone.TEXT) { dialog.dismiss() }
    }
}

private fun MainActivity.openFamilySetup(code: String? = null) {
    val joining = code != null
    openPanel(if (joining) "Join this family?" else "Start a family", animateEntry = joining) { dialog ->
        val previewStatus = if (joining) status() else null
        val inviter = if (joining) LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }.also { addView(it) } else null
        if (joining) invitationSummary(
            CloudRole.PRIYA.title,
            "You can see and reply to lunch questions they choose to share. Records on this phone stay private.",
        )
        else familyRole(CloudRole.ASHA)
        val name = field("Your display name", initial = store.profileName.takeUnless { it == "My space" }.orEmpty())
        name.filters = arrayOf(InputFilter.LengthFilter(40))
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
        confirm.isEnabled = !joining
        if (code != null && previewStatus != null && inviter != null) {
            lateinit var retry: Button
            fun checkInvitation() {
                retry.visibility = View.GONE
                previewStatus.text = "Checking who invited you…"
                cloudWork(previewStatus, { cloud.invitationSender(code) }) { result ->
                    result.onSuccess { displayName ->
                        inviter.card(Palette.mint) {
                            eyebrow("Invited by")
                            heading(displayName).accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                        }
                        previewStatus.text = ""
                        confirm.isEnabled = true
                    }.onFailure { error ->
                        previewStatus.text = cloudFeedback(error)
                        if (error !is CloudProblem) retry.visibility = View.VISIBLE
                    }
                }
            }
            retry = action("Try checking again", Tone.TEXT, ::checkInvitation)
            checkInvitation()
        }
        cancel = action("Cancel", Tone.TEXT) { dialog.dismiss() }
    }
}

private fun LinearLayout.invitationSummary(title: String, message: String) {
    card(Palette.blue) {
        illustratedHeading(title, R.drawable.illustration_family_invite)
        copy(message)
    }
}

private fun MainActivity.openInvitation() {
    openPanel("Invite someone you trust", animateEntry = true) { dialog ->
        val feedback = status("Creating your QR code…")
        val display = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(display)
        cloudWork(feedback, cloud::createInvite) { result ->
            result.onSuccess { code ->
                feedback.text = ""
                display.card(Palette.mint) {
                    eyebrow("Scan with the other phone").gravity = Gravity.CENTER_HORIZONTAL
                    addInviteQr(code)
                    eyebrow("One use · Valid for 24 hours").gravity = Gravity.CENTER_HORIZONTAL
                }
                display.gap(12)
                display.copy("On the other phone, open Family sharing in Life Anchor and choose Scan a family invitation.")
                display.card {
                    eyebrow("Invitation code")
                    copy(code).typeface = Typeface.MONOSPACE
                    action("Copy invitation code", Tone.PRIMARY) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Life Anchor invitation", code)
                        if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply {
                            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                        }
                        clipboard.setPrimaryClip(clip)
                        feedback.text = "Invitation copied."
                    }
                }
                display.gap(8)
                display.status("Share privately. A new invitation replaces the previous one.")
                if (ValueAnimator.areAnimatorsEnabled()) {
                    display.alpha = .65f
                    display.animate().alpha(1f).setDuration(180)
                        .setInterpolator(PathInterpolator(.2f, 0f, 0f, 1f)).start()
                }
            }.onFailure { feedback.text = cloudFeedback(it) }
        }
        action("Close", Tone.TEXT) { dialog.dismiss() }
    }
}

private fun LinearLayout.addInviteQr(code: String) {
    val size = context.dp((resources.configuration.screenWidthDp - 96).coerceIn(96, 220))
    val qr = FamilyInvitation.qr(code, size)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        val pixels = IntArray(size * size) { index ->
            if (qr[index % size, index / size]) Color.BLACK else Color.WHITE
        }
        setPixels(pixels, 0, size, 0, 0, size, size)
    }
    addView(ImageView(context).apply {
        setImageBitmap(bitmap)
        contentDescription = "Family invitation QR code. A text code is available below."
        scaleType = ImageView.ScaleType.FIT_CENTER
    }, LinearLayout.LayoutParams(size, size).apply {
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
        host.copy("Log in to see shared lunch requests.")
        host.action("Family sharing") { navigate(Screen.CONNECTED) }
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
    host.action("Back to Family sharing", Tone.TEXT) { navigate(Screen.CONNECTED) }
    loadRequests()
}
