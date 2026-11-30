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
        illustratedHeading("Family sharing", R.drawable.illustration_family_invite)
        copy("Connect with someone you trust and see the questions shared between you.")
        status("Only questions you choose to send and their replies are shared. Your saved records stay on this phone.")

        val protection = status()
        deviceUnlockControl(this, protection)
        if (!familyConnectionAvailable && !cloud.signedIn) {
            card { copy(FAMILY_CONNECTION_UNAVAILABLE) }
            if (!cloud.reconnectRequired) return@apply
        }

        if (cloud.signedIn) {
            card {
                heading(cloud.displayName?.let { "Signed in as $it" } ?: "Signed in")
                if (role == null) {
                    copy("Start a family to receive help, or join with an invitation from someone you support.")
                    action("Start a family", Tone.PRIMARY) { navigate(Screen.HOUSEHOLD, CloudRole.ASHA.name) }
                    action("Join a family") { navigate(Screen.HOUSEHOLD, CloudRole.PRIYA.name) }
                } else {
                    familyRole(role)
                    action("Shared questions", Tone.PRIMARY) { navigate(Screen.SHARED_LUNCH) }
                    if (role == CloudRole.ASHA) {
                        action("Invite someone you trust") { openInvitation() }
                        action("Join a family instead") { navigate(Screen.HOUSEHOLD, CloudRole.PRIYA.name) }
                    }
                }
            }
            val feedback = status()
            lateinit var signOut: Button
            signOut = familySignOutAction(this) {
                signOut.isEnabled = false
                feedback.text = "Signing out…"
                cloudWork(feedback, cloud::signOut) { result ->
                    signOut.isEnabled = true
                    result.onSuccess { resumeLocalSpace() }
                        .onFailure { feedback.text = cloudFeedback(it) }
                }
            }
        } else {
            card {
                if (cloud.reconnectRequired) {
                    copy("Your shared questions are available when you log in again.")
                }
                if (familyConnectionAvailable) {
                    action("Start a family", Tone.PRIMARY) { navigate(Screen.HOUSEHOLD, CloudRole.ASHA.name) }
                    action("Join a family") { navigate(Screen.HOUSEHOLD, CloudRole.PRIYA.name) }
                    action(if (cloud.reconnectRequired) "Log in again" else "Log in", Tone.PRIMARY) { navigate(Screen.SIGN_IN) }
                    if (!cloud.reconnectRequired) action("Create account") { navigate(Screen.SIGN_UP) }
                }
                val feedback = status()
                if (cloud.reconnectRequired) action("Disconnect and use this phone", Tone.DESTRUCTIVE) {
                    feedback.text = "Disconnecting…"
                    cloudWork(feedback, cloud::signOut) { result ->
                        result.onSuccess { resumeLocalSpace() }.onFailure { feedback.text = cloudFeedback(it) }
                    }
                }
            }
        }
    }
}

internal fun MainActivity.familySignOutAction(host: LinearLayout, onSignOut: () -> Unit): Button =
    host.action("Sign out", Tone.DESTRUCTIVE) {
        confirmAction(
            "Sign out of Family sharing?",
            "You’ll return to the phone profile. Log back in to open this account’s saved records and shared questions.",
            "Sign out", "Stay signed in", acceptTone = Tone.DESTRUCTIVE, onConfirm = onSignOut,
        )
    }

internal fun LinearLayout.familyRole(role: CloudRole) {
    gap(8)
    eyebrow("Family role")
    heading(role.title)
    copy(role.description)
}

