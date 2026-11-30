package com.lifeanchor.app

internal fun MainActivity.renderQuickMemory(destination: Screen = Screen.REMEMBER, preferVoice: Boolean = false) {
    if (!canEditRecord(destination)) return
    content.removeAllViews()
    with(content) {
        heading("Remember something")
        val speechAvailable = voice.canRecognize
        val type = action("Type something to remember", Tone.PRIMARY) {
            reviewQuickMemory(MemoryDraft("", ""), destination)
        }
        this@renderQuickMemory.dictation(this, "Say something to remember", type) { transcript ->
            reviewQuickMemory(proposeMemory(transcript), destination, transcript)
        }
        if (!speechAvailable && preferVoice) copy("Speaking is unavailable on this phone. You can type the memory.")
        action("Open detailed editor", Tone.SECONDARY) { renderMemoryEditor(null, destination) }
        action("Cancel") { navigate(destination) }
    }
}

internal fun MainActivity.reviewQuickMemory(draft: MemoryDraft, destination: Screen, transcript: String? = null) {
    if (!canEditRecord(destination)) return
    content.removeAllViews()
    with(content) {
        heading(if (transcript == null) "Add a quick memory" else "Check your memory")
        transcript?.let { transcriptPreview(it) }
        val name = field("What would you like to remember?", "For example, glasses", draft.name).limited(80)
        val detail = field("What should LifeAnchor tell you later?", initial = draft.detail, lines = 3).limited(480)
        dictateField(this, "Dictate what to remember", name)
        dictateField(this, "Dictate what LifeAnchor should say", detail)
        val feedback = status()
        listenControl("Listen to the draft") { detail.text.toString() }
        action("Save memory", Tone.PRIMARY) {
            val title = name.text.toString().trim()
            val answer = detail.text.toString().trim()
            if (title.isBlank() || answer.isBlank() || isMedication("$title $answer")) {
                feedback.text = "Enter a name and an everyday answer."
            } else saveLocalChange(feedback, destination) {
                store.saveMemory(Memory(newId(), draft.category ?: Category.OBJECT, title, answer, emptyList(),
                    null, System.currentTimeMillis(), recordedByYou = !destination.isFamily,
                    locationKnown = draft.category == Category.OBJECT && answer == draft.detail))
            }
        }
        action("Open detailed editor", Tone.SECONDARY) {
            renderMemoryEditor(null, destination, draft.copy(name = name.text.toString(), detail = detail.text.toString()))
        }
        action("Cancel") { navigate(destination) }
    }
}

internal fun MainActivity.renderLocationUpdate(previous: Memory, proposal: String, destination: Screen) {
    if (!canEditRecord(destination, previous.recordedByYou)) return
    content.removeAllViews()
    with(content) {
        heading("Update location")
        card {
            eyebrow(previous.name)
            copy(if (previous.hasLocation()) "Last recorded location: ${previous.detail}" else "Saved detail: ${previous.detail}")
            eyebrow("${previous.author} · ${regionalTimestamp(previous.recordedAt)}")
        }
        val location = field("New location", "For example, in the kitchen drawer", proposal, lines = 2).limited(480)
        val feedback = status()
        this@renderLocationUpdate.dictateField(this, "Say the new location", location) { transcript ->
            val draft = proposeMemory(transcript)
            if (draft.category == Category.OBJECT && normalized(draft.name).objectName() != normalized(previous.name).objectName()) {
                feedback.text = "That sounds like a different object. Check the name before saving."
            } else location.setText(if (draft.category == Category.OBJECT) draft.detail else transcript)
        }
        action("Save location", Tone.PRIMARY) {
            val words = location.text.toString().trim()
            if (words.isBlank() || isMedication(words)) feedback.text = "Enter an everyday location."
            else saveLocalChange(feedback, destination, previous.recordedByYou) {
                store.updateLocation(previous, words, previous.recordedByYou)
            }
        }
        if (!previous.locationOutdated) action("Mark location outdated", Tone.SECONDARY) {
            confirmAction("Mark this location outdated?", "The old location stays in this record until you have a new one.",
                "Mark outdated", "Keep location") {
                saveLocalChange(feedback, destination, previous.recordedByYou) { store.markLocationOutdated(previous) }
            }
        }
        action("Cancel") { navigate(destination) }
        val history = store.locationHistory(previous.id)
        if (history.isNotEmpty()) card {
            heading("Previous locations")
            history.take(5).forEach { (detail, source) ->
                copy(detail)
                eyebrow("${source.name} · ${regionalTimestamp(source.at)}")
            }
        }
    }
}
