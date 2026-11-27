package com.lifeanchor.app

import android.content.Context
import android.graphics.Rect
import android.text.InputFilter
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val recordZone = ZoneId.of("Asia/Kolkata")

private fun MainActivity.words(english: String, hindi: String): String =
    if (store.language == Language.HINDI) hindi else english

private fun MainActivity.recordedTime(at: Long): String =
    DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.forLanguageTag(store.language.tag))
        .format(Instant.ofEpochMilli(at).atZone(recordZone)) + " IST"

private fun MainActivity.answerSection() = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
    )
}

private fun MainActivity.resolveQuestion(
    text: String, questions: List<Question> = store.questions(), language: Language = store.language,
): Answer = answerQuestion(
    text, language, today(), store.memories(), store.events(), store.routines(), questions,
)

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

private fun LinearLayout.exampleQuestionActions(lunch: String, glasses: String, ask: (String) -> Unit) {
    val configuration = resources.configuration
    val sideBySide = configuration.screenWidthDp >= 360 && configuration.fontScale <= 1.25f
    val group = LinearLayout(context).apply {
        orientation = if (sideBySide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
    }
    addView(group, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    listOf(lunch to Tone.LAVENDER, glasses to Tone.BLUE).forEachIndexed { index, (question, tone) ->
        val tile = group.action(question, tone) { ask(question) }
        tile.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        tile.minimumHeight = context.dp(72)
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

fun MainActivity.renderHome() {
    val host = content
    host.eyebrow("Asha · " + words("My space", "मेरा स्थान"))
    host.illustratedHeading(words("What’s on your mind?", "आपके मन में क्या है?"), R.drawable.illustration_voice)
    host.copy(words("Ask about a memory, a daily activity, or a routine.", "किसी याद, आज की गतिविधि या दिनचर्या के बारे में पूछें।"))
    host.gap()

    val resultArea = answerSection().apply {
        accessibilityLiveRegion = if (store.autoSpeak) View.ACCESSIBILITY_LIVE_REGION_NONE else View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    lateinit var micStatus: TextView
    lateinit var microphone: android.widget.Button
    lateinit var refreshReceipt: () -> Unit
    var requestedAtDay = today()
    var askSequence = 0
    var sharedPending = false

    fun present(response: Answer, language: Language) {
        lastAnswer = response
        lastAnswerLanguage = language
        micStatus.text = ""
        if (response.routineId != null) {
            navigate(Screen.GUIDE_DETAIL, response.routineId)
            return
        }
        refreshReceipt()
        resultArea.post {
            resultArea.requestRectangleOnScreen(Rect(0, 0, resultArea.width, minOf(resultArea.height, dp(140))))
        }
        if (store.autoSpeak) speak(response.message, micStatus, language)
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
        lastQuestion = question
        val sequence = ++askSequence
        val day = today()
        requestedAtDay = day
        sharedPending = false
        val role = cloud.role
        if (!isLunchQuestion(question) || (role == null && !cloud.reconnectRequired)) {
            present(resolveQuestion(question, language = language), language)
        } else if (role != CloudRole.ASHA) {
            present(Answer(words("Open Connected sharing and sign in as Asha to check lunch.",
                "दोपहर का खाना देखने के लिए कनेक्टेड शेयरिंग में आशा के रूप में साइन इन करें।")), store.language)
        } else {
            lastAnswer = null
            refreshReceipt()
            voice.stopPlayback()
            micStatus.text = words("Checking Priya’s replies…", "प्रिया के जवाब देख रहे हैं…")
            cloudWork(micStatus, { cloud.questions(day) }) { result ->
                if (sequence != askSequence) return@cloudWork
                result.onSuccess { shared ->
                    if (day != today()) {
                        micStatus.text = words("A new day started. Ask about lunch again.", "नया दिन शुरू हुआ है। दोपहर के खाने के बारे में फिर पूछें।")
                    } else {
                        sharedPending = shared.any { it.replyAt == null }
                        present(resolveQuestion(question, shared, language), language)
                    }
                }.onFailure { micStatus.text = cloudFeedback(it) }
            }
        }
    }

    microphone = host.action(words("Ask aloud", "बोलकर पूछें"), Tone.MIC) {
        if (voice.listening) {
            voice.cancelListening()
            microphone.text = words("Ask aloud", "बोलकर पूछें")
            micStatus.text = words("Listening canceled.", "सुनना बंद किया गया।")
        } else {
            voice.listen(store.language, store.speechMode, { message ->
                if (!host.isAttachedToWindow) {
                    voice.cancelListening()
                    return@listen
                }
                microphone.text = if (voice.listening) words("Cancel listening", "सुनना रद्द करें") else words("Ask aloud", "बोलकर पूछें")
                micStatus.text = message
            }, { spoken, language ->
                if (!host.isAttachedToWindow) return@listen
                microphone.text = words("Ask aloud", "बोलकर पूछें")
                submitQuestion(spoken, language)
            })
        }
    }
    micStatus = host.status()

    val typedArea = answerSection().apply { visibility = View.GONE }
    val input = typedArea.field(words("Your question", "आपका सवाल"), words("What would you like to ask?", "आप क्या पूछना चाहेंगे?"))
    val typedFeedback = typedArea.status()
    input.imeOptions = EditorInfo.IME_ACTION_GO
    input.filters = arrayOf(InputFilter.LengthFilter(300))

    fun submitTyped() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) {
            typedFeedback.text = words("Enter a question.", "एक सवाल लिखें।")
            input.requestFocus()
            return
        }
        typedFeedback.text = ""
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(input.windowToken, 0)
        input.clearFocus()
        typedArea.visibility = View.GONE
        submitQuestion(text)
    }

    typedArea.action(words("Ask", "पूछें"), Tone.PRIMARY, ::submitTyped)
    input.setOnEditorActionListener { _, action, event ->
        val hardwareEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER
        if (action == EditorInfo.IME_ACTION_GO || hardwareEnter) {
            if (event?.action == KeyEvent.ACTION_DOWN) return@setOnEditorActionListener true
            submitTyped()
            true
        } else false
    }
    host.action(words("Type instead", "लिखकर पूछें"), Tone.TEXT) {
        typedArea.visibility = if (typedArea.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        if (typedArea.visibility == View.VISIBLE) {
            voice.cancelListening()
            microphone.text = words("Ask aloud", "बोलकर पूछें")
            micStatus.text = ""
            input.requestFocus()
            input.post { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(input, InputMethodManager.SHOW_IMPLICIT) }
        }
    }
    host.addView(typedArea)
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
                eyebrow(when {
                    answer.source != null -> words("From your records", "आपके रिकॉर्ड से")
                    answer.shareKey != null -> words("Check with Priya", "प्रिया से पूछें")
                    awaiting -> words("Asked Priya", "प्रिया से पूछा")
                    else -> words("Life Anchor’s answer", "लाइफ एंकर का जवाब")
                })
                heading(answer.message)
                val source = answer.source
                if (source != null) {
                    recordNote(words("Reported by ${source.name}", "${source.name} ने दर्ज किया"), recordedTime(source.at))
                }
                answer.shareKey?.let { key ->
                    gap(6)
                    val connected = key == LUNCH_KEY && cloud.role == CloudRole.ASHA
                    copy(if (connected) words(
                        "Shares today’s lunch question with Priya’s account.",
                        "आज का दोपहर के खाने का सवाल प्रिया के खाते के साथ साझा होगा।",
                    ) else words("Shares this question with Priya on this phone.", "यह सवाल इसी फ़ोन पर प्रिया के साथ साझा होगा।"))
                    lateinit var share: android.widget.Button
                    lateinit var decline: android.widget.Button
                    share = action(words("Ask Priya", "प्रिया से पूछें"), Tone.PRIMARY) {
                        if (connected) {
                            val sequence = askSequence
                            val day = requestedAtDay
                            share.isEnabled = false
                            decline.isEnabled = false
                            micStatus.text = words("Sharing with Priya…", "प्रिया के साथ साझा कर रहे हैं…")
                            cloudWork(micStatus, { cloud.share(day, language) }) { result ->
                                if (sequence != askSequence) return@cloudWork
                                share.isEnabled = true
                                decline.isEnabled = true
                                result.onSuccess { existing ->
                                    sharedPending = existing?.replyAt == null
                                    val confirmed = existing?.let { resolveQuestion(lastQuestion, listOf(it), language) }
                                    present(confirmed ?: Answer(if (language == Language.HINDI) {
                                        "आपका सवाल प्रिया के जवाब का इंतज़ार कर रहा है।"
                                    } else "Your question is waiting for Priya."), language)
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
                    decline = action(words("Keep this private", "इसे निजी रखें"), Tone.TEXT) {
                        lastAnswer = Answer(words("Your question wasn’t shared.", "आपका सवाल साझा नहीं किया गया।"))
                        lastAnswerLanguage = store.language
                        refreshReceipt()
                    }
                }
                action(words("Listen again", "फिर से सुनें"), Tone.TEXT) { speak(answer.message, micStatus, language) }
            }
        }
    }

    if (lastQuestion.isNotBlank() && lastAnswer != null) {
        val privateResponse = lastAnswer?.message in setOf("Your question wasn’t shared.", "आपका सवाल साझा नहीं किया गया।")
        if (!privateResponse) {
            lastAnswer = if (isLunchQuestion(lastQuestion) && (cloud.role != null || cloud.reconnectRequired)) null
                else resolveQuestion(lastQuestion, language = lastAnswerLanguage ?: store.language)
        }
        refreshReceipt()
    }

    host.gap(16)
    host.eyebrow(words("Try a question", "एक सवाल आज़माएँ"))
    val lunch = words("Did I have lunch today?", "क्या मैंने आज दोपहर का खाना खाया?")
    val glasses = words("Where are my glasses?", "मेरा चश्मा कहाँ है?")
    host.exampleQuestionActions(lunch, glasses) { submitQuestion(it) }

    host.gap(14)
    host.action(words("Questions for Priya", "प्रिया के लिए सवाल")) { navigate(Screen.QUESTIONS) }
}

fun MainActivity.renderRemember() {
    val host = content
    host.eyebrow("Asha · " + words("My space", "मेरा स्थान"))
    host.heading(words("Remember", "यादें"))
    host.copy(words("People, places, and things Priya has saved for you.", "प्रिया ने आपके लिए लोगों, जगहों और चीज़ों की जानकारी सहेजी है।"))
    val memories = store.memories()
    if (memories.isEmpty()) {
        host.gap()
        host.card { copy(words("No memories have been saved yet.", "अभी कोई याद सहेजी नहीं गई है।")) }
        return
    }
    val date = today().toString()
    val playbackStatus = host.status()
    val categories = listOf(
        Category.OBJECT to words("Things", "चीज़ें"),
        Category.PERSON to words("People", "लोग"),
        Category.PLACE to words("Places", "जगहें"),
    )
    for ((category, label) in categories) {
        val records = memories.filter { it.category == category }
        if (records.isEmpty()) continue
        host.gap()
        host.eyebrow(label)
        for (group in records.groupBy { normalized(it.name) }.values) {
            val current = group.filter { it.expires == null || it.expires >= date }
            val latest = (current.ifEmpty { group }).maxBy { it.recordedAt }
            val conflicting = current.map { normalized(it.detail) }.distinct().size > 1
            host.card {
                eyebrow(latest.name)
                when {
                    current.isEmpty() -> copy(words("This record has expired.", "यह रिकॉर्ड पुराना हो गया है।"))
                    conflicting -> copy(words("Priya saved different information about this. Check with her for an answer.", "इस बारे में अलग-अलग जानकारी दर्ज है। प्रिया से पूछें।"))
                    else -> {
                        copy(latest.detail)
                        eyebrow(words("Reported by ${latest.author}", "${latest.author} ने दर्ज किया"))
                        copy(recordedTime(latest.recordedAt))
                        action(words("Listen", "सुनें"), Tone.TEXT) { speak(latest.detail, playbackStatus) }
                    }
                }
            }
        }
    }
}

fun MainActivity.renderDay(selection: String? = null) {
    val host = content
    val current = today()
    val date = selection?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: current
    val isToday = date == current
    val dayKey = date.toString()
    host.eyebrow("Asha · " + words("My space", "मेरा स्थान"))
    host.illustratedHeading(words("My day", "मेरा दिन"), R.drawable.illustration_calendar)
    host.card {
        eyebrow(if (isToday) words("Today", "आज") else words("Selected date", "चुनी हुई तारीख"))
        heading(date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag(store.language.tag))))
        action(words("Choose a date", "तारीख चुनें"), Tone.BLUE) {
            chooseDate(date, store.language) { navigate(Screen.DAY, it.toString()) }
        }
        if (!isToday) action(words("Back to today", "आज पर लौटें"), Tone.TEXT) { navigate(Screen.DAY) }
    }
    val all = store.events().sortedWith(compareBy({ it.day }, { it.time }))
    val events = all.filter { it.day == dayKey }
    val futureAppointments = all.filter { it.type == EventType.APPOINTMENT && it.day > dayKey }.take(10)
    host.gap()
    host.eyebrow(words("Daily record", "दिन का रिकॉर्ड"))
    if (events.isEmpty()) {
        host.card {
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
        val localTime = timeLabel(event.time, store.language)
        val date = LocalDate.parse(event.day).format(DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag(store.language.tag)))
        copy("$date · $localTime")
        eyebrow(words("Reported by ${event.author}", "${event.author} ने दर्ज किया"))
        copy(recordedTime(event.recordedAt))
    }
}

fun MainActivity.renderQuestions() {
    val host = content
    host.eyebrow("Asha · " + words("My space", "मेरा स्थान"))
    host.heading(words("Questions for Priya", "प्रिया के लिए सवाल"))
    host.copy(words("Only questions you chose to share appear here.", "यहाँ केवल वही सवाल दिखते हैं जिन्हें आपने साझा किया।"))
    val questions = store.questions().sortedByDescending { it.askedAt }
    val playbackStatus = host.status()
    host.gap()
    if (questions.isEmpty()) {
        host.card {
            copy(words("You haven’t asked Priya a question yet.", "आपने अभी तक प्रिया से कोई सवाल नहीं पूछा है।"))
            action(words("Go to Ask aloud", "बोलकर पूछें"), Tone.TEXT) { navigate(Screen.HOME) }
        }
        return
    }
    for (item in questions) {
        host.card {
            val repliedAt = item.replyAt
            eyebrow(if (repliedAt == null) words("Asked Priya", "प्रिया से पूछा") else words("Priya replied", "प्रिया ने जवाब दिया"))
            copy(item.text)
            if (repliedAt == null) {
                copy(words("Sent on ${recordedTime(item.askedAt)}", "${recordedTime(item.askedAt)} को भेजा"))
            } else {
                val reply = when {
                    item.unconfirmed -> words("Priya couldn’t confirm this.", "प्रिया इसकी पुष्टि नहीं कर सकीं।")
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
