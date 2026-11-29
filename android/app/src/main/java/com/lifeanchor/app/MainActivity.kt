package com.lifeanchor.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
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
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val FAMILY_INVITE_SIGN_IN = "family-invite"
private const val NOTIFICATION_PERMISSION = 719

enum class Screen {
    HOME, REMEMBER, QUICK_MEMORY, LOCAL_MEMORY, DAY, LOCAL_ACTIVITY, GUIDE_LIST, GUIDE_DETAIL, LOCAL_ROUTINE, QUESTIONS,
    FAMILY, FAMILY_LOCK, FAMILY_MEMORY, FAMILY_EVENTS, FAMILY_GUIDES, FAMILY_INBOX, CONNECTED, SHARED_LUNCH,
    WELCOME, LANGUAGE, LOCAL_PROFILE, SIGN_IN, SIGN_UP,
    PROFILE, SETTINGS, ABOUT, HOUSEHOLD, TUTORIAL, PLANS_PREVIEW;

    val isFamily: Boolean get() = name.startsWith("FAMILY")
    val isAccountEntry: Boolean get() = this == SIGN_IN || this == SIGN_UP
    val isSetup: Boolean get() = this in setOf(WELCOME, LANGUAGE, LOCAL_PROFILE)
    val isEntry: Boolean get() = isSetup || isAccountEntry || this == TUTORIAL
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
    private var visible = false

