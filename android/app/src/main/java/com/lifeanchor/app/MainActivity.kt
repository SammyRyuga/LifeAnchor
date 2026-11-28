package com.lifeanchor.app

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Button
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val FAMILY_INVITE_SIGN_IN = "family-invite"
private const val NOTIFICATION_PERMISSION = 719

enum class Screen {
    HOME, REMEMBER, DAY, GUIDE_LIST, GUIDE_DETAIL, QUESTIONS,
    FAMILY, FAMILY_LOCK, FAMILY_MEMORY, FAMILY_EVENTS, FAMILY_GUIDES, FAMILY_INBOX, CONNECTED, SHARED_LUNCH,
    WELCOME, SIGN_IN, SIGN_UP, PROFILE, SETTINGS, ABOUT, HOUSEHOLD, TUTORIAL;

    val isFamily: Boolean get() = name.startsWith("FAMILY")
    val isAccountEntry: Boolean get() = this == WELCOME || this == SIGN_IN || this == SIGN_UP
    val isEntry: Boolean get() = isAccountEntry || this == TUTORIAL
}

class MainActivity : Activity() {
    lateinit var content: LinearLayout
        private set
    lateinit var store: LifeStore
        private set
    lateinit var voice: VoiceController
        private set
    lateinit var cloud: CloudLunch
        private set
    val displayName: String get() = cloud.displayName ?: store.profileName
    private val requiresAccount: Boolean get() = !cloud.signedIn
    private var visible = false

