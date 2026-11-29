package com.lifeanchor.app

import android.graphics.Rect
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun MainActivity.words(english: String, hindi: String): String =
    if (store.language == Language.HINDI) hindi else english

private fun MainActivity.recordedTime(at: Long): String = regionalTimestamp(at)

private fun MainActivity.answerSection() = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
    )
}

private fun MainActivity.resolveQuestion(
    text: String, questions: List<Question> = store.questions(), language: Language = store.language,
    at: ZonedDateTime = ZonedDateTime.now(localZone),
    connectedReply: Boolean = false,
): Answer {
    val memories = store.memories()
    val reference = recentMemory?.takeIf { android.os.SystemClock.elapsedRealtime() - it.second < 180_000L }
        ?.let { (id, _) -> memories.singleOrNull { it.id == id && !it.locationOutdated && (it.expires == null || it.expires >= at.toLocalDate().toString()) } }
    val routines = store.routines()
    return answerQuestion(text, language, at.toLocalDate(), at.toLocalTime(), memories, localEvents(), routines, questions,
        recentMemory = reference, activeRoutines = routines.filter {
            val progress = store.progress(it.id)
            (progress.paused || progress.index > 0) && progress.index < it.steps.size
        }.map { it.id }.toSet(), use24Hour = use24Hour,
        connectedReplyTime = at.withZoneSameInstant(MainActivity.HOUSEHOLD_ZONE).toLocalTime().takeIf { connectedReply },
        reminders = LifeNotifications(this).agendaReminders(routines, at))
}

private fun connectedPending(language: Language): Answer =
    Answer(if (language == Language.HINDI) "आपका सवाल जवाब का इंतज़ार कर रहा है।" else "Your question is waiting for a reply.")

private fun LinearLayout.recordNote(label: String, detail: String) {
    val note = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = context.surface(Palette.mint, thickness = 1)
        setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(8))
        eyebrow(label)
        copy(detail)
    }
    addView(note, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        topMargin = context.dp(12)
    })
}

