package com.lifeanchor.app

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ActivityDraft(val type: EventType, val title: String, val time: String, val day: LocalDate? = null)

private val weekdays = DayOfWeek.entries.associateBy { it.name.lowercase(Locale.ROOT) }
private val days = Regex("\\b(?:(?:next|this) )?(?:${weekdays.keys.joinToString("|")})\\b|\\b(?:tomorrow|today|yesterday|this morning|this afternoon|this evening)\\b")
private val numberWords = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
    "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
private val number = "(?:\\d{1,2}|${numberWords.joinToString("|")}|twenty(?: (?:one|two|three))?)"
private val completed = Regex("\\b(?:ate|had|eaten|finished|completed|went|did|walked)\\b|खाया|खाई|किया|खा लिया|कर लिया")
private val planned = Regex("\\b(?:will|going to|plans? to|scheduled|want to|need to)\\b|खाऊँगा|खाएगा|करूँगा")
private val uncertain = Regex("\\b(?:not|no|might|maybe|missed|skipped|unsure|didn|don)\\b|नहीं|शायद")

fun activityDrafts(text: String, today: LocalDate? = null): List<ActivityDraft> =
    text.split(Regex("[;।]+|(?<![apm])\\.(?=\\s|$)|\\s+and\\s+(?=(?:has|had|ate|finished|will)\\s)", RegexOption.IGNORE_CASE))
        .mapNotNull { draftActivity(it, today) }

private fun draftActivity(clause: String, today: LocalDate?): ActivityDraft? {
    val words = normalized(clause)
    if (isMedication(clause) || uncertain.containsMatchIn(words)) return null
    val date = days.find(words)?.value
    val meeting = Regex("\\b(?:meet(?:ing)?|appointment)\\b|मुलाकात").find(words)
    val meal = when {
        Regex("\\bbreakfast\\b|नाश्ता").containsMatchIn(words) -> EventType.BREAKFAST
        Regex("\\blunch\\b|दोपहर का खाना").containsMatchIn(words) -> EventType.LUNCH
        Regex("\\bdinner\\b|रात का खाना").containsMatchIn(words) -> EventType.DINNER
        else -> null
    }
    val type = when {
        meeting != null -> EventType.APPOINTMENT
        completed.containsMatchIn(words) && !planned.containsMatchIn(words) && date != "tomorrow" &&
            (meal != null || Regex("\\b(?:went for|finished|completed|walked)\\b").containsMatchIn(words)) ->
            meal ?: EventType.ACTIVITY
        else -> return null
    }
    val time = dictatedTime(clause)
    val title = when {
        meeting != null && meeting.value in setOf("meet", "meeting") -> {
            val original = Regex("\\bmeet(?:ing)?\\s+(.+?)(?=,|\\b(?:today|tomorrow|yesterday|next|this|at)\\b|[.;!?]|$)",
                RegexOption.IGNORE_CASE).find(clause)?.groupValues?.get(1)?.trim()
            original?.takeIf(String::isNotBlank)?.let { "Meet $it" } ?: type.label
        }
        type == EventType.ACTIVITY ->
            clause.substringBefore(" at ").replace(Regex("^(?:i )?(?:went for |finished |completed )", RegexOption.IGNORE_CASE), "")
                .replace(Regex("(?i)\\s+this (?:morning|afternoon|evening).*$"), "").trim().trimEnd('.')
                .replaceFirstChar(Char::uppercase).ifBlank { type.label }
        else -> type.label
    }
    return ActivityDraft(type, title, time?.format(DateTimeFormatter.ofPattern("HH:mm")).orEmpty(), today?.let {
        when (date) {
            "today", "this morning", "this afternoon", "this evening" -> it
            "tomorrow" -> it.plusDays(1)
            "yesterday" -> it.minusDays(1)
            null -> it.takeIf { type != EventType.APPOINTMENT }
            else -> weekdays[date.substringAfterLast(' ')]?.let { weekday ->
                val offset = (weekday.value - it.dayOfWeek.value + 7) % 7
                it.plusDays(if (offset == 0 && date.startsWith("next ")) 7 else offset.toLong())
            }
        }
    })
}

private fun dictatedTime(raw: String): LocalTime? {
    val text = raw.lowercase(Locale.ROOT).replace(Regex("([ap])\\s*\\.\\s*m\\.?"), "$1m")
    val clock = Regex("\\b(\\d{1,2}):([0-5]\\d)(?:\\s*([ap]m))?\\b").find(text)
    if (clock != null) {
        val (hour, minute, marker) = clock.destructured
        return if (marker.isEmpty() && hour.toInt() in 1..12) null else clockTime(hour.toInt(), minute.toInt(), marker)
    }
    Regex("\\b([01]\\d|2[0-3])([0-5]\\d)\\b").find(text)?.let {
        return clockTime(it.groupValues[1].toInt(), it.groupValues[2].toInt())
    }
    Regex("\\b($number) hundred\\b").find(text)?.let { return clockTime(readNumber(it.groupValues[1]), 0) }
    val verbal = Regex("\\b($number)(?:[- ](\\d{2}|ten|fifteen|twenty|thirty|forty|fifty))?\\s*(am|pm|in the morning|in the afternoon|in the evening)\\b")
        .find(text)
    if (verbal != null) {
        val (hour, minute, part) = verbal.destructured
        val minutes = mapOf("" to 0, "ten" to 10, "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50)
        return clockTime(readNumber(hour), minute.toIntOrNull() ?: minutes.getValue(minute),
            if (part == "am" || part == "in the morning") "am" else "pm")
    }
    val dayPart = Regex("\\bthis (morning|afternoon|evening) at ($number)\\b").find(text) ?: return null
    return clockTime(readNumber(dayPart.groupValues[2]), 0, if (dayPart.groupValues[1] == "morning") "am" else "pm")
}

private fun readNumber(word: String): Int = word.toIntOrNull() ?: if (word.startsWith("twenty"))
    20 + (word.substringAfter(' ', "zero").let(numberWords::indexOf)) else numberWords.indexOf(word)

private fun clockTime(hour: Int, minute: Int, marker: String = ""): LocalTime? {
    if (minute !in 0..59 || (marker.isEmpty() && hour !in 0..23) || (marker.isNotEmpty() && hour !in 1..12)) return null
    val hourOfDay = if (marker.isEmpty()) hour else hour % 12 + if (marker == "pm") 12 else 0
    return LocalTime.of(hourOfDay, minute)
}