fun MainActivity.renderHouseholdSetup(destination: String?) {
    content.apply {
        if (destination == CloudRole.PRIYA.name || destination == FAMILY_INVITE_SIGN_IN) {
            heading("Join a family")
            copy("Use an invitation to join as the trusted person.")
            card(Palette.blue) {
                action("Scan a family invitation", Tone.PRIMARY) { scanFamilyInvitation() }
                action("Enter an invitation code") { openInvitationEntry() }
            }
            if (destination == FAMILY_INVITE_SIGN_IN && cloud.signedIn) pendingFamilyInvitation?.let { code ->
                action("Review invitation") { openFamilySetup(code) }
                content.post { if (isAttachedToWindow && pendingFamilyInvitation == code) openFamilySetup(code) }
            }
            action("Back to Family sharing") { navigate(Screen.CONNECTED) }
        } else if (destination == CloudRole.ASHA.name) {
            heading("Start a family")
            copy("Create a family and share a QR code or invitation code with someone you trust.")
            if (cloud.signedIn && cloud.role == null) {
                action("Set up my family", Tone.PRIMARY) { openFamilySetup() }
                content.post { if (isAttachedToWindow && cloud.role == null) openFamilySetup() }
            } else if (!cloud.signedIn) {
                action("Log in to continue", Tone.PRIMARY) { navigate(Screen.SIGN_IN, FAMILY_START_SIGN_IN) }
                action("Create account") { navigate(Screen.SIGN_UP, FAMILY_START_SIGN_IN) }
            } else {
                copy("This account already belongs to a family.")
            }
            action("Back to Family sharing") { navigate(Screen.CONNECTED) }
        } else {
            heading("Choose your family role")
            copy("Choose how you want to use LifeAnchor together.")
            card(Palette.mint) {
                heading("I use LifeAnchor")
                copy(CloudRole.ASHA.description)
                action("Start a family", Tone.PRIMARY) { navigate(Screen.HOUSEHOLD, CloudRole.ASHA.name) }
            }
            card(Palette.blue) {
                heading("I’m helping someone")
                copy(CloudRole.PRIYA.description)
                action("Join a family") { navigate(Screen.HOUSEHOLD, CloudRole.PRIYA.name) }
            }
            action("Back to Family sharing") { navigate(Screen.CONNECTED) }
        }
    }
}

@Suppress("DEPRECATION") // The app uses framework Activity without AndroidX navigation.
private fun MainActivity.scanFamilyInvitation() {
    startActivityForResult(Intent(this, FamilyInviteScannerActivity::class.java), FamilyInviteScannerActivity.REQUEST)
}

internal fun MainActivity.reviewFamilyInvitation(code: String?) {
    if (code == null) {
        openInvitationEntry()
    } else if (!cloud.signedIn) {
        openPanel("Family invitation found", animateEntry = true) { dialog ->
            invitationSummary("Review before joining", "Log in or create an account, then review the invitation before you join as the trusted person.")
            action("Log in to continue", Tone.PRIMARY) {
                pendingFamilyInvitation = code
                navigate(Screen.SIGN_IN, FAMILY_INVITE_SIGN_IN)
            }
            action("Create account") {
                pendingFamilyInvitation = code
                navigate(Screen.SIGN_UP, FAMILY_INVITE_SIGN_IN)
            }
            action("Cancel") { dialog.dismiss() }
        }
    } else {
        pendingFamilyInvitation = code
        navigate(Screen.HOUSEHOLD, FAMILY_INVITE_SIGN_IN)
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
                reviewFamilyInvitation(code)
            }
        }
        action("Cancel") { dialog.dismiss() }
    }
}