    var familyUnlocked = false
    var lastQuestion = ""
    var lastAnswer: Answer? = null
    var lastAnswerLanguage: Language? = null
    private var current = Screen.HOME
    private var currentId: String? = null
    private var tutorial: TutorialSession? = null
    val isTutorialVisible: Boolean get() = tutorial != null
    internal var activePanel: Dialog? = null
    internal var pendingFamilyInvitation: String? = null
    private var notificationPermissionResult: ((Boolean) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = LifeStore(this)
        voice = VoiceController(this)
        cloud = CloudLunch.get(this)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        }
        val restored = savedInstanceState?.getString("screen")?.let { runCatching { Screen.valueOf(it) }.getOrNull() }
            ?.takeIf { !requiresAccount || it.isAccountEntry }
        val tutorialDestination = savedInstanceState?.getString("tutorial-destination")
            ?.takeIf { !requiresAccount }
            ?.let { runCatching { Screen.valueOf(it) }.getOrNull() }
        if (tutorialDestination != null) {
            tutorial = TutorialSession(tutorialDestination, cloud.role, savedInstanceState.getInt("tutorial-step", -1))
        }
        val start = when {
            cloud.role == CloudRole.PRIYA -> Screen.SHARED_LUNCH
            cloud.role == CloudRole.ASHA -> Screen.HOME
            cloud.signedIn -> Screen.HOUSEHOLD
            store.finishedOnboarding -> Screen.SIGN_IN
            else -> Screen.WELCOME
        }
        if (restored != null || !openNotification(intent)) {
            if (restored == Screen.TUTORIAL && tutorial == null) {
                startTutorial(start)
            } else if (restored == null && store.finishedOnboarding && start in setOf(Screen.HOME, Screen.SHARED_LUNCH)) {
                openAfterSetup(start)
            } else {
                val destination = restored ?: start
                val id = if (restored == null && destination == Screen.SIGN_IN) "welcome"
                    else savedInstanceState?.getString("screenId")
                navigate(destination, id)
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            val lightBars = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(lightBars, lightBars)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (openNotification(intent)) setIntent(intent)
    }

    private fun openNotification(intent: Intent?): Boolean {
        if (requiresAccount) return false
        val destination = when (intent?.action) {
            OPEN_FAMILY_ALERT -> if (cloud.role != null) Screen.SHARED_LUNCH else Screen.CONNECTED
            OPEN_ROUTINE_REMINDER -> if (intent.data?.lastPathSegment?.let { id ->
                store.routines().any { it.id == id && it.steps.isNotEmpty() }
            } == true) Screen.GUIDE_DETAIL else Screen.GUIDE_LIST
            else -> return false
        }
        val routine = intent.data?.lastPathSegment
        intent.action = null
        intent.data = null
        navigate(destination, routine)
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("screen", current.name)
        outState.putString("screenId", currentId)
        tutorial?.let {
            outState.putString("tutorial-destination", it.destination.name)
            outState.putInt("tutorial-step", it.step)
        }
        super.onSaveInstanceState(outState)
    }

    fun today(): LocalDate = LocalDate.now(HOUSEHOLD_ZONE)
    fun now(): LocalTime = LocalTime.now(HOUSEHOLD_ZONE)

    fun openAfterSetup(destination: Screen) {
        if (store.sawTutorial(cloud.role)) navigate(destination)
        else startTutorial(destination)
    }

    fun startTutorial(destination: Screen) {
        tutorial = TutorialSession(destination, cloud.role, -1)
        navigate(Screen.TUTORIAL)
    }

    private fun moveTutorial(session: TutorialSession, step: Int) {
        val steps = tutorialSteps(session.role)
        if (step >= steps.size) {
            finishTutorial()
        } else {
            tutorial = session.copy(step = step)
            navigate(steps.getOrNull(step)?.screen ?: Screen.TUTORIAL)
        }
    }

    fun advanceTutorial() {
        tutorial?.let { moveTutorial(it, it.step + 1) }
    }

    fun finishTutorial() {
        val completed = tutorial ?: return
        tutorial = null
        store.finishTutorial(completed.role)
        navigate(completed.destination)
    }

    fun showError(message: String) {
        openPanel("Life Anchor") { dialog ->
            copy(message)
            action("OK", Tone.PRIMARY) { dialog.dismiss() }
        }
    }

    fun speak(text: String, status: TextView, language: Language = store.language) {
        if (visible) voice.speak(text, language) { status.text = it }
    }

    fun <T> cloudWork(status: TextView, work: () -> T, complete: (Result<T>) -> Unit) {
        cloud.worker.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (!isDestroyed && status.isAttachedToWindow) complete(result)
            }
        }
    }

    fun navigate(screen: Screen, id: String? = null, speakGuideStep: Boolean = false) {
        if (requiresAccount && !screen.isAccountEntry) {
            if (store.finishedOnboarding) navigate(Screen.SIGN_IN, "welcome") else navigate(Screen.WELCOME)
            return
        }
        if (screen !in setOf(Screen.SIGN_IN, Screen.SIGN_UP) || id != FAMILY_INVITE_SIGN_IN) pendingFamilyInvitation = null
        activePanel?.dismiss()
        voice.cancelPendingPermission()
        voice.cancelListening()
        voice.cancelRecording()
        voice.stopPlayback()
        if (!screen.isFamily) familyUnlocked = false
        current = if (screen.isFamily && !familyUnlocked && screen != Screen.FAMILY_LOCK) Screen.FAMILY_LOCK else screen
        currentId = id
        renderShell()
        tutorial?.let { session ->
            val steps = tutorialSteps(session.role)
            val step = steps.getOrNull(session.step)
            if (step != null && !current.isEntry) {
                if (current == step.screen) {
                    content.tutorialTip(step, session.step + 1, steps.size, ::advanceTutorial)
                } else {
                    content.action("Resume tutorial", Tone.TEXT) { navigate(step.screen) }
                }
            }
        }
        when (current) {
            Screen.HOME -> renderHome()
            Screen.REMEMBER -> renderRemember()
            Screen.DAY -> renderDay(id)
            Screen.GUIDE_LIST -> renderGuideList()
            Screen.GUIDE_DETAIL -> renderGuideDetail(id, speakGuideStep)
            Screen.QUESTIONS -> renderQuestions()
            Screen.FAMILY -> renderFamily()
            Screen.FAMILY_LOCK -> renderFamilyLock()
            Screen.FAMILY_MEMORY -> renderFamilyMemories()
            Screen.FAMILY_EVENTS -> renderFamilyEvents()
            Screen.FAMILY_GUIDES -> renderFamilyGuides()
            Screen.FAMILY_INBOX -> renderFamilyInbox()
            Screen.CONNECTED -> renderConnectedSharing()
            Screen.SHARED_LUNCH -> renderSharedQuestions()
            Screen.WELCOME -> renderWelcome(id?.toIntOrNull() ?: 0)
            Screen.SIGN_IN -> renderSignIn(fromWelcome = id == "welcome", fromInvitation = id == FAMILY_INVITE_SIGN_IN)
            Screen.SIGN_UP -> renderSignUp(fromWelcome = id == "welcome", fromInvitation = id == FAMILY_INVITE_SIGN_IN)
            Screen.PROFILE -> renderProfile()
            Screen.SETTINGS -> renderSettings()
            Screen.ABOUT -> renderAbout()
            Screen.HOUSEHOLD -> renderHouseholdSetup(CloudRole.entries.firstOrNull { it.name == id })
            Screen.TUTORIAL -> renderTutorial(tutorial?.role)
        }
        content.gap(12)
    }

    private fun renderShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = PaperTexture(this@MainActivity)
            if (Build.VERSION.SDK_INT >= 30) {
                setOnApplyWindowInsetsListener { view, insets ->
                    val padding = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                    view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
                    insets
                }
            }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isBaselineAligned = false
            setBackgroundColor(Palette.paper)
            setPadding(dp(16), dp(9), dp(16), dp(9))
        }
        val brand = TextView(this).apply {
            text = "Life Anchor"
            textSize = 17f
            includeFontPadding = false
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setTextColor(Palette.ink)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            background = surface(Palette.mint)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        header.addView(brand, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        val spacer = View(this)
        header.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        if (!current.isEntry && current != Screen.PROFILE) {
            val switch = Button(this).apply {
                val label = if (current.isFamily) "My space" else "Profile"
                val compact = resources.configuration.screenWidthDp < 350 || resources.configuration.fontScale > 1.35f
                text = if (compact) "" else label
                if (compact) contentDescription = label
                textSize = 17f
                includeFontPadding = false
                isAllCaps = false
                setTextColor(Palette.ink)
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                minHeight = dp(48)
                minWidth = dp(48)
                gravity = Gravity.CENTER
                val icon = if (current.isFamily) NavigationIcon(Screen.HOME) else getDrawable(R.drawable.ic_profile)
                setCompoundDrawablesRelative(icon?.apply { setBounds(0, 0, dp(21), dp(21)) }, null, null, null)
                compoundDrawablePadding = if (compact) 0 else dp(7)
                val horizontalPadding = dp(if (compact) 13 else 12)
                setPadding(horizontalPadding, dp(6), horizontalPadding, dp(6))
                background = RippleDrawable(ColorStateList.valueOf(0x261859A5), surface(Palette.surface), null)
                stateListAnimator = null
                setOnClickListener { navigate(if (current.isFamily) Screen.HOME else Screen.PROFILE) }
            }
            header.addView(switch, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        root.addView(header)
        root.addView(View(this).apply { setBackgroundColor(Palette.ink) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(2)))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(12))
        }
        scroll.addView(content, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        if (!current.isFamily && !current.isEntry) addNavigation(root)
        setContentView(root)
        root.requestApplyInsets()
    }

    private fun addNavigation(root: LinearLayout) {
        root.addView(View(this).apply { setBackgroundColor(Palette.ink) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(2)))
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Palette.paper)
            setPadding(dp(8), dp(5), dp(8), dp(6))
        }
        val active = if (current == Screen.GUIDE_DETAIL) Screen.GUIDE_LIST else current
        for ((target, label) in listOf(Screen.HOME to "Home", Screen.REMEMBER to "Remember", Screen.DAY to "My day", Screen.GUIDE_LIST to "Guide")) {
            val button = android.widget.Button(this).apply {
                text = label
                textSize = 13f
                isAllCaps = false
                isSelected = target == active
                setTextColor(Palette.ink)
                setTypeface(Typeface.DEFAULT, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                minWidth = 0
                minimumWidth = 0
                minHeight = dp(62)
                setSingleLine(false)
                maxLines = 2
                setPadding(dp(2), dp(5), dp(2), dp(5))
                stateListAnimator = null
                background = RippleDrawable(ColorStateList.valueOf(0x261859A5),
                    surface(if (isSelected) Palette.mint else Palette.paper, thickness = if (isSelected) 2 else 0), null)
                val icon = NavigationIcon(target).apply { setBounds(0, 0, dp(24), dp(24)) }
                setCompoundDrawables(null, icon, null, null)
                compoundDrawablePadding = dp(4)
                setOnClickListener { navigate(target) }
            }
            nav.addView(button, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        root.addView(nav)
    }

    @Deprecated("Handles the Android back button for this single-activity workspace.")
    override fun onBackPressed() {
        val session = tutorial
        if (session != null && tutorialSteps(session.role).getOrNull(session.step)?.screen == current) {
            moveTutorial(session, session.step - 1)
            return
        }
        when (current) {
            Screen.HOME -> super.onBackPressed()
            Screen.WELCOME -> {
                val page = currentId?.toIntOrNull() ?: 0
                if (page > 0) navigate(Screen.WELCOME, (page - 1).toString()) else super.onBackPressed()
            }
            Screen.SIGN_IN -> if (currentId == "welcome") openWelcomeSetup() else navigate(Screen.CONNECTED)
            Screen.SIGN_UP -> if (currentId == "welcome") openWelcomeSetup()
                else navigate(Screen.SIGN_IN, currentId)
            Screen.TUTORIAL -> finishTutorial()
            Screen.SETTINGS, Screen.ABOUT, Screen.CONNECTED -> navigate(Screen.PROFILE)
            Screen.GUIDE_DETAIL -> navigate(Screen.GUIDE_LIST)
            Screen.FAMILY, Screen.FAMILY_LOCK -> navigate(Screen.HOME)
            Screen.FAMILY_MEMORY, Screen.FAMILY_EVENTS, Screen.FAMILY_GUIDES, Screen.FAMILY_INBOX -> navigate(Screen.FAMILY)
            Screen.SHARED_LUNCH -> navigate(Screen.CONNECTED)
            Screen.HOUSEHOLD -> if (currentId == CloudRole.PRIYA.name) navigate(Screen.HOUSEHOLD) else navigate(Screen.CONNECTED)
            else -> navigate(Screen.HOME)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == VoiceController.PERMISSION) {
            voice.permissionResult(grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED)
        }
        if (requestCode == NOTIFICATION_PERMISSION) {
            val action = notificationPermissionResult
            notificationPermissionResult = null
            action?.invoke(LifeNotifications(this).allowed)
        }
    }

    internal fun requestNotifications(onResult: (Boolean) -> Unit) {
        val allowed = LifeNotifications(this).allowed
        if (!allowed && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            if (notificationPermissionResult != null) return
            notificationPermissionResult = onResult
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION)
        } else {
            onResult(allowed)
        }
    }

    @Deprecated("Handles results from the app’s private scanner activity.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != FamilyInviteScannerActivity.REQUEST || resultCode != RESULT_OK || data == null) return
        if (current != Screen.HOUSEHOLD && current != Screen.CONNECTED) return
        val scanned = data.getStringExtra(FamilyInviteScannerActivity.INVITE_CODE)?.let(FamilyInvitation::parseCode)
        if (scanned != null || data.getBooleanExtra(FamilyInviteScannerActivity.ENTER_CODE, false)) {
            reviewFamilyInvitation(scanned)
        }
    }

    override fun onDestroy() {
        activePanel?.dismiss()
        voice.close()
        store.close()
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        visible = true
    }

    override fun onStop() {
        visible = false
        voice.cancelPendingPermission()
        voice.cancelListening()
        voice.cancelRecording()
        voice.stopPlayback()
        super.onStop()
    }

    companion object { val HOUSEHOLD_ZONE: ZoneId = ZoneId.of("Asia/Kolkata") }
}

fun cloudFeedback(error: Throwable): String =
    if (error is CloudProblem) error.message.orEmpty() else "Couldn’t reach Life Anchor online. Check your connection and try again."

fun timestamp(milliseconds: Long): String = java.time.Instant.ofEpochMilli(milliseconds)
    .atZone(MainActivity.HOUSEHOLD_ZONE)
    .format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a 'IST'", Locale.ENGLISH))
