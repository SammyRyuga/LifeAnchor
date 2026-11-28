package com.lifeanchor.app

import android.content.Context
import android.text.InputType
import android.util.Patterns
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import kotlin.math.abs

private val welcomePages = listOf(
    "A little help remembering." to "Find where you left something, check what’s on today, or follow a familiar routine.",
    "Ask in your own words." to "Speak or type a question. Life Anchor answers from your saved records and tells you when there’s no record.",
    "Share only if you choose." to "Ask someone you trust. Their reply shows who answered and when.",
)

internal fun MainActivity.openWelcomeSetup() = navigate(Screen.WELCOME, welcomePages.lastIndex.toString())

fun MainActivity.renderWelcome(page: Int) {
    val step = page.coerceIn(welcomePages.indices)
    val (title, detail) = welcomePages[step]
    val artwork = listOf(R.drawable.illustration_notes, R.drawable.illustration_listen, R.drawable.illustration_trusted)
    fun move(offset: Int) {
        val next = step + offset
        if (next in welcomePages.indices) navigate(Screen.WELCOME, next.toString())
    }
    content.apply {
        status("${step + 1} of ${welcomePages.size}")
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
        if (step == welcomePages.lastIndex) {
            action("Sign up", Tone.PRIMARY) { navigate(Screen.SIGN_UP, "welcome") }
            action("Log in") { navigate(Screen.SIGN_IN, "welcome") }
        } else {
            action("Next", Tone.PRIMARY) { move(1) }
        }
        if (step > 0) action("Previous", Tone.TEXT) { move(-1) }
    }
}

private data class AccountFields(
    val email: EditText,
    val password: EditText,
    private val projectField: EditText?,
    private val keyField: EditText?,
) {
    val project: String get() = projectField?.text?.toString() ?: BuildConfig.LIFE_ANCHOR_URL
    val publicKey: String get() = keyField?.text?.toString()?.trim() ?: BuildConfig.LIFE_ANCHOR_PUBLISHABLE_KEY
}

private fun LinearLayout.accountFields(): AccountFields {
    val hasPreset = BuildConfig.LIFE_ANCHOR_URL.isNotBlank() && BuildConfig.LIFE_ANCHOR_PUBLISHABLE_KEY.isNotBlank()
    val project = if (hasPreset) null else field("Supabase project URL", "https://project.supabase.co",
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
    val key = if (hasPreset) null else field("Publishable key", "sb_publishable_…",
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
    val email = field("Account email", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
    val password = field("Account password", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
    password.isSaveEnabled = false
    email.imeOptions = EditorInfo.IME_ACTION_NEXT
    email.nextFocusForwardId = password.id
    return AccountFields(email, password, project, key)
}

fun MainActivity.renderSignUp(fromWelcome: Boolean, fromInvitation: Boolean) {
    val source = if (fromInvitation) FAMILY_INVITE_SIGN_IN else if (fromWelcome) "welcome" else null
    content.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
    content.heading("Create an account")
    content.copy(if (fromInvitation) "Create an account to review your family invitation."
        else "Use your email and a password to create a Life Anchor account.")
    content.card {
        val fields = accountFields()
        val repeat = field("Confirm password", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        repeat.isSaveEnabled = false
        fields.password.imeOptions = EditorInfo.IME_ACTION_NEXT
        fields.password.nextFocusForwardId = repeat.id
        repeat.imeOptions = EditorInfo.IME_ACTION_DONE
        val feedback = status()
        lateinit var create: Button
        create = action("Create account", Tone.PRIMARY) {
            val email = fields.email.text.toString().trim()
            val password = fields.password.text.toString()
            when {
                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                    feedback.text = "Enter a valid email address."
                    fields.email.requestFocus()
                }
                password.length < 8 -> {
                    feedback.text = "Use at least eight characters for your password."
                    fields.password.requestFocus()
                }
                password != repeat.text.toString() -> {
                    feedback.text = "The passwords don’t match."
                    repeat.requestFocus()
                }
                else -> {
                    create.isEnabled = false
                    feedback.text = "Creating your account…"
                    getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(repeat.windowToken, 0)
                    val project = fields.project
                    val key = fields.publicKey
                    cloudWork(feedback, { cloud.signUp(project, key, email, password) }) { result ->
                        create.isEnabled = true
                        result.onSuccess {
                            fields.password.text.clear()
                            repeat.text.clear()
                            finishAccountEntry(fromInvitation)
                        }.onFailure { feedback.text = cloudFeedback(it) }
                    }
                }
            }
        }
        repeat.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                if (create.isEnabled) create.performClick()
                true
            } else false
        }
    }
    content.action(if (fromWelcome) "Back to welcome" else "Back to Log in", Tone.TEXT) {
        if (fromWelcome) openWelcomeSetup() else navigate(Screen.SIGN_IN, source)
    }
}

fun MainActivity.renderSignIn(fromWelcome: Boolean, fromInvitation: Boolean) {
    val host = content
    host.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
    host.heading("Log in")
    host.copy("Log in with your Life Anchor email and password.")
    if (fromInvitation) {
        host.card(Palette.blue) {
            eyebrow("Joining a family")
            heading(CloudRole.PRIYA.title)
            copy("Review the invitation after signing in.")
        }
    } else {
        host.status("If you’re new to Family sharing, you’ll choose a role after logging in.")
    }
    host.card {
        val fields = accountFields()
        val email = fields.email
        val password = fields.password
        password.imeOptions = EditorInfo.IME_ACTION_DONE
        val feedback = status()
        lateinit var connect: Button
        connect = action("Log in", Tone.PRIMARY) {
            val addr = fields.project
            val publicKey = fields.publicKey
            val account = email.text.toString().trim()
            val secret = password.text.toString()
            connect.isEnabled = false
            feedback.text = "Checking your connection…"
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(password.windowToken, 0)
            cloudWork(feedback, { cloud.signIn(addr, publicKey, account, secret) }) { result ->
                connect.isEnabled = true
                result.onSuccess {
                    password.text.clear()
                    finishAccountEntry(fromInvitation)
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
    host.action("Sign up", Tone.TEXT) {
        navigate(Screen.SIGN_UP, if (fromInvitation) FAMILY_INVITE_SIGN_IN else if (fromWelcome) "welcome" else null)
    }
    host.action(if (fromWelcome) "Back to welcome" else "Back to Family sharing", Tone.TEXT) {
        if (fromWelcome) openWelcomeSetup() else navigate(Screen.CONNECTED)
    }
}

private fun MainActivity.finishAccountEntry(fromInvitation: Boolean) {
    store.finishedOnboarding = true
    lastQuestion = ""
    lastAnswer = null
    lastAnswerLanguage = null
    val invitation = pendingFamilyInvitation
    val assignedRole = cloud.role
    when {
        assignedRole == null -> {
            navigate(Screen.HOUSEHOLD, if (fromInvitation) CloudRole.PRIYA.name else null)
            if (fromInvitation) reviewFamilyInvitation(invitation)
        }
        fromInvitation -> {
            navigate(Screen.CONNECTED)
            showError("This account already belongs to a family. Use an account without a family to accept the invitation.")
        }
        assignedRole == CloudRole.PRIYA -> openAfterSetup(Screen.SHARED_LUNCH)
        else -> openAfterSetup(Screen.HOME)
    }
}