private fun MainActivity.openFamilySetup(code: String? = null) {
    val joining = code != null
    openPanel(if (joining) "Join this family?" else "Start a family", animateEntry = joining) { dialog ->
        val previewStatus = if (joining) status() else null
        val inviter = if (joining) LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }.also { addView(it) } else null
        if (joining) {
            card(Palette.blue) {
                heading("You’ll join as a trusted person")
                copy("You can answer questions they choose to send. Memories, activities, and routines stay on each phone.")
            }
        } else familyRole(CloudRole.ASHA)
        val name = field("Your display name", initial = store.profileName.takeUnless { it == "My space" }.orEmpty())
        name.filters = arrayOf(InputFilter.LengthFilter(40))
        val feedback = status()
        lateinit var confirm: Button
        lateinit var cancel: Button
        var reviewed: InvitationPreview? = null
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
            val preview = reviewed
            cloudWork(feedback, { cloud.connectHousehold(display, code, preview) }) { result ->
                confirm.isEnabled = true
                cancel.isEnabled = true
                dialog.setCancelable(true)
                result.onSuccess {
                    navigate(if (joining) Screen.SHARED_LUNCH else Screen.CONNECTED)
                    if (joining) openPanel("You joined the family", animateEntry = true) { confirmation ->
                        copy("You’re connected as the trusted person. Shared questions will appear here.")
                        action("See shared questions", Tone.PRIMARY) { confirmation.dismiss() }
                    } else openInvitation()
                }
                    .onFailure { feedback.text = cloudFeedback(it) }
            }
        }
        confirm.isEnabled = !joining
        if (code != null && previewStatus != null && inviter != null) {
            lateinit var retry: Button
            fun checkInvitation() {
                retry.visibility = View.GONE
                previewStatus.text = "Checking who invited you…"
                cloudWork(previewStatus, { cloud.invitationPreview(code) }) { result ->
                    result.onSuccess { preview ->
                        reviewed = preview
                        inviter.invitationIdentity("Invited by", preview.name, preview.avatar, preview.expiresAt)
                        if (preview.previousHousehold != null) {
                            inviter.copy("Joining will close your unused family and cancel its invitation. Your account and records on this phone stay yours.")
                            confirm.text = "Close my unused family and join"
                        }
                        previewStatus.text = ""
                        confirm.isEnabled = true
                    }.onFailure { error ->
                        previewStatus.text = cloudFeedback(error)
                        if (error !is CloudProblem) retry.visibility = View.VISIBLE
                    }
                }
            }
            retry = action("Try checking again", Tone.SECONDARY, ::checkInvitation)
            checkInvitation()
        }
        cancel = action("Cancel") { dialog.dismiss() }
    }
}

private fun LinearLayout.invitationSummary(title: String, message: String) {
    card(Palette.blue) {
        illustratedHeading(title, R.drawable.illustration_family_invite)
        copy(message)
    }
}

private fun LinearLayout.invitationIdentity(label: String, name: String, avatar: ProfileAvatar?, expiresAt: Long? = null) {
    card(Palette.mint) {
        val identity = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            isBaselineAligned = false
        }
        addView(identity)
        identity.illustration(avatar?.artwork ?: R.drawable.ic_profile, 48)
        val details = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            tag = "card"
        }
        identity.addView(details, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.dp(UiSpace.M)
        })
        details.eyebrow(label)
        details.heading(name).accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        expiresAt?.let { details.supporting("Expires ${timestamp(it)}") }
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
                display.renderInvitationContent(code, displayName, cloud.profileAvatar) {
                    feedback.text = "Invitation copied."
                }
                if (ValueAnimator.areAnimatorsEnabled()) {
                    display.alpha = .65f
                    display.animate().alpha(1f).setDuration(180)
                        .setInterpolator(PathInterpolator(.2f, 0f, 0f, 1f)).start()
                }
            }.onFailure { feedback.text = cloudFeedback(it) }
        }
        action("Close") { dialog.dismiss() }
    }
}