    var familyUnlocked = false
    var lastQuestion = ""
    var lastAnswer: Answer? = null
    var lastAnswerLanguage: Language? = null
    internal var recentMemory: Pair<String, Long>? = null
    private var current = Screen.HOME
    private var currentId: String? = null
    private var tutorial: TutorialSession? = null
    val isTutorialVisible: Boolean get() = tutorial != null
    internal var activePanel: Dialog? = null
    internal var pendingFamilyInvitation: String? = null
    private var notificationPermissionResult: ((Boolean) -> Unit)? = null
    private var removeBackCallback: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cloud = CloudLunch.get(this)
        store = LifeStore(this)
        voice = VoiceController(this)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.isNavigationBarContrastEnforced = false
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
        }
        val state = savedInstanceState?.takeIf { it.getString("local-space") == store.space.id }
        val restored = state?.getString("screen")?.let(::restoreScreen)
        pendingFamilyInvitation = state?.getString("pending-family-invitation")
        state?.getString("tutorial-destination")?.let {
            val savedActions = state.getStringArrayList("tutorial-actions").orEmpty()
            restoreScreen(it)?.let { destination ->
                tutorial = TutorialSession(destination, state.getInt("tutorial-step", -1),
                    PracticeAction.entries.filterTo(mutableSetOf()) { action -> action.name in savedActions })
            }
        }
        if (restored != null && (restored != Screen.TUTORIAL || tutorial != null)) {
            navigate(restored, state.getString("screenId"))
        } else if (!openNotification(intent)) {
            resumeLocalSpace()
        }
        LifeNotifications(this, store.space).rescheduleReminders()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (openCurrentStore()) resumeLocalSpace()
        if (openNotification(intent)) setIntent(intent)
    }

    private fun restoreScreen(name: String): Screen? =
        if (name == "LOCAL_ROLE") Screen.LOCAL_PROFILE else Screen.entries.firstOrNull { it.name == name }

    private fun openNotification(intent: Intent?): Boolean {
        if (store.setupStage != SetupStage.COMPLETE && cloud.localAccountSpace == null) return false
        val destination = when (intent?.action) {
            OPEN_FAMILY_ALERT -> if (cloud.role != null && intent.getStringExtra("space") == store.space.id) {
                Screen.SHARED_LUNCH
            } else return false
            OPEN_ROUTINE_REMINDER -> if (intent.getStringExtra("space") != store.space.id) {
                return false
            } else if (intent.data?.lastPathSegment?.let { id ->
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
        outState.putString("local-space", store.space.id)
        outState.putString("screen", current.name)
        outState.putString("screenId", currentId)
        outState.putString("pending-family-invitation", pendingFamilyInvitation)
        tutorial?.let {
            outState.putString("tutorial-destination", it.destination.name)
            outState.putInt("tutorial-step", it.step)
            outState.putStringArrayList("tutorial-actions", it.actions.mapTo(ArrayList()) { action -> action.name })
        }
        super.onSaveInstanceState(outState)
    }

    fun today(): LocalDate = LocalDate.now(localZone)
    fun now(): LocalTime = LocalTime.now(localZone)

    internal fun resumeLocalSpace() {
        when {
            cloud.role == CloudRole.PRIYA -> navigate(Screen.SHARED_LUNCH)
            cloud.localAccountSpace != null -> navigate(Screen.HOME)
            else -> when (store.setupStage) {
                SetupStage.WELCOME -> navigate(Screen.WELCOME)
                SetupStage.LANGUAGE -> navigate(Screen.LANGUAGE)
                SetupStage.TUTORIAL -> {
                    tutorial = TutorialSession(Screen.LOCAL_PROFILE, store.setupPractice, store.setupPracticeActions)
                    navigate(Screen.TUTORIAL)
                }
                SetupStage.PROFILE -> navigate(Screen.LOCAL_PROFILE)
                SetupStage.COMPLETE -> navigate(Screen.HOME)
            }
        }
    }

    fun startTutorial(destination: Screen) {
        tutorial = TutorialSession(destination, -1)
        if (destination == Screen.LOCAL_PROFILE) {
            store.setupPractice = -1
            store.setupPracticeActions = emptySet()
            store.setupStage = SetupStage.TUTORIAL
        }
        navigate(Screen.TUTORIAL)
    }

    internal fun moveTutorial(step: Int) {
        val session = tutorial ?: return
        if (step < -1) {
            tutorial = null
            if (session.destination == Screen.LOCAL_PROFILE) {
                store.setupStage = SetupStage.LANGUAGE
                navigate(Screen.LANGUAGE)
            } else navigate(session.destination)
            return
        }
        tutorial = session.copy(step = step)
        if (session.destination == Screen.LOCAL_PROFILE) store.setupPractice = step
        navigate(Screen.TUTORIAL)
    }

    internal fun finishTutorial() {
        val completed = tutorial ?: return
        tutorial = null
        if (completed.destination == Screen.LOCAL_PROFILE) store.setupStage = SetupStage.PROFILE
        navigate(completed.destination)
    }

    internal fun markPractice(action: PracticeAction) {
        val session = tutorial ?: return
        val actions = when (action) {
            PracticeAction.ASK -> session.actions - PracticeAction.PRIVATE + action
            PracticeAction.PRIVATE -> session.actions - PracticeAction.ASK + action
            else -> session.actions + action
        }
        tutorial = session.copy(actions = actions)
        if (session.destination == Screen.LOCAL_PROFILE) store.setupPracticeActions = actions
    }

    fun showError(message: String) {
        openPanel("LifeAnchor") { dialog ->
            copy(message)
            action("OK", Tone.PRIMARY) { dialog.dismiss() }
        }
    }

    fun speak(text: String, status: TextView, language: Language = store.language) {
        if (visible) voice.speak(text, language) { status.text = it }
    }

    fun <T> cloudWork(status: TextView, work: () -> T, complete: (Result<T>) -> Unit) {
        if (openCurrentStore()) {
            resumeLocalSpace()
            return
        }
        val account = cloud.localAccountSpace
        cloud.worker.execute {
            val result = runCatching {
                if (account != cloud.localAccountSpace) throw CloudProblem("Your profile changed. Please try again.")
                work()
            }
            runOnUiThread {
                if (!isDestroyed) {
                    val wasAttached = status.isAttachedToWindow
                    val switched = openCurrentStore()
                    if (wasAttached) complete(result)
                    else if (switched) resumeLocalSpace()
                }
            }
        }
    }

    private fun openCurrentStore(): Boolean {
        val active = LocalSpace.current(this)
        if (active == store.space) return false
        voice.cancelPendingPermission()
        voice.cancelListening()
        voice.cancelRecording()
        voice.stopPlayback()
        LifeNotifications(this, store.space).suspendRoutineReminders()
        store.close()
        store = LifeStore(this, active)
        LifeNotifications(this, active).rescheduleReminders()
        familyUnlocked = false
        lastQuestion = ""
        lastAnswer = null
        lastAnswerLanguage = null
        recentMemory = null
        tutorial = null
        return true
    }

    fun navigate(screen: Screen, id: String? = null, speakGuideStep: Boolean = false) {
        if (openCurrentStore()) {
            resumeLocalSpace()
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
        updateSystemBack()
        renderShell()
        when (current) {
            Screen.HOME -> renderHome()
            Screen.REMEMBER -> renderRemember()
            Screen.QUICK_MEMORY -> renderQuickMemory()
            Screen.LOCAL_MEMORY -> {
                val memory = id?.let { key -> store.memories().singleOrNull { it.id == key && it.recordedByYou } }
                if (id != null && memory == null) navigate(Screen.REMEMBER) else renderMemoryEditor(memory, Screen.REMEMBER)
            }
            Screen.DAY -> renderDay(id)
            Screen.LOCAL_ACTIVITY -> renderActivityLog(Screen.DAY)
            Screen.GUIDE_LIST -> renderGuideList()
            Screen.GUIDE_DETAIL -> renderGuideDetail(id, speakGuideStep)
            Screen.LOCAL_ROUTINE -> renderPersonalRoutine(id)
            Screen.QUESTIONS -> renderQuestions()
            Screen.FAMILY -> renderFamily()
            Screen.FAMILY_LOCK -> renderFamilyLock()
            Screen.FAMILY_MEMORY -> renderFamilyMemories()
            Screen.FAMILY_EVENTS -> renderActivityLog(Screen.FAMILY_EVENTS)
            Screen.FAMILY_GUIDES -> renderFamilyGuides()
            Screen.FAMILY_INBOX -> renderFamilyInbox()
            Screen.CONNECTED -> renderConnectedSharing()
            Screen.SHARED_LUNCH -> renderSharedQuestions()
            Screen.WELCOME -> renderWelcome()
            Screen.LANGUAGE -> renderSetupLanguage()
            Screen.LOCAL_PROFILE -> renderLocalProfile()
            Screen.SIGN_IN -> renderSignIn(fromWelcome = id == "welcome", fromInvitation = id == FAMILY_INVITE_SIGN_IN)
            Screen.SIGN_UP -> renderSignUp(fromWelcome = id == "welcome", fromInvitation = id == FAMILY_INVITE_SIGN_IN)
            Screen.PROFILE -> renderProfile()
            Screen.SETTINGS -> renderSettings()
            Screen.ABOUT -> renderAbout()
            Screen.HOUSEHOLD -> renderHouseholdSetup(CloudRole.entries.firstOrNull { it.name == id })
            Screen.TUTORIAL -> tutorial?.let(::renderTutorial)
            Screen.PLANS_PREVIEW -> renderPlansPreview()
        }
        content.gap(12)
    }

    private fun renderShell() {
        var navigation: View? = null
        val paper = PaperTexture(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = paper
            if (Build.VERSION.SDK_INT >= 30) {
                setOnApplyWindowInsetsListener { view, insets ->
                    val padding = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                    view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
                    val typing = insets.isVisible(WindowInsets.Type.ime())
                    val systemNav = insets.getInsets(WindowInsets.Type.navigationBars())
                    if (typing) paper.setNavigationEdges(0, 0, 0)
                    else paper.setNavigationEdges(systemNav.left, systemNav.right, systemNav.bottom)
                    navigation?.visibility = if (typing) View.GONE else View.VISIBLE
                    insets
                }
            }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isBaselineAligned = false
            setPadding(0, dp(3), 0, dp(3))
        }
        val brand = TextView(this).apply {
            text = "LifeAnchor"
            textSize = 18f
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setTextColor(Palette.ink)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            minHeight = dp(48)
            setPadding(0, dp(3), dp(8), dp(3))
        }
        val config = resources.configuration
        val compact = config.screenWidthDp < 350 || config.fontScale > 1.35f
        val showHome = current.isFamily || (current.isAccountEntry && currentId != "welcome" &&
            (store.setupStage == SetupStage.COMPLETE || cloud.localAccountSpace != null))
        val hasHeaderAction = showHome || (!current.isEntry && current != Screen.PROFILE)
        header.addView(brand, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (hasHeaderAction) {
            val switch = Button(this).apply {
                text = if (showHome) "Home" else "Profile"
                textSize = 16f
                isAllCaps = false
                setTextColor(Palette.ink)
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                minHeight = dp(48)
                minWidth = dp(48)
                gravity = Gravity.CENTER
                if (!compact) {
                    val icon = if (showHome) NavigationIcon(Screen.HOME) else getDrawable(R.drawable.ic_profile)
                    setCompoundDrawablesRelative(icon?.apply { setBounds(0, 0, dp(21), dp(21)) }, null, null, null)
                    compoundDrawablePadding = dp(7)
                }
                val horizontalPadding = dp(12)
                setPadding(horizontalPadding, dp(6), horizontalPadding, dp(6))
                background = controlBackground(Palette.paper, border = 0)
                stateListAnimator = null
                setOnClickListener { navigate(if (showHome) Screen.HOME else Screen.PROFILE) }
            }
            header.addView(switch, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        val gutter = dp(if (config.screenWidthDp < 350) 16 else 20)
        val guided = current.isSetup || current == Screen.TUTORIAL
        val width = if (guided) SETUP_WIDTH_DP else SCREEN_WIDTH_DP
        root.addView(contentColumn(header, width).apply {
            setBackgroundColor(Palette.paper)
            setPadding(gutter, 0, gutter, 0)
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(View(this).apply { setBackgroundColor(Palette.quiet) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(1)))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(18), 0, dp(18))
        }
        scroll.addView(contentColumn(content, width, balance = guided).apply {
            setPadding(gutter, 0, gutter, 0)
        }, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        if (!current.isFamily && !current.isEntry) navigation = addNavigation(root)
        setContentView(root)
        root.requestApplyInsets()
        if (Build.VERSION.SDK_INT >= 30) {
            root.post {
                if (root.isAttachedToWindow) {
                    val lightStatus = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    val mask = lightStatus or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    window.insetsController?.setSystemBarsAppearance(lightStatus, mask)
                }
            }
        }
    }

    private fun addNavigation(root: LinearLayout): View {
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palette.paper)
        }
        nav.addView(View(this).apply { setBackgroundColor(Palette.ink) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(2)))
        val config = resources.configuration
        val largeLabels = config.fontScale > 1.3f
        val columns = if (largeLabels && config.screenWidthDp < 430) 2 else 4
        val active = when (current) {
            Screen.GUIDE_DETAIL, Screen.LOCAL_ROUTINE -> Screen.GUIDE_LIST
            Screen.LOCAL_MEMORY, Screen.QUICK_MEMORY -> Screen.REMEMBER
            Screen.LOCAL_ACTIVITY -> Screen.DAY
            else -> current
        }
        val destinations = listOf(Screen.HOME to "Home", Screen.REMEMBER to "Remember", Screen.DAY to "My day", Screen.GUIDE_LIST to "Guide")
        for (targets in destinations.chunked(columns)) {
            val row = LinearLayout(this).apply {
                isBaselineAligned = false
                setPadding(dp(8), dp(2), dp(8), dp(2))
            }
            for ((target, label) in targets) {
                val button = Button(this).apply {
                    text = label
                    textSize = 13f
                    isAllCaps = false
                    isSelected = target == active
                    setTextColor(Palette.ink)
                    setTypeface(Typeface.DEFAULT, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                    minWidth = 0
                    minimumWidth = 0
                    minHeight = dp(if (largeLabels) 48 else 62)
                    setSingleLine(false)
                    setPadding(dp(2), dp(5), dp(2), dp(5))
                    stateListAnimator = null
                    background = controlBackground(if (isSelected) Palette.mint else Palette.paper,
                        border = if (isSelected) 2 else 0)
                    if (!largeLabels) {
                        val icon = NavigationIcon(target).apply { setBounds(0, 0, dp(24), dp(24)) }
                        setCompoundDrawables(null, icon, null, null)
                        compoundDrawablePadding = dp(4)
                    }
                    setOnClickListener { navigate(target) }
                }
                row.addView(button, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
            nav.addView(contentColumn(row), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        root.addView(nav)
        return nav
    }

    private fun updateSystemBack() {
        if (Build.VERSION.SDK_INT < 33) return
        if (current == Screen.HOME || current == Screen.WELCOME) {
            removeBackCallback?.invoke()
            removeBackCallback = null
        } else if (removeBackCallback == null) {
            val callback = OnBackInvokedCallback(::navigateBack)
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            removeBackCallback = { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback) }
        }
    }

    // Android 13+ uses the platform dispatcher. Older versions still dispatch to Activity.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Legacy Android system back callback.")
    override fun onBackPressed() {
        if (current == Screen.HOME || current == Screen.WELCOME) super.onBackPressed() else navigateBack()
    }

    internal fun navigateBack() {
        when (current) {
            Screen.HOME, Screen.WELCOME -> Unit
            Screen.LANGUAGE -> {
                store.setupStage = SetupStage.WELCOME
                resumeLocalSpace()
            }
            Screen.LOCAL_PROFILE -> {
                store.setupStage = SetupStage.TUTORIAL
                resumeLocalSpace()
            }
            Screen.SIGN_IN -> if (currentId == "welcome") openWelcomeSetup() else navigate(Screen.CONNECTED)
            Screen.SIGN_UP -> if (currentId == "welcome") openWelcomeSetup()
                else navigate(Screen.SIGN_IN, currentId)
            Screen.TUTORIAL -> moveTutorial((tutorial?.step ?: -1) - 1)
            Screen.LOCAL_MEMORY, Screen.QUICK_MEMORY -> navigate(Screen.REMEMBER)
            Screen.LOCAL_ACTIVITY -> navigate(Screen.DAY)
            Screen.SETTINGS, Screen.ABOUT, Screen.CONNECTED, Screen.PLANS_PREVIEW -> navigate(Screen.PROFILE)
            Screen.GUIDE_DETAIL, Screen.LOCAL_ROUTINE -> navigate(Screen.GUIDE_LIST)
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
        removeBackCallback?.invoke()
        removeBackCallback = null
        activePanel?.dismiss()
        voice.close()
        store.close()
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        visible = true
        if (openCurrentStore()) resumeLocalSpace()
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
    if (error is CloudProblem) error.message.orEmpty() else "Couldn’t reach LifeAnchor online. Check your connection and try again."

fun timestamp(milliseconds: Long): String = java.time.Instant.ofEpochMilli(milliseconds)
    .atZone(MainActivity.HOUSEHOLD_ZONE)
    .format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a 'IST'", Locale.ENGLISH))
