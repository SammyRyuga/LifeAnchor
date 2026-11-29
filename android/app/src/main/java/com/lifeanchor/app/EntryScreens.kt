package com.lifeanchor.app

import android.content.Context
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.Patterns
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout

internal fun MainActivity.openWelcomeSetup() = navigate(Screen.WELCOME)

internal fun MainActivity.renderWelcome() = with(content) {
    setupHeading("Welcome to LifeAnchor",
        "Find a saved memory, check your day, or follow a familiar routine. You can get started on this phone without an account.",
        R.drawable.illustration_notes)
    gap(12)
    action("Get started", Tone.PRIMARY) {
        store.setupStage = SetupStage.LANGUAGE
        resumeLocalSpace()
    }
    action("Log in to an existing account", Tone.TEXT) { navigate(Screen.SIGN_IN, "welcome") }
}

internal fun MainActivity.renderSetupLanguage() = with(content) {
    setupHeading("Choose your answer language",
        "This sets the language for answers and spoken replies. You can change it in Settings.")
    gap(12)
    options(listOf(Language.ENGLISH to "English", Language.HINDI to "हिन्दी"), store.language) {
        store.language = it
    }
    action("Region and time", Tone.TEXT) { openRegionalPreferences() }
    gap(8)
    action("Next", Tone.PRIMARY) { startTutorial(Screen.LOCAL_ROLE) }
    backAndSkip(::navigateBack)
}

internal fun MainActivity.renderLocalRole() = with(content) {
    setupHeading("Who is this for?", "Choose how you’ll use LifeAnchor on this phone.")
    gap(12)
    fun choose(role: ProfileRole) {
        store.profileRole = role
        store.setupStage = SetupStage.PROFILE
        resumeLocalSpace()
    }
    action("For myself") { choose(ProfileRole.PERSONAL) }
    action("I’m helping someone") { choose(ProfileRole.HELPER) }
    backAndSkip(::navigateBack)
}

internal fun MainActivity.renderLocalProfile() = with(content) {
    setupHeading("Set up this phone", "Your memories, day, and routines can stay on this phone.")
    val label = if (store.profileRole == ProfileRole.HELPER) "Name of the person you help (optional)" else "Your name (optional)"
    val name = field(label, initial = store.setupName)
    name.filters = arrayOf(InputFilter.LengthFilter(40))
    name.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
            store.setupName = text?.toString().orEmpty()
        }
        override fun afterTextChanged(text: Editable?) = Unit
    })
    action("Open LifeAnchor", Tone.PRIMARY) {
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(name.windowToken, 0)
        store.finishSetup(name.text.toString().trim())
        resumeLocalSpace()
    }
    backAndSkip(::navigateBack)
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

private fun LinearLayout.accountFields(creating: Boolean = false): AccountFields {
    val editableBackend = BuildConfig.LIFE_ANCHOR_INTERNAL_BACKEND && BuildConfig.LIFE_ANCHOR_URL.isBlank()
    val project = if (!editableBackend) null else field("Supabase project URL", "https://project.supabase.co",
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
    val key = if (!editableBackend) null else field("Publishable key", "sb_publishable_…",
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
    project?.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    key?.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    val email = field("Account email", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
    val password = field("Account password", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
    email.setAutofillHints(View.AUTOFILL_HINT_EMAIL_ADDRESS)
    password.setAutofillHints(if (creating) "newPassword" else View.AUTOFILL_HINT_PASSWORD)
    password.isSaveEnabled = false
    email.imeOptions = EditorInfo.IME_ACTION_NEXT
    email.nextFocusForwardId = password.id
    return AccountFields(email, password, project, key)
}

fun MainActivity.renderSignUp(fromWelcome: Boolean, fromInvitation: Boolean) {
    val source = if (fromInvitation) FAMILY_INVITE_SIGN_IN else if (fromWelcome) "welcome" else null
    content.heading("Create an account")
    if (showUnavailableAccountEntry(fromWelcome)) return
    content.copy(if (fromInvitation) "Create an account to review your family invitation."
        else "Family sharing uses an account. Records saved in your phone profile stay there.")
    content.card {
        val fields = accountFields(creating = true)
        val repeat = field("Confirm password", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        repeat.isSaveEnabled = false
        repeat.setAutofillHints("newPassword")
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
                        result.onSuccess { registration ->
                            fields.password.text.clear()
                            repeat.text.clear()
                            if (registration == RegistrationResult.SIGNED_IN) {
                                finishAccountEntry(fromInvitation)
                            } else {
                                feedback.text = "Check your email and follow the confirmation link. Then return here and log in."
                            }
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
    content.action("Back to Log in", Tone.TEXT) { navigate(Screen.SIGN_IN, source) }
    if (fromWelcome) {
        content.action("Back to welcome", Tone.TEXT) { openWelcomeSetup() }
    } else if (!fromInvitation) {
        content.action("Back to Family sharing", Tone.TEXT) { navigate(Screen.CONNECTED) }
    }
}

fun MainActivity.renderSignIn(fromWelcome: Boolean, fromInvitation: Boolean) {
    val host = content
    host.heading("Log in")
    if (showUnavailableAccountEntry(fromWelcome)) return
    host.copy("Log in with your LifeAnchor email and password.")
    if (fromInvitation) {
        host.card(Palette.blue) {
            eyebrow("Joining a family")
            heading(CloudRole.PRIYA.title)
            copy("Review the invitation after signing in.")
        }
    } else {
        host.copy("This opens your account’s own space. To return to your phone profile later, sign out in Family sharing.")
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
            if (!Patterns.EMAIL_ADDRESS.matcher(account).matches() || secret.isBlank()) {
                feedback.text = "Enter your email and password."
                if (!Patterns.EMAIL_ADDRESS.matcher(account).matches()) email.requestFocus() else password.requestFocus()
                return@action
            }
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
        if (BuildConfig.LIFE_ANCHOR_RECOVERY_CODES && BuildConfig.LIFE_ANCHOR_URL.isNotBlank() &&
            BuildConfig.LIFE_ANCHOR_PUBLISHABLE_KEY.isNotBlank()) {
            action("Forgot password?", Tone.TEXT) { openPasswordRecovery(email.text.toString().trim()) }
        }
    }
    host.action("Create account", Tone.TEXT) {
        navigate(Screen.SIGN_UP, if (fromInvitation) FAMILY_INVITE_SIGN_IN else if (fromWelcome) "welcome" else null)
    }
    host.action(if (fromWelcome) "Back to welcome" else "Back to Family sharing", Tone.TEXT) {
        if (fromWelcome) openWelcomeSetup() else navigate(Screen.CONNECTED)
    }
}

private fun MainActivity.showUnavailableAccountEntry(fromWelcome: Boolean): Boolean {
    if (familyConnectionAvailable) return false
    content.card { copy(FAMILY_CONNECTION_UNAVAILABLE) }
    content.action(if (fromWelcome) "Back to welcome" else "Back to Family sharing", Tone.TEXT) {
        if (fromWelcome) openWelcomeSetup() else navigate(Screen.CONNECTED)
    }
    return true
}

private fun MainActivity.finishAccountEntry(fromInvitation: Boolean) {
    store.finishSetup()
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
        assignedRole == CloudRole.PRIYA -> navigate(Screen.SHARED_LUNCH)
        else -> navigate(Screen.HOME)
    }
}
