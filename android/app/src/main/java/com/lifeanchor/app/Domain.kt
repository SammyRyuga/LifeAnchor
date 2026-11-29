package com.lifeanchor.app

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.text.Normalizer
import java.util.Locale

enum class Language(val tag: String) { ENGLISH("en-IN"), HINDI("hi-IN") }
enum class SpeechMode(val fixedLanguage: Language?) { AUTOMATIC(null), ENGLISH(Language.ENGLISH), HINDI(Language.HINDI) }

fun speechLanguage(tag: String?, transcript: String, fallback: Language): Language {
    if (transcript.any { it in '\u0900'..'\u097f' }) return Language.HINDI
    val detected = Locale.forLanguageTag(tag.orEmpty()).language
    return Language.entries.firstOrNull { Locale.forLanguageTag(it.tag).language == detected } ?: fallback
}

data class SpeechModels(val primary: String, val automatic: List<String>)

fun offlineSpeechModels(preferred: Language, mode: SpeechMode, installed: List<String>?): SpeechModels {
    val requested = mode.fixedLanguage ?: preferred
    if (installed == null) return SpeechModels(requested.tag,
        if (mode == SpeechMode.AUTOMATIC) Language.entries.map(Language::tag) else emptyList())
    val matches = Language.entries.associateWith { language ->
        val family = Locale.forLanguageTag(language.tag).language
        val variants = installed.filter { Locale.forLanguageTag(it).language == family }
        variants.firstOrNull { it.equals(language.tag, ignoreCase = true) } ?: variants.firstOrNull()
    }
    val available = matches.values.filterNotNull()
    val primary = matches[requested] ?: (if (mode == SpeechMode.AUTOMATIC) available.firstOrNull() else null) ?: requested.tag
    return SpeechModels(primary, if (mode == SpeechMode.AUTOMATIC && available.size == 2) available else emptyList())
}
enum class Category(val label: String) { OBJECT("Object"), PERSON("Person"), PLACE("Place") }
enum class EventType(val label: String) {
    BREAKFAST("Breakfast"), LUNCH("Lunch"), DINNER("Dinner"), APPOINTMENT("Appointment"), ACTIVITY("Activity")
}

data class Memory(
    val id: String, val category: Category, val name: String, val detail: String,
    val aliases: List<String>, val expires: String?, val recordedAt: Long, val author: String = "Trusted person",
    val recordedByYou: Boolean = false, val locationKnown: Boolean = false, val locationOutdated: Boolean = false,
)
data class DayEvent(
    val id: String, val type: EventType, val title: String, val day: String, val time: String,
    val recordedAt: Long, val author: String = "Trusted person", val zone: String = "Asia/Kolkata",
    val recordedByYou: Boolean = false,
)
data class RoutineStep(val words: String, val audio: String? = null)
data class Routine(
    val id: String, val name: String, val aliases: List<String>, val steps: List<RoutineStep>,
    val recordedAt: Long, val author: String = "Trusted person", val recordedByYou: Boolean = false,
)
data class Progress(val routineId: String, val index: Int, val paused: Boolean)
internal data class AgendaReminder(val title: String, val time: LocalTime, val day: LocalDate)

enum class GuideCommand {
    REPEAT, NEXT, PAUSE, RESUME;

    fun updatedProgress(progress: Progress, total: Int): Progress? {
        if (progress.index !in 0 until total) return null
        return when (this) {
            REPEAT -> null
            NEXT -> if (progress.paused) null else progress.copy(index = progress.index + 1)
            PAUSE -> if (progress.paused) null else progress.copy(paused = true)
            RESUME -> if (progress.paused) progress.copy(paused = false) else null
        }
    }
}