private fun LinearLayout.exampleQuestionActions(day: String, glasses: String, ask: (String) -> Unit) {
    val configuration = resources.configuration
    val sideBySide = configuration.screenWidthDp >= 390 && configuration.fontScale <= 1.25f
    val group = LinearLayout(context).apply {
        orientation = if (sideBySide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
    }
    addView(group, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    listOf(day to Tone.LAVENDER, glasses to Tone.BLUE).forEachIndexed { index, (question, tone) ->
        val tile = group.action(question, tone) { ask(question) }
        tile.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        tile.minimumHeight = context.dp(60)
        tile.setSingleLine(false)
        if (sideBySide) {
            tile.layoutParams = (tile.layoutParams as LinearLayout.LayoutParams).apply {
                width = 0
                height = LinearLayout.LayoutParams.MATCH_PARENT
                weight = 1f
                if (index == 1) marginStart = context.dp(10)
            }
        }
    }
}

private fun MainActivity.homeQuestionControls(
    host: LinearLayout,
    submit: (String, Language) -> Unit,
): TextView {
    val askLabel = words("Ask aloud", "बोलकर पूछें")
    val cancelLabel = words("Cancel listening", "सुनना रद्द करें")
    val meter = MicLevelMeter(this)
    lateinit var mic: Button
    lateinit var feedback: TextView
    lateinit var panel: LinearLayout
    lateinit var phaseLabel: TextView
    lateinit var hint: TextView
    lateinit var interim: TextView
    lateinit var finish: Button

    fun showPhase(phase: VoiceInputPhase?) {
        val (title, instruction) = when (phase) {
            null -> {
                panel.visibility = View.GONE
                mic.text = askLabel
                return
            }
            VoiceInputPhase.PREPARING -> words("Getting ready", "तैयार हो रहा है") to
                words("Wait for “Listening” before you speak.", "बोलने से पहले “सुन रहा है” का इंतज़ार करें।")
            VoiceInputPhase.LISTENING -> words("Listening…", "सुन रहा है…") to
                words("Say your question, then pause when you’re done.", "अपना सवाल बोलें, फिर रुक जाएँ।")
            VoiceInputPhase.PROCESSING -> words("Checking your words…", "आपके शब्द समझ रहा है…") to ""
        }
        if (phase == VoiceInputPhase.PREPARING) interim.text = ""
        finish.isEnabled = phase == VoiceInputPhase.LISTENING
        mic.text = cancelLabel
        feedback.text = ""
        hint.text = instruction
        hint.visibility = if (instruction.isEmpty()) View.GONE else View.VISIBLE
        panel.visibility = View.VISIBLE
        phaseLabel.text = title
    }

    fun startListening() {
        voice.listen(
            store.language, store.speechMode,
            status = { message ->
                if (!host.isAttachedToWindow) voice.cancelListening()
                else if (panel.visibility != View.VISIBLE) feedback.text = message
            },
            onLevel = meter::showLevel,
            onPhase = { phase -> if (host.isAttachedToWindow) showPhase(phase) },
            onPartial = { if (host.isAttachedToWindow) interim.text = it },
            onUncertain = { spoken, language ->
                if (host.isAttachedToWindow) {
                    openTypedQuestion(spoken) { submit(it, speechLanguage(null, it, language)) }
                }
            },
            onNoSpeech = {
                if (host.isAttachedToWindow) {
                    feedback.text = ""
                    openPanel(
                        words("I didn’t catch your question.", "मुझे आपका सवाल सुनाई नहीं दिया।"),
                        onCancel = { mic.requestFocus() },
                    ) { dialog ->
                        copy(words("Wait for “Listening”, then speak and pause.", "“सुन रहा है” का इंतज़ार करें, फिर बोलकर रुक जाएँ।"))
                        action(words("Try again", "फिर से कोशिश करें"), Tone.PRIMARY) {
                            dialog.dismiss()
                            mic.requestFocus()
                            startListening()
                        }
                        action(words("Type instead", "लिखकर पूछें"), Tone.KEYBOARD) {
                            dialog.dismiss()
                            openTypedQuestion { submit(it, store.language) }
                        }
                        action(words("Not now", "अभी नहीं"), Tone.TEXT) { dialog.cancel() }
                    }
                }
            },
        ) { spoken, language ->
            if (host.isAttachedToWindow) submit(spoken, language)
        }
    }
    val speechAvailable = voice.canRecognize
    mic = host.action(askLabel, Tone.MIC) {
        if (panel.visibility == View.VISIBLE) {
            voice.cancelPendingPermission()
            voice.cancelListening()
        } else startListening()
    }.apply { visibility = if (speechAvailable) View.VISIBLE else View.GONE }
    host.action(words("Type instead", "लिखकर पूछें"), if (speechAvailable) Tone.KEYBOARD else Tone.PRIMARY) {
        voice.cancelPendingPermission()
        voice.cancelListening()
        feedback.text = ""
        openTypedQuestion { submit(it, store.language) }
    }
    if (!speechAvailable) host.status(words("Listening is unavailable on this phone.",
        "इस फ़ोन पर सुनने की सुविधा उपलब्ध नहीं है।"))
    panel = host.card {
        phaseLabel = heading("").apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        hint = status().apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE }
        interim = copy("").apply {
            minLines = 2
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
        }
        finish = action(words("Finish listening", "सुनना पूरा करें")) { voice.stopListening() }
        addView(meter, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(32)))
    }.apply { visibility = View.GONE }
    feedback = host.status()
    return feedback
}