internal fun LinearLayout.renderInvitationContent(code: String, name: String, avatar: ProfileAvatar?, onCopied: () -> Unit) {
    invitationIdentity("Inviting from", name, avatar)
    card {
        heading("Scan to join").gravity = Gravity.CENTER_HORIZONTAL
        addInviteQr(code)
        supporting("One use · Expires in 24 hours").gravity = Gravity.CENTER_HORIZONTAL
        gap(UiSpace.M)
        supporting("1. On the other phone, open Family sharing.")
        supporting("2. Choose Join a family, then scan this code.")
    }
    gap(UiSpace.L)
    sectionTitle("Send a code instead")
    val codeLabel = copy(code).apply {
        typeface = Typeface.MONOSPACE
        visibility = View.GONE
    }
    action("Copy invitation code") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("LifeAnchor invitation", code)
        if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
        clipboard.setPrimaryClip(clip)
        onCopied()
    }
    lateinit var reveal: Button
    reveal = action("Show invitation code") {
        val show = codeLabel.visibility != View.VISIBLE
        codeLabel.visibility = if (show) View.VISIBLE else View.GONE
        reveal.text = if (show) "Hide invitation code" else "Show invitation code"
    }
    gap(UiSpace.M)
    supporting("Share privately. A new invitation replaces the previous one.")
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
        contentDescription = "Family invitation QR code. Use Copy invitation code for a text alternative."
        scaleType = ImageView.ScaleType.FIT_CENTER
    }, LinearLayout.LayoutParams(size, size).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        topMargin = context.dp(8)
        bottomMargin = context.dp(8)
    })
}

fun MainActivity.renderSharedQuestions() {
    val host = content
    val role = cloud.role
    host.illustratedHeading("Shared questions", R.drawable.illustration_trusted)
    host.gap(UiSpace.XS)
    if (role == null) {
        host.supporting(if (cloud.signedIn) "Start or join a family to share questions."
            else "Log in to reconnect and see your family’s questions.")
        host.action(if (cloud.signedIn) "Start or join a family" else "Reconnect in Family sharing") {
            navigate(Screen.CONNECTED)
        }
        return
    }
    host.supporting(if (role == CloudRole.ASHA) "See the questions you sent and the replies you received."
        else "Review and answer the questions shared with you.")
    val feedback = host.status()
    val connection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    host.addView(connection)
    val records = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    lateinit var refresh: Button

    fun loadRequests() {
        refresh.isEnabled = false
        feedback.text = "Checking for shared questions…"
        cloudWork(feedback, { cloud.familyPartner() to cloud.questions() }) { result ->
            refresh.isEnabled = true
            result.onSuccess { (partner, requests) ->
                feedback.text = ""
                connection.removeAllViews()
                connection.sharedConnection(role, partner)
                records.removeAllViews()
                if (requests.isEmpty()) records.emptySharedQuestions()
                val review: ((Question) -> Unit)? = if (role == CloudRole.PRIYA) {
                    { request -> renderFamilyReply(request, connected = true) }
                } else null
                val (answered, pending) = requests.partition { it.replyAt != null }
                if (pending.isNotEmpty()) {
                    records.gap(UiSpace.L)
                    records.sectionTitle(if (role == CloudRole.ASHA) "Questions sent" else "Waiting for your reply")
                    renderRequestCards(records, pending, review)
                }
                if (answered.isNotEmpty()) {
                    records.gap(UiSpace.L)
                    records.sectionTitle(if (role == CloudRole.ASHA) "Received replies" else "Answered questions")
                    renderRequestCards(records, answered, null, listenToReplies = true)
                }
            }.onFailure {
                feedback.text = cloudFeedback(it)
                if (!cloud.signedIn) navigate(Screen.CONNECTED)
            }
        }
    }

    refresh = host.action("Refresh requests", Tone.SECONDARY) { loadRequests() }
    host.addView(records)
    host.action("Back to Family sharing") { navigate(Screen.CONNECTED) }
    loadRequests()
}

internal fun LinearLayout.sharedConnection(role: CloudRole, partner: String?) {
    card(Palette.mint) {
        eyebrow(if (role == CloudRole.ASHA) "Trusted person" else "Person you help")
        if (partner == null) supporting("Waiting for the other person to join.") else heading(partner)
    }
}

internal fun LinearLayout.emptySharedQuestions() {
    card {
        illustration(R.drawable.illustration_trusted, 56)
        gap(UiSpace.S)
        heading("No shared questions yet")
        gap(UiSpace.XS)
        supporting("A question appears here after someone chooses to send it.")
    }
}