fun guideCommand(text: String, paused: Boolean = true): GuideCommand? = when (normalized(text)) {
    "repeat", "repeat step", "repeat the step", "repeat this step", "say that again", "say it again",
    "read that again", "can you repeat that", "दोहराओ", "दोहराएँ" -> GuideCommand.REPEAT
    "next", "next step", "go to the next step", "go ahead", "what s next", "अगला", "अगला कदम" -> GuideCommand.NEXT
    "pause", "pause routine", "pause the routine", "stop for now", "wait", "give me a moment", "रुको", "रुकें" -> GuideCommand.PAUSE
    "continue" -> if (paused) GuideCommand.RESUME else GuideCommand.NEXT
    "resume", "resume routine", "resume the routine", "continue my routine", "carry on",
    "continue from where i stopped", "जारी रखो", "जारी रखें" -> GuideCommand.RESUME
    else -> null
}

private val directRoutinePhrases = setOf(
    "next", "next step", "repeat", "repeat step", "say it again", "say that again",
    "pause", "pause routine", "resume", "resume routine",
    "अगला", "अगला कदम", "दोहराओ", "दोहराएँ", "रुको", "रुकें", "जारी रखो", "जारी रखें",
)

internal fun routineCommandNeedsReview(candidates: List<String>, scores: FloatArray?, paused: Boolean): Boolean {
    val words = candidates.firstOrNull() ?: return true
    val best = guideCommand(words, paused) ?: return true
    // Android can omit confidence scores or use -1 when the engine has no estimate.
    val confidence = scores?.firstOrNull()?.takeIf { it in 0f..1f }
    val competing = candidates.drop(1).withIndex().any { (index, candidate) ->
        val alternative = guideCommand(candidate, paused)
        val alternativeScore = scores?.getOrNull(index + 1)?.takeIf { it in 0f..1f }
        alternative != null && alternative != best &&
            (confidence == null || alternativeScore == null || confidence - alternativeScore <= .20f)
    }
    return competing || normalized(words) !in directRoutinePhrases && needsTranscriptReview(confidence)
}

data class Question(
    val id: String, val key: String, val text: String, val day: String, val askedAt: Long,
    val reply: String? = null, val replyAt: Long? = null, val author: String = "Trusted person",
    val lunchTime: String? = null, val unconfirmed: Boolean = false,
)
enum class SourceKind { SAVED_RECORD, PERSONAL_RECORD, TRUSTED_REPLY }
data class Source(val name: String, val at: Long, val kind: SourceKind = SourceKind.SAVED_RECORD)
data class Answer(
    val message: String, val source: Source? = null, val shareKey: String? = null,
    val routineId: String? = null, val memoryId: String? = null, val agendaDay: LocalDate? = null,
    val memoryChoices: List<Memory> = emptyList(),
)

private fun String.matchesKey(other: String) = normalized(this) == normalized(other)

fun normalized(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(Locale.ROOT)
    .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim()

private val mealQuestion = Regex("^(?:(?:did i (?:already )?(?:have|eat|finish)|have i (?:already )?(?:had|eaten|finished)) (?:my )?(breakfast|lunch|dinner)(?: already)?|(?:what time|when) (?:was |did i (?:have|eat) )(?:my )?(breakfast|lunch|dinner))(?: today)?$")

private fun mealAskedAbout(q: String): EventType? {
    val meal = mealQuestion.matchEntire(q)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
        ?: Regex("^(breakfast|lunch|dinner) (?:done|finished)(?: today)?$").matchEntire(q)?.groupValues?.get(1)
    return when {
        meal != null -> EventType.valueOf(meal.uppercase(Locale.ROOT))
        q in setOf("क्या मैंने आज दोपहर का खाना खाया", "क्या मैंने दोपहर का खाना खाया", "मैंने दोपहर का खाना कितने बजे खाया", "दोपहर का खाना कितने बजे था") -> EventType.LUNCH
        q in setOf("क्या मैंने आज नाश्ता किया", "क्या मैंने नाश्ता किया") -> EventType.BREAKFAST
        q in setOf("क्या मैंने आज रात का खाना खाया", "क्या मैंने रात का खाना खाया") -> EventType.DINNER
        else -> null
    }
}

fun isLunchQuestion(text: String): Boolean = mealAskedAbout(normalized(text)) == EventType.LUNCH

fun isMedication(text: String): Boolean = Regex(
    "\\b(medicines?|medications?|pills?|doses?|tablets?|insulin|prescription)\\b|दवा|दवाई|गोली|खुराक",
    RegexOption.IGNORE_CASE,
).containsMatchIn(text)

private val timeParser = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)