fun MainActivity.renderHome() {
    val host = content

    val touchExploration = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    val speakAutomatically = store.autoSpeak && !touchExploration
    val resultArea = answerSection().apply {
        accessibilityLiveRegion = if (speakAutomatically) View.ACCESSIBILITY_LIVE_REGION_NONE else View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    lateinit var micStatus: TextView
    lateinit var refreshReceipt: () -> Unit
    var requestedAtDay = today()
    var askSequence = 0
    var sharedPending = false
    var connectedKey: String? = null

    fun present(response: Answer, language: Language) {
        lastAnswer = response
        lastAnswerLanguage = language
        micStatus.text = ""
        if (response.routineId != null) {
            navigate(Screen.GUIDE_DETAIL, response.routineId, speakGuideStep = speakAutomatically)
            return
        }
        refreshReceipt()
        resultArea.post {
            resultArea.requestRectangleOnScreen(Rect(0, 0, resultArea.width, minOf(resultArea.height, dp(140))))
        }
        val accessibility = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        if (speakAutomatically && !accessibility.isTouchExplorationEnabled) speak(spokenAnswer(response), micStatus, language)
    }

    fun submitQuestion(voiceOrText: String, language: Language = store.language) {
        val question = voiceOrText.trim()
        if (question.isEmpty()) {
            micStatus.text = words("Enter a question to continue.", "आगे बढ़ने के लिए एक सवाल लिखें।")
            return
        }
        if (question.length > 300) {
            micStatus.text = words("Try a shorter question.", "एक छोटा सवाल पूछें।")
            return
        }
        voice.cancelListening()
        lastQuestion = question
        val sequence = ++askSequence
        val submittedAt = ZonedDateTime.now(localZone)
        val day = submittedAt.toLocalDate()
        requestedAtDay = day
        sharedPending = false
        connectedKey = null
        val role = cloud.role
        val proposal = proposeMemory(question)
        val editRequested = Regex("(?i)^(?:i (?:kept|left|put|moved) my |my .+ (?:is|are) now )").containsMatchIn(question)
        if (editRequested && proposal.category == Category.OBJECT && store.profileRole == ProfileRole.PERSONAL && cloud.role != CloudRole.PRIYA) {
            val matches = memoryCandidates(AssistanceIntent.Memory(normalized(proposal.name).objectName(), Category.OBJECT),
                store.memories()).filter { it.recordedByYou }
            if (matches.size == 1) {
                renderLocationUpdate(matches.single(), proposal.detail, Screen.HOME)
                return
            }
        }
        val local = resolveQuestion(question, language = language, at = submittedAt)
        recentMemory = local.memoryId?.let { it to android.os.SystemClock.elapsedRealtime() }
        val key = local.shareKey
        if (key == null) {
            present(local, language)
        } else if (cloud.reconnectRequired) {
            present(local.copy(shareKey = null), language)
            micStatus.text = words("Log in from Family sharing to check online replies.", "ऑनलाइन जवाब देखने के लिए परिवार साझा करने में लॉग इन करें।")
        } else if (role != CloudRole.ASHA) {
            present(local, language)
        } else if (day != java.time.LocalDate.now(MainActivity.HOUSEHOLD_ZONE)) {
            present(local.copy(shareKey = null), language)
            micStatus.text = "Connected family questions use the current date in India."
        } else {
            connectedKey = key
            lastAnswer = local.copy(shareKey = null)
            lastAnswerLanguage = language
            refreshReceipt()
            voice.stopPlayback()
            micStatus.text = words("Checking shared replies…", "साझा जवाब देख रहे हैं…")
            cloudWork(micStatus, { cloud.questions(day, key) }) { result ->
                if (sequence != askSequence) return@cloudWork
                result.onSuccess { shared ->
                    val receivedAt = ZonedDateTime.now(localZone)
                    if (day != receivedAt.toLocalDate() || day != java.time.LocalDate.now(MainActivity.HOUSEHOLD_ZONE)) {
                        connectedKey = null
                        lastAnswer = null
                        refreshReceipt()
                        micStatus.text = words("A new day started. Ask your question again.", "नया दिन शुरू हुआ है। अपना सवाल फिर पूछें।")
                    } else {
                        sharedPending = shared.any { it.replyAt == null }
                        val answer = resolveQuestion(question, shared, language, at = receivedAt, connectedReply = true)
                        present(if (sharedPending) connectedPending(language) else answer, language)
                    }
                }.onFailure {
                    connectedKey = null
                    present(local.copy(shareKey = null), language)
                    micStatus.text = cloudFeedback(it)
                }
            }
        }
    }

    host.card {
        eyebrow(displayName)
        gap(4)
        illustratedHeading(words("Ask a question", "एक सवाल पूछें"), R.drawable.illustration_voice)
        micStatus = homeQuestionControls(this, ::submitQuestion)
        gap(6)
        status(words("Ask about a memory, your day, or a routine.", "किसी याद, आज की गतिविधि या दिनचर्या के बारे में पूछें।"))
    }
    host.addView(resultArea)

    refreshReceipt = {
        resultArea.removeAllViews()
        val answer = lastAnswer
        val language = lastAnswerLanguage ?: store.language
        if (answer != null && answer.routineId == null) {
            val awaiting = answer.source == null && answer.shareKey == null && (sharedPending || store.questions().any {
                it.day == today().toString() && it.replyAt == null && normalized(it.text) == normalized(lastQuestion)
            })
            resultArea.card {
                val connected = answer.shareKey != null && answer.shareKey == connectedKey && cloud.role == CloudRole.ASHA
                eyebrow(when {
                    answer.source?.kind == SourceKind.TRUSTED_REPLY ->
                        words("Trusted person’s reply", "भरोसे के व्यक्ति का जवाब")
                    answer.source != null -> words("From your records", "आपके रिकॉर्ड से")
                    answer.shareKey != null -> words("No clear record", "कोई स्पष्ट रिकॉर्ड नहीं")
                    sharedPending -> words("Question shared", "सवाल साझा किया")
                    awaiting -> words("Question shared", "सवाल साझा किया")
                    else -> words("LifeAnchor’s answer", "लाइफ एंकर का जवाब")
                })
                heading(answer.message)
                answer.memoryChoices.forEach { candidate ->
                    action(candidate.name) {
                        val current = store.memories().singleOrNull { it == candidate && (it.expires == null || it.expires >= today().toString()) }
                        if (current != null) {
                            recentMemory = current.id to android.os.SystemClock.elapsedRealtime()
                            present(memoryAnswer(current, current.category == Category.OBJECT, language), language)
                        }
                    }
                }
                answer.memoryId?.let { id ->
                    val record = store.memories().singleOrNull { it.id == id && it.category == Category.OBJECT && it.recordedByYou }
                    if (record != null && store.profileRole == ProfileRole.PERSONAL && cloud.role != CloudRole.PRIYA) {
                        action("Update location") { renderLocationUpdate(record, "", Screen.HOME) }
                    }
                }
                answer.agendaDay?.let { day ->
                    action(words("Open My day", "मेरा दिन खोलें")) { navigate(Screen.DAY, day.toString()) }
                }
                val source = answer.source
                if (source != null) {
                    val attribution = if (source.kind == SourceKind.PERSONAL_MEMORY) words("Recorded by you", "आपने दर्ज किया")
                        else words("Reported by ${source.name}", "${source.name} ने दर्ज किया")
                    recordNote(attribution, recordedTime(source.at))
                }
                answer.shareKey?.let { key ->
                    gap(6)
                    copy(if (connected) words(
                        "Your trusted person will receive this question.",
                        "यह सवाल आपके भरोसे के व्यक्ति को भेजा जाएगा।",
                    ) else words("Shares this question in the family space on this phone.", "यह सवाल इसी फ़ोन के परिवार अनुभाग में साझा होगा।"))
                    copy(if (connected && key == LUNCH_KEY) {
                        words("Did I have lunch today?", "क्या मैंने आज दोपहर का खाना खाया?")
                    } else lastQuestion)
                    lateinit var share: android.widget.Button
                    lateinit var decline: android.widget.Button
                    val shareLabel = words("Share question", "सवाल साझा करें")
                    share = action(shareLabel) {
                        if (requestedAtDay != today() || connected && requestedAtDay != java.time.LocalDate.now(MainActivity.HOUSEHOLD_ZONE)) {
                            micStatus.text = words("A new day started. Ask your question again.", "नया दिन शुरू हुआ है। अपना सवाल फिर पूछें।")
                            return@action
                        }
                        if (connected) {
                            val sequence = askSequence
                            val day = requestedAtDay
                            val question = lastQuestion
                            share.isEnabled = false
                            decline.isEnabled = false
                            micStatus.text = words("Sharing your question…", "सवाल साझा कर रहे हैं…")
                            cloudWork(micStatus, { cloud.share(key, question, day, language) }) { result ->
                                if (sequence != askSequence) return@cloudWork
                                share.isEnabled = true
                                decline.isEnabled = true
                                result.onSuccess { existing ->
                                    sharedPending = existing?.replyAt == null
                                    val confirmed = existing?.takeUnless { sharedPending }
                                        ?.let { resolveQuestion(lastQuestion, listOf(it), language) }
                                    present(confirmed ?: connectedPending(language), language)
                                }.onFailure { micStatus.text = cloudFeedback(it) }
                            }
                        } else {
                            val saved = runCatching { store.ask(key, lastQuestion, today()) }.getOrElse {
                                showError(words("Couldn’t share the question.", "सवाल साझा नहीं हो सका।"))
                                return@action
                            }
                            present(resolveQuestion(saved.text, language = language), language)
                        }
                    }
                    decline = action(words("Keep this private", "इसे निजी रखें")) {
                        lastAnswer = Answer(words("Your question wasn’t shared.", "आपका सवाल साझा नहीं किया गया।"))
                        lastAnswerLanguage = store.language
                        refreshReceipt()
                    }
                }
                listenControl(words("Listen", "सुनें"), micStatus) { spokenAnswer(answer) }
            }
        }
    }

    if (lastQuestion.isNotBlank() && lastAnswer != null) {
        val privateResponse = lastAnswer?.message in setOf("Your question wasn’t shared.", "आपका सवाल साझा नहीं किया गया।")
        if (!privateResponse) {
            val local = resolveQuestion(lastQuestion, language = lastAnswerLanguage ?: store.language)
            val online = local.shareKey != null && (cloud.role == CloudRole.ASHA || cloud.reconnectRequired)
            lastAnswer = if (online) local.copy(shareKey = null) else local
        }
        refreshReceipt()
    }

    host.gap(16)
    host.eyebrow(words("Try a question", "एक सवाल आज़माएँ"))
    val day = words("What’s on today?", "आज क्या है?")
    val glasses = words("Where are my glasses?", "मेरा चश्मा कहाँ है?")
    host.exampleQuestionActions(day, glasses) { submitQuestion(it) }

    host.gap(14)
    if (cloud.role != null) {
        host.action(words("Shared questions", "साझा सवाल")) { navigate(Screen.SHARED_LUNCH) }
    } else {
        host.action(words("Questions shared on this phone", "इस फ़ोन पर साझा किए गए सवाल")) { navigate(Screen.QUESTIONS) }
        if (store.profileRole == ProfileRole.HELPER) {
            host.action("Add records on this phone") { navigate(Screen.FAMILY) }
            host.action("Set up Family sharing", Tone.TEXT) { navigate(Screen.CONNECTED) }
        }
    }
    host.action(words("How to use LifeAnchor", "लाइफ एंकर कैसे इस्तेमाल करें"), Tone.TEXT) {
        startTutorial(Screen.HOME)
    }
}

private fun MainActivity.openTypedQuestion(transcript: String = "", onAsk: (String) -> Unit) {
    val reviewing = transcript.isNotBlank()
    val title = if (reviewing) words("Check what I heard", "मैंने जो सुना उसे जाँचें")
        else words("Type your question", "अपना सवाल लिखें")
    val typeImmediately = !reviewing && getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled != true
    openPanel(title, animateEntry = true, showKeyboard = typeImmediately) { dialog ->
        if (reviewing) copy(words("Edit the words if needed, then tap Ask.", "ज़रूरत हो तो शब्द ठीक करें, फिर पूछें दबाएँ।"))
        val input = field(
            words("Your question", "आपका सवाल"),
            words("What’s on today?", "आज क्या है?"),
            initial = transcript.take(300),
            lines = 2,
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
        ).apply {
            maxLines = 4
            minHeight = dp(78)
            imeOptions = EditorInfo.IME_ACTION_GO
            filters = arrayOf(InputFilter.LengthFilter(300))
        }
        val feedback = status()
        val keyboard = getSystemService(InputMethodManager::class.java)
        fun submit() {
            val question = input.text.toString().trim()
            if (question.isEmpty()) {
                feedback.text = words("Enter a question.", "एक सवाल लिखें।")
                input.requestFocus()
                return
            }
            keyboard?.hideSoftInputFromWindow(input.windowToken, 0)
            dialog.dismiss()
            onAsk(question)
        }
        action(words("Ask", "पूछें"), Tone.PRIMARY, ::submit)
        action(words("Cancel", "रद्द करें"), Tone.TEXT) { dialog.cancel() }
        input.setOnEditorActionListener { _, action, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.isShiftPressed == false
            if (action != EditorInfo.IME_ACTION_GO && !enter) return@setOnEditorActionListener false
            if (event?.action != KeyEvent.ACTION_DOWN) submit()
            true
        }
        if (typeImmediately) input.requestFocus()
    }
}

fun MainActivity.renderRemember() {
    val host = content
    host.eyebrow(displayName)
    host.heading(words("Remember", "यादें"))
    host.copy(words("Find saved details about people, places, and things.", "लोगों, जगहों और चीज़ों की सहेजी गई जानकारी देखें।"))
    val canAddPersonalMemory = store.profileRole == ProfileRole.PERSONAL && cloud.role != CloudRole.PRIYA
    if (canAddPersonalMemory) {
        host.action("Quick memory", Tone.PRIMARY) { renderQuickMemory() }
        host.action(words("Add a memory", "याद जोड़ें"), Tone.TEXT) { navigate(Screen.LOCAL_MEMORY) }
    }
    val memories = store.memories()
    if (memories.isEmpty()) {
        host.gap()
        host.card {
            illustration(R.drawable.illustration_notes, 66)
            copy(words("No memories have been saved yet.", "अभी कोई याद सहेजी नहीं गई है।"))
            if (!canAddPersonalMemory) action(words("Open Family space", "परिवार अनुभाग खोलें"), Tone.TEXT) {
                navigate(Screen.FAMILY)
            }
        }
        return
    }
    val date = today().toString()
    val search = host.field(words("Find a memory", "याद ढूँढें"), words("Search by name", "नाम से खोजें"))
    val playbackStatus = host.status()
    val matches = host.status()
    val results = answerSection().apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE }
    host.addView(results)
    val categories = listOf(
        Category.OBJECT to words("Things", "चीज़ें"),
        Category.PERSON to words("People", "लोग"),
        Category.PLACE to words("Places", "जगहें"),
    )
    val groups = memories.groupBy { it.category to normalized(it.name) }
    fun showResults(queryText: String) {
        val query = normalized(queryText)
        val matching = groups.filterValues { group ->
            query.isEmpty() || group.any { memory ->
                normalized(memory.name).contains(query) || memory.aliases.any { normalized(it).contains(query) }
            }
        }
        results.removeAllViews()
        matches.text = if (matching.isEmpty()) words("No memories match that search.", "इस खोज से कोई याद नहीं मिली।") else ""
        matches.visibility = if (matching.isEmpty()) View.VISIBLE else View.GONE
        for ((category, label) in categories) {
            val records = matching.filterKeys { it.first == category }
            if (records.isEmpty()) continue
            results.gap()
            results.eyebrow(label)
            for (group in records.values) {
                val current = group.filter { !it.locationOutdated && (it.expires == null || it.expires >= date) }
                val latest = (current.ifEmpty { group }).maxBy { it.recordedAt }
                val conflicting = current.map { normalized(it.detail) }.distinct().size > 1
                results.card {
                    eyebrow(latest.name)
                    when {
                        current.isEmpty() && group.any { it.locationOutdated } -> {
                            copy("The location was marked outdated.")
                            if (canAddPersonalMemory && latest.recordedByYou) {
                                action("Update location") { renderLocationUpdate(latest, "", Screen.REMEMBER) }
                            }
                        }
                        current.isEmpty() -> copy(words("This record has expired.", "यह रिकॉर्ड पुराना हो गया है।"))
                        conflicting -> copy(words("There are conflicting records. You can ask for clarification.", "इस बारे में अलग-अलग जानकारी दर्ज है। पुष्टि के लिए पूछें।"))
                        else -> {
                            if (latest.hasLocation()) eyebrow("Last recorded location")
                            copy(latest.detail)
                            eyebrow(if (latest.recordedByYou) words("Recorded by you", "आपने दर्ज किया")
                                else words("Reported by ${latest.author}", "${latest.author} ने दर्ज किया"))
                            copy(recordedTime(latest.recordedAt))
                            listenControl(words("Listen", "सुनें"), playbackStatus) {
                                spokenAnswer(Answer(latest.detail, Source(latest.author, latest.recordedAt)))
                            }
                            if (canAddPersonalMemory && latest.category == Category.OBJECT && latest.recordedByYou) {
                                action("Update location") { renderLocationUpdate(latest, "", Screen.REMEMBER) }
                            }
                        }
                    }
                }
            }
        }
    }
    search.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = showResults(text?.toString() ?: "")
        override fun afterTextChanged(text: Editable?) = Unit
    })
    showResults("")
}

