package com.lifeanchor.app

internal data class MemoryDraft(val name: String, val detail: String, val category: Category? = null)

internal fun proposeMemory(transcript: String): MemoryDraft {
    val spoken = transcript.trim().trimEnd('.', '!', '।')
    if (Regex("(?i)\\b(?:not|never|maybe|might|don.t|didn.t)\\b|नहीं|शायद").containsMatchIn(spoken) || isMedication(spoken)) {
        return MemoryDraft("", spoken)
    }
    val objectDraft = Regex("(?i)^(?:my (.+?) (?:is|are|was|were)(?: now)? |i (?:kept|left|put|moved) my (.+?) )((?:in|on|at|to|under|beside|behind|near|next to) .+)$")
        .matchEntire(spoken)
    if (objectDraft != null) {
        val name = objectDraft.groupValues.drop(1).take(2).first(String::isNotBlank)
        val location = objectDraft.groupValues[3].replace(Regex("^to ", RegexOption.IGNORE_CASE), "")
        return MemoryDraft(name.replaceFirstChar(Char::uppercase), location, Category.OBJECT)
    }
    val person = Regex("(?i)^(.+?) is my (.+)$").matchEntire(spoken)
    if (person != null) {
        val (name, relation) = person.destructured
        return MemoryDraft(name, "$name is your $relation.", Category.PERSON)
    }
    val place = Regex("(?i)^(?:the )?(.+?) is (?:next to|near|opposite|across from) .+$").matchEntire(spoken)
    return if (place != null) MemoryDraft(place.groupValues[1].replaceFirstChar(Char::uppercase), "$spoken.", Category.PLACE)
        else MemoryDraft("", spoken)
}

internal data class MemoryExamples(val name: String, val answer: String, val alias: String)

internal fun memoryExamples(category: Category): MemoryExamples = when (category) {
    Category.OBJECT -> MemoryExamples("For example, Glasses", "Your glasses are on the bedside table.", "For example, spectacles")
    Category.PERSON -> MemoryExamples("For example, Ryan or Sammy", "Ryan is your grandson.", "For example, Ryan Kumar")
    Category.PLACE -> MemoryExamples("For example, Community centre", "The community centre is next to the park.", "For example, community hall")
}
