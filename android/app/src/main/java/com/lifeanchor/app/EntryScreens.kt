package com.lifeanchor.app

import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import kotlin.math.abs

fun MainActivity.renderWelcome(page: Int) {
    val pages = listOf(
        "A little help remembering." to "Life Anchor helps you check everyday details, like where you left your glasses.",
        "Ask in your own words." to "Speak or type a question. If there’s no record, Life Anchor says so.",
        "Share only if you choose." to "Ask someone you trust. Their reply shows who answered and when.",
    )
    val step = page.coerceIn(pages.indices)
    val (title, detail) = pages[step]
    val artwork = listOf(R.drawable.illustration_notes, R.drawable.illustration_listen, R.drawable.illustration_trusted)
    fun move(offset: Int) {
        val next = step + offset
        if (next in pages.indices) navigate(Screen.WELCOME, next.toString())
    }
    content.apply {
        status("${step + 1} of ${pages.size}")
        val slide = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            minimumHeight = context.dp(245)
            illustration(artwork[step], if (resources.configuration.fontScale > 1.3f) 54 else 76)
            gap(8)
            heading(title)
            gap(8)
            copy(detail)
        }
        var startX = 0f
        var startY = 0f
        slide.setOnTouchListener { view, event ->
            val distance = event.x - startX
            val horizontal = abs(distance) > abs(event.y - startY) * 1.4f
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                }
                MotionEvent.ACTION_MOVE -> if (horizontal && abs(distance) > view.context.dp(12)) {
                    view.parent.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_UP -> {
                    view.parent.requestDisallowInterceptTouchEvent(false)
                    if (horizontal && abs(distance) >= view.context.dp(48)) move(if (distance < 0) 1 else -1)
                    else view.performClick()
                }
                MotionEvent.ACTION_CANCEL -> view.parent.requestDisallowInterceptTouchEvent(false)
            }
            true
        }
        addView(slide, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        gap(12)
        if (step == 0 || step == pages.lastIndex) {
            action("Create a profile on this phone", Tone.PRIMARY) { navigate(Screen.SIGN_UP) }
            action("Log in") { navigate(Screen.SIGN_IN, "welcome") }
            if (step == 0) action("See how it works", Tone.TEXT) { move(1) }
        } else {
            action("Next", Tone.PRIMARY) { move(1) }
        }
        if (step > 0) action("Previous", Tone.TEXT) { move(-1) }
    }
}

fun MainActivity.renderSignUp() {
    content.apply {
        heading("Create a profile")
        gap(8)
        copy("Create a profile on this phone to use memories, daily records, and routines.")
        val name = field("Your name")
        name.filters = arrayOf(InputFilter.LengthFilter(40))
        val feedback = status()
        action("Create local profile", Tone.PRIMARY) {
            val displayName = name.text.toString().trim()
            if (displayName.isEmpty()) {
                feedback.text = "Enter a name."
                name.requestFocus()
            } else {
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(name.windowToken, 0)
                store.createLocalProfile(displayName)
                openAfterSetup(Screen.HOME)
            }
        }
        action("Log in to a connected account") { navigate(Screen.SIGN_IN, "welcome") }
        action("Back to welcome", Tone.TEXT) { navigate(Screen.WELCOME) }
    }
}

fun MainActivity.renderSignIn(fromWelcome: Boolean, fromInvitation: Boolean) {
    val host = content
    host.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
    host.heading("Log in")
    host.copy("Use your confirmed Life Anchor account to share questions and replies with family.")
    var preferredRole = if (fromInvitation) CloudRole.PRIYA else null
    if (fromInvitation) {
        host.card(Palette.blue) {
            eyebrow("Joining a family")
            heading(CloudRole.PRIYA.title)
            copy("Review the invitation after signing in.")
        }
    } else {
        lateinit var roleChoice: Button
        roleChoice = host.action("Choose a family role", Tone.BLUE) {
            openFamilyRolePicker { role ->
                preferredRole = role
                roleChoice.text = role?.let { "${it.title} · Change role" } ?: "Choose a family role"
            }
        }
    }
    host.card {
        val hasPreset = BuildConfig.LIFE_ANCHOR_URL.isNotBlank() &&
            BuildConfig.LIFE_ANCHOR_PUBLISHABLE_KEY.isNotBlank()
        val project = if (hasPreset) null else field("Supabase project URL", "https://project.supabase.co",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val key = if (hasPreset) null else field("Publishable key", "sb_publishable_…",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        val email = field("Account email", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val password = field("Account password", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        email.imeOptions = EditorInfo.IME_ACTION_NEXT
        email.nextFocusForwardId = password.id
        password.imeOptions = EditorInfo.IME_ACTION_DONE
        val feedback = status()
        lateinit var connect: Button
        connect = action("Log in", Tone.PRIMARY) {
            val addr = project?.text?.toString() ?: BuildConfig.LIFE_ANCHOR_URL
            val publicKey = key?.text?.toString()?.trim() ?: BuildConfig.LIFE_ANCHOR_PUBLISHABLE_KEY
            val account = email.text.toString().trim()
            val secret = password.text.toString()
            val requestedRole = preferredRole
            connect.isEnabled = false
            feedback.text = "Checking your connection…"
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(password.windowToken, 0)
            cloudWork(feedback, { cloud.signIn(addr, publicKey, account, secret) }) { result ->
                connect.isEnabled = true
                result.onSuccess {
                    password.text.clear()
                    store.finishedOnboarding = true
                    lastQuestion = ""
                    lastAnswer = null
                    lastAnswerLanguage = null
                    val invitation = pendingFamilyInvitation
                    val assignedRole = cloud.role
                    when {
                        assignedRole == null -> {
                            navigate(Screen.HOUSEHOLD, requestedRole?.name)
                            if (fromInvitation) reviewFamilyInvitation(invitation)
                        }
                        fromInvitation -> {
                            navigate(Screen.CONNECTED)
                            showError("This account already belongs to a family. Use an account without a family to accept the invitation.")
                        }
                        requestedRole != null && assignedRole != requestedRole -> navigate(Screen.CONNECTED)
                        assignedRole == CloudRole.PRIYA -> openAfterSetup(Screen.SHARED_LUNCH)
                        else -> openAfterSetup(Screen.HOME)
                    }
                }.onFailure { feedback.text = cloudFeedback(it) }
            }
        }
        password.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                if (connect.isEnabled) connect.performClick()
                true
            } else false
        }
    }
    host.action(if (fromWelcome) "Back to welcome" else "Back to Family sharing", Tone.TEXT) {
        if (fromWelcome) navigate(Screen.WELCOME) else navigate(Screen.CONNECTED)
    }
}

private fun MainActivity.openFamilyRolePicker(selectRole: (CloudRole?) -> Unit) {
    openPanel("Choose a family role", animateEntry = true) { dialog ->
        copy("A connected account keeps its current role.")
        fun choose(role: CloudRole?) {
            selectRole(role)
            dialog.dismiss()
        }
        card(Palette.mint) {
            heading(CloudRole.ASHA.title)
            copy(CloudRole.ASHA.description)
            action("Start a family", Tone.PRIMARY) { choose(CloudRole.ASHA) }
        }
        card(Palette.blue) {
            heading(CloudRole.PRIYA.title)
            copy(CloudRole.PRIYA.description)
            action("Use an invitation") { choose(CloudRole.PRIYA) }
        }
        action("Decide after sign-in", Tone.TEXT) { choose(null) }
        action("Cancel", Tone.TEXT) { dialog.cancel() }
    }
}
