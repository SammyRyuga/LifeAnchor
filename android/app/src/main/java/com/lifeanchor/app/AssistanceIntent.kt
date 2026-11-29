package com.lifeanchor.app

internal sealed interface AssistanceIntent {
    data class Agenda(val tomorrow: Boolean) : AssistanceIntent
    data class Appointment(val next: Boolean) : AssistanceIntent
    data class Memory(val entity: String, val category: Category? = null, val location: Boolean = false) : AssistanceIntent
    data class Routine(val name: String?, val resume: Boolean = false) : AssistanceIntent
    data object ChooseMeal : AssistanceIntent
    data object ChooseObject : AssistanceIntent
    data object Unclear : AssistanceIntent
}

private val entityQualifier = Regex("\\b(today|yesterday|tomorrow|before|after|and|or|not)\\b|आज|कल|पहले")
private val wrappers = Regex("^(?:please |could you |can you )+|(?: please| thanks| thank you)$")

internal fun interpretAssistance(text: String): AssistanceIntent {
    val query = normalized(text).replace(wrappers, "")
    val agenda = Regex("^(?:what(?: s|s| is) (?:on |my plan )|what (?:do i (?:need to do|have)|am i doing|should i do) |(?:do i have )?anything (?:planned )?)(today|tomorrow)$")
        .matchEntire(query)
    if (agenda != null) return AssistanceIntent.Agenda(agenda.groupValues[1] == "tomorrow")
    if (query in setOf("what s on my day", "whats on my day", "tell me about my day", "summarize my day",
            "what should i do next", "आज क्या है", "आज क्या है बताओ", "मुझे आज के बारे में बताओ", "aaj kya hai")) {
        return AssistanceIntent.Agenda(false)
    }
    if (Regex("^(?:(?:what(?: s| is)|when is) my )?next appointment$").matches(query)) {
        return AssistanceIntent.Appointment(true)
    }
    if (query in setOf("what are my appointments", "what appointments do i have today", "do i have an appointment today",
            "आज मेरी कौन सी मुलाकात है", "मेरी आज की मुलाकातें")) return AssistanceIntent.Appointment(false)
    if (Regex("^(?:have i (?:already )?eaten|did i (?:eat|have food)(?: already| today)?|क्या मैंने आज खाना खाया)$").matches(query)) {
        return AssistanceIntent.ChooseMeal
    }
    if (Regex("^(?:(?:where did i (?:put|keep)|where (?:is|are)) (?:it|them)|where was (?:it|that))$").matches(query)) {
        return AssistanceIntent.ChooseObject
    }
    if (Regex("^(?:continue where i left off|resume my routine|what do i do next in my routine)$").matches(query)) {
        return AssistanceIntent.Routine(null, resume = true)
    }
    if (query in setOf("help me get ready", "help me getting ready", "guide me through getting ready",
            "मुझे तैयार होने में मदद करो", "तैयार होने में मदद करें")) return AssistanceIntent.Routine("get ready")
    val routine = Regex("^(?:guide me through (?:my |the )?|(?:start|open) (?:my |the )?)(.+?)(?: routine)?$|^(.+?) (?:routine|की दिनचर्या)$")
        .matchEntire(query)?.entity()
    if (routine != null) return AssistanceIntent.Routine(routine)

    val person = Regex("^(?:who(?: is| s|s| are) |do i know )(.+)$|^(.+?)(?: is)? who$|^remind me who (.+?) is$")
        .matchEntire(query)?.entity()
    if (person != null && !entityQualifier.containsMatchIn(person)) return AssistanceIntent.Memory(person, Category.PERSON)
    val location = Regex("^(?:where (?:is|are|did i (?:put|keep|leave)) |(?:can t|cannot) find |help me find )(.+)$|^(.+?) (?:where|kahan|kahaan)(?: hai)?$")
        .matchEntire(query)?.entity()
    if (location != null && !entityQualifier.containsMatchIn(location)) {
        return AssistanceIntent.Memory(location.objectName(), location = true)
    }
    val hindi = Regex("^(?:(?:मेरा |मेरी |मेरे )?(.+?) (कहाँ|कहां|कौन) (?:है|हैं|हूँ))$").matchEntire(query)
    if (hindi != null && !entityQualifier.containsMatchIn(hindi.groupValues[1])) {
        val personQuestion = hindi.groupValues[2] == "कौन"
        return AssistanceIntent.Memory(hindi.groupValues[1], if (personQuestion) Category.PERSON else null, !personQuestion)
    }
    val about = query.removePrefix("tell me about ").removePrefix("remind me about ")
    if (about.isNotBlank() && !entityQualifier.containsMatchIn(about) && about.split(' ').size <= 4) {
        val namedQuestion = about != query || query.startsWith("my ") || text.trimEnd().endsWith('?')
        if (namedQuestion) return AssistanceIntent.Memory(about.objectName(), location = query.startsWith("my "))
    }
    return AssistanceIntent.Unclear
}

private fun MatchResult.entity(): String? = groupValues.drop(1).firstOrNull(String::isNotBlank)

internal fun String.objectName() = removePrefix("my ").removePrefix("the ").let {
    if (it in setOf("spectacles", "eyeglasses", "eye glasses")) "glasses" else it
}

internal fun memoryCandidates(intent: AssistanceIntent.Memory, memories: List<Memory>): List<Memory> {
    val eligible = memories.filter { intent.category == null || it.category == intent.category }
    val exact = eligible.filter { memory ->
        (memory.aliases + memory.name).any { normalized(it).objectName() == intent.entity }
    }
    if (exact.isNotEmpty() || !intent.location || intent.entity.length < 5) return exact
    return eligible.filter { memory ->
        memory.category == Category.OBJECT && (memory.aliases + memory.name).any {
            val name = normalized(it).objectName()
            name.removeSuffix("s") == intent.entity.removeSuffix("s") || oneEditApart(name, intent.entity)
        }
    }
}

internal fun matchesMemoryName(name: String, memory: Memory): Boolean =
    (memory.aliases + memory.name).any { normalized(it).objectName() == name }

private fun oneEditApart(a: String, b: String): Boolean {
    if (a.length == b.length) {
        val differences = a.indices.filter { a[it] != b[it] }
        return differences.size == 1 || differences.size == 2 && differences[1] == differences[0] + 1 &&
            a[differences[0]] == b[differences[1]] && a[differences[1]] == b[differences[0]]
    }
    if (kotlin.math.abs(a.length - b.length) != 1) return false
    val (shorter, longer) = if (a.length < b.length) a to b else b to a
    val index = shorter.indices.firstOrNull { shorter[it] != longer[it] } ?: shorter.length
    return longer.removeRange(index, index + 1) == shorter
}
