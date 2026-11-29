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
    val recordedByYou: Boolean = false,
)
data class DayEvent(
    val id: String, val type: EventType, val title: String, val day: String, val time: String,
    val recordedAt: Long, val author: String = "Trusted person",
)
data class RoutineStep(val words: String, val audio: String? = null)
data class Routine(
    val id: String, val name: String, val aliases: List<String>, val steps: List<RoutineStep>,
    val recordedAt: Long, val author: String = "Trusted person",
)
data class Progress(val routineId: String, val index: Int, val paused: Boolean)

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

fun guideCommand(text: String): GuideCommand? = when (normalized(text)) {
    "repeat", "repeat step", "repeat the step", "repeat this step", "say that again", "दोहराओ", "दोहराएँ" -> GuideCommand.REPEAT
    "next", "next step", "go to the next step", "अगला", "अगला कदम" -> GuideCommand.NEXT
    "pause", "pause routine", "pause the routine", "रुको", "रुकें" -> GuideCommand.PAUSE
    "resume", "resume routine", "resume the routine", "continue", "जारी रखो", "जारी रखें" -> GuideCommand.RESUME
    else -> null
}

data class Question(
    val id: String, val key: String, val text: String, val day: String, val askedAt: Long,
    val reply: String? = null, val replyAt: Long? = null, val author: String = "Trusted person",
    val lunchTime: String? = null, val unconfirmed: Boolean = false,
)
enum class SourceKind { SAVED_RECORD, PERSONAL_MEMORY, TRUSTED_REPLY }
data class Source(val name: String, val at: Long, val kind: SourceKind = SourceKind.SAVED_RECORD)
data class Answer(
    val message: String, val source: Source? = null, val shareKey: String? = null,
    val routineId: String? = null,
)

private fun String.matchesKey(other: String) = normalized(this) == normalized(other)