fun timeOrNull(value: String): LocalTime? =
    runCatching { LocalTime.parse(value.trim(), timeParser) }.getOrNull()

fun eventError(event: DayEvent, today: LocalDate, now: LocalTime): String? {
    val date = runCatching { LocalDate.parse(event.day) }.getOrNull() ?: return "Enter a date as YYYY-MM-DD."
    val hour = timeOrNull(event.time) ?: return "Enter a valid time in 24-hour HH:MM format."
    if (runCatching { java.time.ZoneId.of(event.zone).rules.getValidOffsets(date.atTime(hour)).size }.getOrDefault(0) == 0) {
        return "That time falls in a clock change. Choose a different time."
    }
    if (event.title.isBlank() || isMedication(event.title)) return "Enter a non-medical activity."
    if (event.type != EventType.APPOINTMENT && (date > today || (date == today && hour > now.withSecond(0).withNano(0)))) {
        return "A completed activity needs a date and time that have already passed."
    }
    return null
}

fun timeLabel(time: String, language: Language = Language.ENGLISH, use24Hour: Boolean = false): String =
    timeOrNull(time)?.format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a", Locale.forLanguageTag(language.tag))) ?: time

fun guideSteps(text: String): List<String> = text.trim().split(
    Regex("[\\r\\n]+|[.!?।]+\\s*|[;,]\\s+|\\s+(?:and then|then|next|फिर)\\s+", RegexOption.IGNORE_CASE),
).map { it.trim().replace(Regex("^(?:step\\s+)?[0-9]+[.)]?\\s+|^(?:first|then|next)[,:]?\\s+", RegexOption.IGNORE_CASE), "") }
    .filter { it.isNotBlank() && it.lowercase(Locale.ROOT) !in setOf("first", "then", "next") }

internal fun dayOverview(
    day: LocalDate, today: LocalDate, now: LocalTime, events: List<DayEvent>, language: Language,
    use24Hour: Boolean, reminders: List<AgendaReminder>,
): Answer {
    fun words(en: String, hi: String) = if (language == Language.HINDI) hi else en
    val savedToday = events.filter {
        it.day == day.toString() && eventError(it, today, now) == null
    }.sortedBy { it.time }.distinctBy { Triple(it.type, normalized(it.title), it.time) }
    val scheduledReminders = reminders.filter { it.day == day }.sortedBy { it.time }
    if (savedToday.isEmpty() && scheduledReminders.isEmpty()) {
        val message = when (day) {
            today -> words("I don’t have any appointments or activities saved for today.", "आज की कोई मुलाकात या गतिविधि सहेजी नहीं गई है।")
            today.plusDays(1) -> words("I don’t have any appointments saved for tomorrow.", "कल की कोई मुलाकात सहेजी नहीं गई है।")
            else -> words("I don’t have any appointments or activities saved for this date.", "इस तारीख के लिए कोई मुलाकात या गतिविधि सहेजी नहीं गई है।")
        }
        return Answer(message, agendaDay = day)
    }

    val (appointments, activities) = savedToday.partition { it.type == EventType.APPOINTMENT }
    val (upcoming, earlier) = appointments.partition { day > today || it.time >= now.withSecond(0).withNano(0).toString() }
    val conflictingMeals = activities.groupBy { it.type }.filter { (type, entries) ->
        type != EventType.ACTIVITY && entries.map { it.time }.distinct().size > 1
    }.keys
    val recorded = activities.filterNot { it.type in conflictingMeals }
    val preview = buildList {
        fun entries(header: String, items: List<DayEvent>) {
            if (items.isEmpty()) return
            val phrases = items.take(2).map { event ->
                words("${event.title} at ${timeLabel(event.time, language, use24Hour)}.",
                    "${event.title}, ${timeLabel(event.time, language, use24Hour)} बजे।")
            }
            add("$header ${phrases.joinToString(" ")}")
        }
        entries(if (day == today.plusDays(1)) words("Saved appointments tomorrow.", "कल की सहेजी गई मुलाकातें।")
            else words("Upcoming appointments.", "आने वाली मुलाकातें।"), upcoming)
        entries(words("Appointments scheduled earlier.", "पहले के लिए तय मुलाकातें।"), earlier)
        if (scheduledReminders.isNotEmpty()) {
            val items = scheduledReminders.take(2).joinToString(" ") {
                "${it.title} · ${timeLabel(it.time.toString(), language, use24Hour)}."
            }
            add(words("Scheduled routine reminders. $items", "दिनचर्या के तय रिमाइंडर। $items"))
        }
        entries(words("Activities recorded today.", "आज दर्ज की गई गतिविधियाँ।"), recorded)
        if (conflictingMeals.isNotEmpty()) {
            add(words("Some meal times differ in your records.", "कुछ खानों के दर्ज समय अलग हैं।"))
        }
        if (appointments.size > 2 || scheduledReminders.size > 2 || recorded.size > 2 || conflictingMeals.isNotEmpty()) {
            add(words("Open My day for the full list.", "पूरी सूची के लिए मेरा दिन खोलें।"))
        }
    }
    val source = savedToday.singleOrNull()?.source()
    return Answer(preview.joinToString("\n\n"), source, agendaDay = day)
}