fun MainActivity.renderDay(selection: String? = null) {
    val host = content
    val openedAt = ZonedDateTime.now(localZone)
    val current = openedAt.toLocalDate()
    val date = selection?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: current
    val isToday = date == current
    val dayKey = date.toString()
    host.eyebrow(displayName)
    host.heading(words("My day", "मेरा दिन"))
    host.card {
        eyebrow(if (isToday) words("Today", "आज") else words("Selected date", "चुनी हुई तारीख"))
        heading(date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag(store.language.tag))))
        action(words("Choose a date", "तारीख चुनें"), Tone.BLUE) {
            chooseDate(date, store.language) { navigate(Screen.DAY, it.toString()) }
        }
        if (!isToday) action(words("Back to today", "आज पर लौटें"), Tone.TEXT) { navigate(Screen.DAY) }
    }
    val time = openedAt.toLocalTime()
    val all = localEvents().filter { eventError(it, current, time) == null }.sortedWith(compareBy({ it.day }, { it.time }))
    val events = all.filter { it.day == dayKey }
    val futureAppointments = all.filter { it.type == EventType.APPOINTMENT && it.day > dayKey }.take(10)
    host.gap()
    host.eyebrow(words("Daily record", "दिन का रिकॉर्ड"))
    val summary = dayOverview(date, current, time, all, store.language, use24Hour,
        LifeNotifications(this).agendaReminders(store.routines(), openedAt))
    host.listenControl(words("Listen to this day", "इस दिन की जानकारी सुनें"), host.status()) { summary.message }
    if (events.isEmpty()) {
        host.card {
            illustration(R.drawable.illustration_calendar, 66)
            copy(if (isToday) words("Nothing has been logged for today yet.", "आज के लिए अभी कुछ दर्ज नहीं है।")
                else words("Nothing has been logged for this date.", "इस तारीख के लिए कुछ दर्ज नहीं है।"))
            if (isToday) action(words("Ask about today", "आज के बारे में पूछें"), Tone.TEXT) { navigate(Screen.HOME) }
        }
    } else {
        val conflictingMeals = events.filter { it.type in setOf(EventType.BREAKFAST, EventType.LUNCH, EventType.DINNER) }
            .groupBy { it.type }.filterValues { list -> list.map { it.time }.distinct().size > 1 }.keys
        for (event in events) renderDayEvent(event, event.type in conflictingMeals)
    }

    if (isToday && futureAppointments.isNotEmpty()) {
        host.gap()
        host.eyebrow(words("Coming up", "आने वाली मुलाकातें"))
        futureAppointments.forEach { renderDayEvent(it, false) }
    }
}