fun normalized(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(Locale.ROOT)
    .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim()

private val mealQuestion = Regex("^(?:(?:did i (?:already )?(?:have|eat|finish)|have i (?:already )?(?:had|eaten|finished)) (?:my )?(breakfast|lunch|dinner)(?: already)?|(?:what time|when) (?:was |did i (?:have|eat) )(?:my )?(breakfast|lunch|dinner))(?: today)?$")

private fun mealAskedAbout(q: String): EventType? {
    val meal = mealQuestion.matchEntire(q)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
    return when {
        meal != null -> EventType.valueOf(meal.uppercase(Locale.ROOT))
        q in setOf("क्या मैंने आज दोपहर का खाना खाया", "क्या मैंने दोपहर का खाना खाया", "क्या मैंने आज खाना खाया", "मैंने दोपहर का खाना कितने बजे खाया", "दोपहर का खाना कितने बजे था") -> EventType.LUNCH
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
    if (event.title.isBlank() || isMedication(event.title)) return "Enter a non-medical activity."
    if (event.type != EventType.APPOINTMENT && (date > today || (date == today && hour > now.withSecond(0).withNano(0)))) {
        return "A completed activity needs a date and time that have already passed."
    }
    return null
}

fun timeLabel(time: String, language: Language = Language.ENGLISH): String =
    timeOrNull(time)?.format(DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag(language.tag))) ?: time

fun guideSteps(text: String): List<String> = text.trim().split(
    Regex("[\\r\\n]+|[.!?।]+\\s*|[;,]\\s+|\\s+(?:and then|then|next|फिर)\\s+", RegexOption.IGNORE_CASE),
).map { it.trim().replace(Regex("^(?:step\\s+)?[0-9]+[.)]?\\s+|^(?:first|then|next)[,:]?\\s+", RegexOption.IGNORE_CASE), "") }
    .filter { it.isNotBlank() && it.lowercase(Locale.ROOT) !in setOf("first", "then", "next") }

data class ActivityDraft(val type: EventType, val title: String, val time: String)

fun activityDrafts(text: String): List<ActivityDraft> {
    val clauses = text.split(Regex("[.;।]+|\\s+and\\s+(?:has|had|ate|finished|will)\\s+", RegexOption.IGNORE_CASE))
    return clauses.mapNotNull { clause ->
        val normalized = normalized(clause)
        val type = when {
            isMedication(clause) -> return@mapNotNull null
            Regex("\\bbreakfast\\b|नाश्ता").containsMatchIn(normalized) -> EventType.BREAKFAST
            Regex("\\blunch\\b|दोपहर का खाना").containsMatchIn(normalized) -> EventType.LUNCH
            Regex("\\bdinner\\b|रात का खाना").containsMatchIn(normalized) -> EventType.DINNER
            Regex("\\bappointment\\b|मुलाकात").containsMatchIn(normalized) -> EventType.APPOINTMENT
            else -> return@mapNotNull null
        }
        if (Regex("\\b(?:not|no|might|maybe|missed|skipped|unsure|didn)\\b|नहीं|शायद").containsMatchIn(normalized)) {
            return@mapNotNull null
        }
        if (type != EventType.APPOINTMENT) {
            val completed = Regex("\\b(?:ate|had|eaten|finished|completed)\\b|खाया|खाई|किया|खा लिया|कर लिया")
            val planned = Regex("\\b(?:will|going to|plans? to|scheduled)\\b|खाऊँगा|खाएगा|करूँगा")
            if (!completed.containsMatchIn(normalized) || planned.containsMatchIn(normalized)) return@mapNotNull null
        }
        val absoluteTime = Regex("\\b([01]?[0-9]|2[0-3]):([0-5][0-9])(?:\\s*([ap])\\.?m\\.?)?", RegexOption.IGNORE_CASE)
            .find(clause)?.let { match ->
                val hour = match.groupValues[1].toInt()
                val marker = match.groupValues[3].lowercase(Locale.ROOT)
                if (marker.isNotBlank() && hour !in 1..12) "" else
                    "%02d:%s".format(Locale.ROOT, if (marker.isEmpty()) hour else hour % 12 + if (marker == "p") 12 else 0, match.groupValues[2])
            }
        val hourWords = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
        val withMeridiem = Regex("\\b(\\d{1,2}|${hourWords.joinToString("|")})\\s*([ap])\\.?m\\.?", RegexOption.IGNORE_CASE)
            .find(clause)?.let { match ->
                val word = match.groupValues[1].lowercase(Locale.ROOT)
                val hour = word.toIntOrNull() ?: (hourWords.indexOf(word) + 1)
                if (hour !in 1..12) "" else "%02d:00".format(Locale.ROOT, hour % 12 + if (match.groupValues[2].equals("p", true)) 12 else 0)
            }
        ActivityDraft(type, type.label, absoluteTime ?: withMeridiem.orEmpty())
    }
}

private val dayQuestions = setOf(
    "what s on today", "whats on today", "what is on today", "what do i have today", "what s on my day",
    "whats on my day", "tell me about my day", "summarize my day",
    "आज क्या है", "आज क्या है बताओ", "मुझे आज के बारे में बताओ",
)

private fun dayOverview(today: LocalDate, now: LocalTime, events: List<DayEvent>, language: Language): Answer {
    fun words(en: String, hi: String) = if (language == Language.HINDI) hi else en
    val savedToday = events.filter {
        it.day == today.toString() && eventError(it, today, now) == null
    }.sortedBy { it.time }.distinctBy { Triple(it.type, normalized(it.title), it.time) }
    if (savedToday.isEmpty()) {
        return Answer(words("I don’t have any appointments or activities saved for today.", "आज की कोई मुलाकात या गतिविधि सहेजी नहीं गई है।"))
    }

    val (appointments, activities) = savedToday.partition { it.type == EventType.APPOINTMENT }
    val conflictingMeals = activities.groupBy { it.type }.filter { (type, entries) ->
        type != EventType.ACTIVITY && entries.map { it.time }.distinct().size > 1
    }.keys
    val recorded = activities.filterNot { it.type in conflictingMeals }
    val preview = buildList {
        fun entries(header: String, items: List<DayEvent>) {
            if (items.isEmpty()) return
            val phrases = items.take(2).map { event ->
                words("${event.title} at ${timeLabel(event.time, language)}.",
                    "${event.title}, ${timeLabel(event.time, language)} बजे।")
            }
            add("$header ${phrases.joinToString(" ")}")
        }
        entries(words("Saved appointments today.", "आज की सहेजी गई मुलाकातें।"), appointments)
        entries(words("Activities recorded today.", "आज दर्ज की गई गतिविधियाँ।"), recorded)
        if (conflictingMeals.isNotEmpty()) {
            add(words("Some meal times differ in your records.", "कुछ खानों के दर्ज समय अलग हैं।"))
        }
        if (appointments.size > 2 || recorded.size > 2 || conflictingMeals.isNotEmpty()) {
            add(words("Open My day for the full list.", "पूरी सूची के लिए मेरा दिन खोलें।"))
        }
    }
    val source = savedToday.singleOrNull()?.let { Source(it.author, it.recordedAt) }
    return Answer(preview.joinToString("\n\n"), source)
}

fun answerQuestion(
    text: String, language: Language, today: LocalDate, now: LocalTime, memories: List<Memory>,
    events: List<DayEvent>, routines: List<Routine>, questions: List<Question>,
): Answer {
    val q = normalized(text)
    fun choose(en: String, hi: String) = if (language == Language.HINDI) hi else en
    if (q.isBlank()) return Answer(choose("I didn’t hear a question.", "मुझे कोई सवाल सुनाई नहीं दिया।"))
    if (isMedication(q)) return Answer(choose(
        "Life Anchor handles everyday memories, activities, and routines.",
        "लाइफ एंकर रोज़मर्रा की यादों, गतिविधियों और दिनचर्या के लिए है।",
    ))
    if (q in dayQuestions) return dayOverview(today, now, events, language)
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
            if (time == null || time > minute) return Answer(choose(
                "${saved.author} sent a lunch time that can’t confirm lunch yet.",
                "${saved.author} ने खाने का ऐसा समय भेजा है जिससे अभी पुष्टि नहीं होती।",
            ), source)
            return Answer(choose(
                "${saved.author} recorded that you had lunch at ${timeLabel(saved.lunchTime)}.",
                "${saved.author} ने दर्ज किया कि आपने ${timeLabel(saved.lunchTime, language)} बजे दोपहर का खाना खाया।",
            ), source)
        }
        val reply = saved.reply?.trim()?.takeIf(String::isNotBlank) ?: return Answer(choose(
            "${saved.author} didn’t confirm this.", "${saved.author} ने इसकी पुष्टि नहीं की।",
        ), source)
        return Answer(choose("${saved.author} replied: $reply", "${saved.author} ने जवाब दिया: $reply"), source)
    }
    fun unknown(key: String, en: String, hi: String) = existingReply(key) ?: Answer(choose(en, hi), shareKey = key)

    val routineName = Regex("^guide me through (.+)$|^(.+) की दिनचर्या$").matchEntire(q)?.groupValues
        ?.drop(1)?.firstOrNull { it.isNotBlank() }
    if (routineName != null || q in setOf("help me get ready", "मुझे तैयार होने में मदद करो", "तैयार होने में मदद करें")) {
        val key = routineName ?: "get ready"
        val matches = routines.filter { it.name.matchesKey(key) || it.aliases.any { alias -> alias.matchesKey(key) } }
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
            "${event.author} recorded that you had $mealName at ${timeLabel(event.time)}.",
            "${event.author} ने दर्ज किया कि आपने ${timeLabel(event.time, language)} बजे $hindiMeal लिया।",
        ), Source(event.author, event.recordedAt))
        return unknown(key, "I don’t have a $mealName record for today.",
            "आज के $hindiMeal का कोई रिकॉर्ड नहीं है।")
    }

    if (q in setOf("what are my appointments", "what appointments do i have today", "do i have an appointment today",
            "what is my next appointment", "next appointment", "आज मेरी कौन सी मुलाकात है", "मेरी आज की मुलाकातें")) {
        val nextOnly = q.contains("next")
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
            choose("${it.title} at ${timeLabel(it.time)}, ${it.day}.", "${it.title} ${it.day} को ${timeLabel(it.time, language)} बजे।")
        }
        val remaining = if (!nextOnly && candidates.size > shown.size) {
            choose(" Open My day for the full list.", " पूरी सूची के लिए मेरा दिन खोलें।")
        } else ""
        return Answer(description + remaining, shown.singleOrNull()?.let { Source(it.author, it.recordedAt) })
    }

    val match = Regex("^(?:where (?:is|are) (?:my |the )?|who (?:is|are) |tell me about )(.+)$").matchEntire(q)
    val hindiMatch = Regex("^(?:(?:मेरा |मेरी |मेरे )?(.+?) (?:कहाँ|कहां|कौन) (?:है|हैं|हूँ))$").matchEntire(q)
    val name = match?.groupValues?.get(1) ?: hindiMatch?.groupValues?.get(1)
    if (name != null && !Regex("\\b(today|yesterday|tomorrow|before|after|and|or)\\b|आज|कल|पहले").containsMatchIn(name)) {
        val allMatches = memories.filter { it.name.matchesKey(name) || it.aliases.any { alias -> alias.matchesKey(name) } }
        val valid = allMatches.filter { it.expires == null || it.expires >= date }
        val key = "memory:$name"
        if (valid.map { normalized(it.name) }.distinct().size > 1) return unknown(key,
            "More than one saved record uses that name. Open Remember to check the records.",
            "यह नाम एक से अधिक रिकॉर्ड में है। रिकॉर्ड देखने के लिए यादें खोलें।")
        if (valid.map { normalized(it.detail) }.distinct().size > 1) return unknown(key,
            "I found conflicting records.", "अलग-अलग जवाब दर्ज हैं।")
        val memory = valid.maxByOrNull { it.recordedAt }
        if (memory != null) {
            val kind = if (memory.recordedByYou) SourceKind.PERSONAL_MEMORY else SourceKind.SAVED_RECORD
            return Answer(memory.detail, Source(memory.author, memory.recordedAt, kind))
        }
        if (allMatches.isNotEmpty()) return unknown(key, "That record has expired.", "उस रिकॉर्ड की समय-सीमा खत्म हो गई है।")
        return unknown(key, "I don’t have that saved.", "यह जानकारी दर्ज नहीं है।")
    }

    return Answer(choose(
        "Try asking what’s on today, where something is, or for help with a routine.",
        "पूछें कि आज क्या है, कोई चीज़ कहाँ है, या दिनचर्या में मदद माँगें।",
    ))
}