internal fun answerQuestion(
    text: String, language: Language, today: LocalDate, now: LocalTime, memories: List<Memory>,
    events: List<DayEvent>, routines: List<Routine>, questions: List<Question>,
    recentMemory: Memory? = null, activeRoutines: Set<String> = emptySet(),
    use24Hour: Boolean = false,
    connectedReplyTime: LocalTime? = null,
    reminders: List<AgendaReminder> = emptyList(),
): Answer {
    val q = normalized(text)
    fun choose(en: String, hi: String) = if (language == Language.HINDI) hi else en
    if (q.isBlank()) return Answer(choose("I didn’t hear a question.", "मुझे कोई सवाल सुनाई नहीं दिया।"))
    if (isMedication(q)) return Answer(choose(
        "LifeAnchor handles everyday memories, activities, and routines.",
        "लाइफ एंकर रोज़मर्रा की यादों, गतिविधियों और दिनचर्या के लिए है।",
    ))
    val intent = interpretAssistance(text)
    if (intent is AssistanceIntent.Agenda) return dayOverview(
        if (intent.tomorrow) today.plusDays(1) else today, today, now, events, language, use24Hour, reminders,
    )
    if (intent == AssistanceIntent.ChooseMeal) return Answer(choose("Which meal do you mean: breakfast, lunch, or dinner?", "आप कौन सा खाना पूछ रहे हैं: नाश्ता, दोपहर या रात का खाना?"))
    if (q in setOf("when did i record that", "when was that saved")) {
        return if (recentMemory == null) Answer(choose("Which record do you mean?", "आप किस रिकॉर्ड की बात कर रहे हैं?"))
        else Answer(choose("Here’s when it was recorded.", "यह जानकारी इस समय दर्ज की गई थी।"),
            recentMemory.source())
    }
    val date = today.toString()
    val minute = now.withSecond(0).withNano(0)
    fun existingReply(key: String): Answer? {
        val saved = questions.lastOrNull { it.day == date && it.key == key } ?: return null
        val repliedAt = saved.replyAt ?: return Answer(choose(
            "Your question is waiting for a reply.", "आपका सवाल जवाब का इंतज़ार कर रहा है।",
        ))
        val source = Source(saved.author, repliedAt, SourceKind.TRUSTED_REPLY)
        if (saved.unconfirmed) return Answer(choose(
            "${saved.author} couldn’t confirm this.", "${saved.author} इसकी पुष्टि नहीं कर सकीं।",
        ), source)
        if (saved.lunchTime != null) {
            val time = timeOrNull(saved.lunchTime)
            if (time == null || time > (connectedReplyTime?.withSecond(0)?.withNano(0) ?: minute)) return Answer(choose(
                "${saved.author} sent a lunch time that can’t confirm lunch yet.",
                "${saved.author} ने खाने का ऐसा समय भेजा है जिससे अभी पुष्टि नहीं होती।",
            ), source)
            return Answer(choose(
                "${saved.author} recorded that you had lunch at ${timeLabel(saved.lunchTime, use24Hour = use24Hour)}${if (connectedReplyTime != null) " India time" else ""}.",
                "${saved.author} ने दर्ज किया कि आपने ${timeLabel(saved.lunchTime, language, use24Hour)} बजे दोपहर का खाना खाया।",
            ), source)
        }
        val reply = saved.reply?.trim()?.takeIf(String::isNotBlank) ?: return Answer(choose(
            "${saved.author} didn’t confirm this.", "${saved.author} ने इसकी पुष्टि नहीं की।",
        ), source)
        return Answer(choose("${saved.author} replied: $reply", "${saved.author} ने जवाब दिया: $reply"), source)
    }
    fun unknown(key: String, en: String, hi: String) = existingReply(key) ?: Answer(choose(en, hi), shareKey = key)

    if (intent is AssistanceIntent.Routine) {
        val key = intent.name
        val matches = if (intent.resume) routines.filter { it.id in activeRoutines }
        else routines.filter { (it.aliases + it.name).any { name ->
            normalized(name).removeSuffix(" routine") == key
        } }
        if (matches.size > 1) return Answer(choose(
            "More than one routine uses that name. Open Guide to choose one.",
            "इस नाम से एक से अधिक दिनचर्याएँ हैं। चुनने के लिए गाइड खोलें।",
        ))
        val routine = matches.singleOrNull()
        if (routine != null) return Answer(choose("Let’s open ${routine.name}.", "${routine.name} खोलते हैं।"), routineId = routine.id)
        return Answer(choose("I don’t have that routine saved.", "यह दिनचर्या सहेजी नहीं गई है।"))
    }

    val mealType = mealAskedAbout(q)
    if (mealType != null) {
        val key = "meal:" + mealType.name
        existingReply(key)?.let { return it }
        val matches = events.filter { it.type == mealType && it.day == date && eventError(it, today, now) == null }
        val mealName = mealType.label.lowercase(Locale.ROOT)
        val hindiMeal = when (mealType) {
            EventType.BREAKFAST -> "नाश्ता"
            EventType.LUNCH -> "दोपहर का खाना"
            else -> "रात का खाना"
        }
        if (matches.map { it.time }.distinct().size > 1) return unknown(
            key, "I found different times for $mealName.",
            "$hindiMeal के अलग-अलग समय दर्ज हैं।",
        )
        val event = matches.maxByOrNull { it.recordedAt }
        if (event != null) return Answer(choose(
            "${if (event.recordedByYou) "You" else event.author} recorded that you had $mealName at ${timeLabel(event.time, use24Hour = use24Hour)}.",
            "${if (event.recordedByYou) "आपने" else "${event.author} ने"} दर्ज किया कि आपने ${timeLabel(event.time, language, use24Hour)} बजे $hindiMeal लिया।",
        ), event.source())
        return unknown(key, "I don’t have a $mealName record for today.",
            "आज के $hindiMeal का कोई रिकॉर्ड नहीं है।")
    }

    if (intent is AssistanceIntent.Appointment) {
        val nextOnly = intent.next
        val candidates = events.filter {
            it.type == EventType.APPOINTMENT && eventError(it, today, now) == null &&
                if (nextOnly) it.day > date || (it.day == date && requireNotNull(timeOrNull(it.time)) >= minute)
                else it.day == date
        }
            .sortedWith(compareBy({ it.day }, { it.time }))
        if (candidates.isEmpty()) return unknown(
            if (nextOnly) "appointment:next" else "appointments",
            "I don’t have an appointment saved.",
            "कोई मुलाकात दर्ज नहीं है।",
        )
        val shown = if (nextOnly) candidates.takeWhile { it.day == candidates[0].day && it.time == candidates[0].time }
            else candidates.take(3)
        val description = shown.joinToString(" ") {
            choose("${it.title} at ${timeLabel(it.time, use24Hour = use24Hour)}, ${it.day}.", "${it.title} ${it.day} को ${timeLabel(it.time, language, use24Hour)} बजे।")
        }
        val remaining = if (!nextOnly && candidates.size > shown.size) {
            choose(" Open My day for the full list.", " पूरी सूची के लिए मेरा दिन खोलें।")
        } else ""
        return Answer(description + remaining, shown.singleOrNull()?.source())
    }

    val memoryIntent = when {
        q in setOf("who is she", "who is he", "who are they") ->
            if (recentMemory?.category == Category.PERSON) AssistanceIntent.Memory(normalized(recentMemory.name), Category.PERSON)
            else return Answer(choose("Who do you mean?", "आप किसके बारे में पूछ रहे हैं?"))
        intent == AssistanceIntent.ChooseObject && recentMemory?.category == Category.OBJECT ->
            AssistanceIntent.Memory(normalized(recentMemory.name).objectName(), Category.OBJECT, true)
        intent is AssistanceIntent.Memory -> intent
        intent == AssistanceIntent.ChooseObject -> return Answer(choose("Which object do you mean?", "आप किस चीज़ के बारे में पूछ रहे हैं?"))
        else -> null
    }
    if (memoryIntent != null) {
        val name = memoryIntent.entity
        val allMatches = memoryCandidates(memoryIntent, memories)
        val valid = allMatches.filter { !it.locationOutdated && (it.expires == null || it.expires >= date) }
        val key = "memory:$name"
        if (valid.map { normalized(it.name) }.distinct().size > 1) return Answer(choose(
            "More than one saved record uses that name. Which one did you mean?",
            "यह नाम एक से अधिक रिकॉर्ड में है। आपका मतलब कौन सा है?"),
            memoryChoices = valid.distinctBy { it.name }.take(3))
        if (valid.map { normalized(it.detail) }.distinct().size > 1) return unknown(key,
            "I found conflicting records.", "अलग-अलग जवाब दर्ज हैं।")
        val memory = valid.maxByOrNull { it.recordedAt }
        if (memory != null) {
            if (!matchesMemoryName(name, memory)) return Answer(
                choose("Did you mean ${memory.name}?", "क्या आपका मतलब ${memory.name} से है?"),
                memoryChoices = listOf(memory),
            )
            return memoryAnswer(memory, memoryIntent.location, language)
        }
        if (allMatches.any { it.locationOutdated }) return unknown(key,
            "That location was marked outdated. I don’t have a newer location saved.",
            "वह जगह पुरानी बताई गई है। नई जगह दर्ज नहीं है।")
        if (allMatches.isNotEmpty()) return unknown(key, "That record has expired.", "उस रिकॉर्ड की समय-सीमा खत्म हो गई है।")
        return unknown(key, "I don’t have that saved.", "यह जानकारी दर्ज नहीं है।")
    }

    return Answer(choose(
        "Try asking what’s on today, where something is, or for help with a routine.",
        "पूछें कि आज क्या है, कोई चीज़ कहाँ है, या दिनचर्या में मदद माँगें।",
    ))
}

internal fun memoryAnswer(memory: Memory, location: Boolean, language: Language): Answer {
    val detail = when {
        !location || !memory.hasLocation() -> memory.detail
        language == Language.HINDI -> "${memory.name} की आखिरी दर्ज जगह: ${memory.detail}"
        else -> "Last recorded location for ${memory.name}: ${memory.detail}"
    }
    return Answer(detail, memory.source(), memoryId = memory.id)
}

private fun Memory.source(): Source =
    Source(author, recordedAt, if (recordedByYou) SourceKind.PERSONAL_RECORD else SourceKind.SAVED_RECORD)

private fun DayEvent.source(): Source =
    Source(author, recordedAt, if (recordedByYou) SourceKind.PERSONAL_RECORD else SourceKind.SAVED_RECORD)

internal fun Memory.hasLocation(): Boolean =
    category == Category.OBJECT && (locationKnown ||
        Regex("(?i)^(?:in|on|at|under|beside|behind|next to|near)\\b|\\b(?:last recorded|last seen|last known)\\b")
            .containsMatchIn(detail))