private fun MainActivity.renderDayEvent(event: DayEvent, conflicting: Boolean) {
    content.card {
        eyebrow(when {
            conflicting -> words("Different times reported", "अलग-अलग समय दर्ज हैं")
            event.type == EventType.APPOINTMENT -> words("Scheduled appointment", "तय मुलाकात")
            else -> words("Activity logged", "गतिविधि दर्ज")
        })
        copy(event.title)
        val localTime = displayTime(event.time)
        val date = displayDate(LocalDate.parse(event.day))
        copy("$date · $localTime")
        eyebrow(words("Reported by ${event.author}", "${event.author} ने दर्ज किया"))
        copy(recordedTime(event.recordedAt))
    }
}

fun MainActivity.renderQuestions() {
    val host = content
    host.eyebrow(displayName)
    host.heading(words("Questions shared on this phone", "इस फ़ोन पर साझा किए गए सवाल"))
    host.copy(words("Only questions you chose to share appear here.", "यहाँ केवल वही सवाल दिखते हैं जिन्हें आपने साझा किया।"))
    val questions = store.questions().sortedByDescending { it.askedAt }
    val playbackStatus = host.status()
    host.gap()
    if (questions.isEmpty()) {
        host.card {
            illustration(R.drawable.illustration_trusted, 62)
            copy(words("You haven’t shared a question yet.", "आपने अभी तक कोई सवाल साझा नहीं किया है।"))
            action(words("Go to Ask aloud", "बोलकर पूछें"), Tone.TEXT) { navigate(Screen.HOME) }
        }
        return
    }
    for (item in questions) {
        host.card {
            val repliedAt = item.replyAt
            eyebrow(if (repliedAt == null) words("Question shared", "सवाल साझा किया") else words("Reply received", "जवाब मिला"))
            copy(item.text)
            if (repliedAt == null) {
                copy(words("Sent on ${recordedTime(item.askedAt)}", "${recordedTime(item.askedAt)} को भेजा"))
            } else {
                val reply = when {
                    item.unconfirmed -> words("${item.author} couldn’t confirm this.", "${item.author} इसकी पुष्टि नहीं कर पाए।")
                    item.lunchTime != null -> words(
                        "Lunch at ${timeLabel(item.lunchTime, store.language)}.",
                        "${timeLabel(item.lunchTime, store.language)} बजे दोपहर का खाना।",
                    )
                    else -> item.reply.orEmpty()
                }
                copy(reply)
                eyebrow(words("Reported by ${item.author}", "${item.author} ने दर्ज किया"))
                copy(recordedTime(repliedAt))
                action(words("Listen to reply", "जवाब सुनें"), Tone.TEXT) { speak(reply, playbackStatus) }
            }
        }
    }
}
