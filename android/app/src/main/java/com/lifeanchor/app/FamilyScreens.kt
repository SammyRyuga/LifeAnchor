package com.lifeanchor.app

import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import java.time.LocalDate
import java.util.Locale

fun MainActivity.renderFamily() {
    val pending = store.questions().filter { it.replyAt == null }
    val latestQuestion = pending.maxByOrNull { it.askedAt }
    val eventsToday = store.events()
        .filter { it.day == today().toString() }
        .sortedBy { it.time }
    content.apply {
        eyebrow(store.helperName)
        heading("Family space")
        gap()
        copy("Answer shared questions and save details that can be looked up later.")
        card {
            eyebrow("Shared requests")
            heading(when (pending.size) {
                0 -> "You’re all caught up"
                1 -> "One question waiting"
                else -> "${pending.size} questions waiting"
            })
            gap(5)
            copy(latestQuestion?.text ?: "Shared questions will appear here.")
            action("Answer requests", Tone.PRIMARY) { navigate(Screen.FAMILY_INBOX) }
        }
        gap(20)
        eyebrow("Saved details")
        action("Manage memories", Tone.LAVENDER) { navigate(Screen.FAMILY_MEMORY) }
        action("Record activities", Tone.BLUE) { navigate(Screen.FAMILY_EVENTS) }
        action("Teach a routine") { navigate(Screen.FAMILY_GUIDES) }
        gap(8)
        card {
            heading("Today’s overview")
            if (eventsToday.isEmpty()) {
                gap(5)
                copy("No activities or appointments recorded today.")
            } else {
                for (event in eventsToday.take(3)) {
                    gap(8)
                    copy(event.title)
                    eyebrow(eventSummary(event))
                }
                if (eventsToday.size > 3) {
                    action("View all activities", Tone.TEXT) { navigate(Screen.FAMILY_EVENTS) }
                }
            }
        }
    }
}

fun MainActivity.renderFamilyLock() {
    val setup = !store.hasPin
    val form = content
    form.apply {
        eyebrow("Family space")
        heading(if (setup) "Set a family passcode" else "Unlock family space")
        gap()
        copy(if (setup) "Choose a six-digit passcode for saving and editing records on this phone."
            else "Enter your six-digit family passcode to update records.")
        val name = if (setup) field("Your name", "Name shown on records you save").limited(40) else null
        val pin = pinField("Family passcode")
        val repeated = if (setup) pinField("Confirm passcode") else null
        val feedback = status()
        gap(5)
        lateinit var unlock: android.widget.Button
        unlock = action(if (setup) "Set passcode and continue" else "Unlock", Tone.PRIMARY) {
            val value = pin.text.toString()
            val author = name?.text?.toString()?.trim().orEmpty()
            if (setup && author.isEmpty()) {
                feedback.text = "Enter the name to show on records you save."
                name?.requestFocus()
                return@action
            }
            if (value.length != 6 || value.any { it !in '0'..'9' }) {
                feedback.text = "Enter six digits."
                pin.requestFocus()
                return@action
            }
            if (repeated != null && value != repeated.text.toString()) {
                feedback.text = "The passcodes do not match."
                repeated.requestFocus()
                return@action
            }
            if (!setup && System.currentTimeMillis() < store.lockedUntil) {
                feedback.text = "Too many attempts. Try again in a moment."
                return@action
            }
            unlock.isEnabled = false
            feedback.text = if (setup) "Setting passcode…" else "Checking passcode…"
            val profile = store
            Thread {
                val check = runCatching { if (setup) { profile.setPin(value, author); true } else profile.checkPin(value) }
                runOnUiThread {
                    if (isFinishing || isDestroyed || store !== profile || !form.isAttachedToWindow) return@runOnUiThread
                    unlock.isEnabled = true
                    when {
                        check.getOrNull() == true -> {
                            pin.text.clear()
                            repeated?.text?.clear()
                            familyUnlocked = true
                            navigate(Screen.FAMILY)
                        }
                        check.isFailure -> feedback.text = "The passcode couldn’t be checked. Try again."
                        System.currentTimeMillis() < store.lockedUntil ->
                            feedback.text = "Too many attempts. Try again in a moment."
                        else -> {
                            feedback.text = "That passcode didn’t match."
                            pin.text.clear()
                            pin.requestFocus()
                        }
                    }
                }
            }.start()
        }
        action("Back to Home", Tone.TEXT) { navigate(Screen.HOME) }
    }
}

private fun LinearLayout.pinField(label: String): EditText =
    field(label, inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD).apply {
        transformationMethod = PasswordTransformationMethod.getInstance()
        isSaveEnabled = false
        filters = arrayOf(android.text.InputFilter.LengthFilter(6))
    }

fun MainActivity.renderFamilyMemories() {
    val memories = store.memories().sortedByDescending { it.recordedAt }
    content.apply {
        eyebrow("Family space")
        heading("Manage memories")
        gap()
        copy("Save a clear answer about a person, object, or place.")
        action("Add a memory", Tone.PRIMARY) { renderMemoryEditor(null) }
        if (memories.isEmpty()) {
            card {
                heading("No memories yet")
                copy("Add a familiar object or a person to get started.")
            }
        }
        for (memory in memories) {
            card {
                eyebrow(memory.category.label)
                heading(memory.name)
                gap(5)
                copy(memory.detail)
                gap(5)
                eyebrow("${memory.author} · ${timestamp(memory.recordedAt)}")
                memory.expires?.let {
                    val label = if (it < today().toString()) "Expired on $it" else "Available through $it"
                    copy(label)
                }
                action("Edit ${memory.name}") { renderMemoryEditor(memory) }
            }
        }
    }
}

internal fun MainActivity.renderMemoryEditor(memory: Memory?, destination: Screen = Screen.FAMILY_MEMORY) {
    content.removeAllViews()
    content.apply {
        eyebrow(if (destination == Screen.REMEMBER) "Remember" else "Manage memories")
        heading(if (memory == null) "Add a memory" else "Edit memory")
        gap()
        copy("Write the answer as it should be read aloud.")
        val category = choice("Category", Category.entries.map { it.label }, memory?.category?.ordinal ?: 0)
        val name = field("Name", "For example, glasses", memory?.name.orEmpty()).limited(80)
        val detail = field("Answer to read aloud", initial = memory?.detail.orEmpty(), lines = 3).limited(480)
        val aliases = field("Other ways to ask · optional", "Separate names with commas",
            memory?.aliases?.joinToString(", ").orEmpty()).limited(240)
        val expires = dateField("Available through · optional", memory?.expires.orEmpty())
        val feedback = status()
        gap(5)
        action("Save memory", Tone.PRIMARY) {
            val title = name.text.toString().trim()
            val words = detail.text.toString().trim()
            val end = expires.text.toString().trim()
            val otherNames = aliases.text.toString().split(',', '،', '，').map(String::trim)
                .filter(String::isNotEmpty).distinctBy(::normalized)
            when {
                title.isBlank() || words.isBlank() -> feedback.text = "Enter a name and the answer to read aloud."
                (listOf(title, words) + otherNames).any(::isMedication) ->
                    feedback.text = "Save an everyday, non-medical memory."
                end.isNotEmpty() && runCatching { LocalDate.parse(end) }.isFailure ->
                    feedback.text = "Enter a date as YYYY-MM-DD, or leave it empty."
                else -> saveFamilyChange(feedback, destination) {
                    store.saveMemory(Memory(memory?.id ?: newId(), Category.entries[category.selectedItemPosition],
                        title, words, otherNames, end.ifEmpty { null }, System.currentTimeMillis(),
                        recordedByYou = destination == Screen.REMEMBER))
                }
            }
        }
        action("Cancel", Tone.TEXT) { navigate(destination) }
        if (memory != null) {
            action("Delete memory", Tone.TEXT) {
                confirmDelete(memory.name, "memory", memory.id, Screen.FAMILY_MEMORY, feedback)
            }
        }
    }
}

fun MainActivity.renderFamilyEvents() {
    val owner = content
    val events = store.events().sortedWith(compareByDescending<DayEvent> { it.day }.thenBy { it.time })
    owner.apply {
        eyebrow("Family space")
        heading("Record activities")
        gap()
        copy("Save completed activities and upcoming appointments.")
        action("Add an activity or appointment", Tone.PRIMARY) { renderEventEditor(null) }
        lateinit var dictate: android.widget.Button
        val feedback = status()
        dictate = action("Dictate an activity") {
            if (voice.listening) {
                voice.cancelListening()
                dictate.text = "Dictate an activity"
                feedback.text = "Dictation cancelled."
            } else {
                voice.listen(
                    store.language,
                    store.speechMode,
                    { message ->
                        if (!dictate.isAttachedToWindow) return@listen
                        feedback.text = message
                        dictate.text = if (voice.listening) "Cancel dictation" else "Dictate an activity"
                    },
                    result = { words, _ -> if (dictate.isAttachedToWindow) renderActivityReview(words) },
                )
            }
        }
        if (events.isEmpty()) {
            card {
                heading("No activities yet")
                copy("Saved activities and appointments appear here.")
            }
        }
        for (event in events) {
            card {
                heading(event.title)
                gap(5)
                copy(eventSummary(event))
                eyebrow(event.day)
                action("Edit ${event.title}") { renderEventEditor(event) }
            }
        }
    }
}

private fun eventSummary(event: DayEvent): String =
    if (event.type == EventType.APPOINTMENT) "Scheduled for ${timeLabel(event.time)} IST"
    else "Activity time entered as ${timeLabel(event.time)} IST"

private fun MainActivity.renderEventEditor(event: DayEvent?) {
    voice.cancelListening()
    content.removeAllViews()
    content.apply {
        eyebrow("Activities")
        heading(if (event == null) "Add an activity" else "Edit activity")
        val types = EventType.entries
        val type = choice("Type", types.map { it.label }, event?.type?.ordinal ?: EventType.ACTIVITY.ordinal)
        val title = field("Title", "For example, Morning walk", event?.title.orEmpty()).limited(120)
        val date = dateField("Date · IST", event?.day ?: today().toString())
        val time = timeField("Time · IST", event?.time.orEmpty())
        val feedback = status()
        gap(5)
        action("Save activity", Tone.PRIMARY) {
            val kind = types[type.selectedItemPosition]
            val label = title.text.toString().trim().ifEmpty { kind.label }
            val updated = DayEvent(event?.id ?: newId(), kind, label, date.text.toString().trim(),
                time.text.toString().trim(), System.currentTimeMillis())
            val error = eventError(updated, today(), now())
            if (error != null) feedback.text = error
            else saveFamilyChange(feedback, Screen.FAMILY_EVENTS) { store.saveEvent(updated) }
        }
        action("Cancel", Tone.TEXT) { navigate(Screen.FAMILY_EVENTS) }
        if (event != null) {
            action("Delete activity", Tone.TEXT) {
                confirmDelete(event.title, "event", event.id, Screen.FAMILY_EVENTS, feedback)
            }
        }
    }
}

private data class ReviewEntry(
    val id: String, val type: TypeChoice, val title: EditText, val day: EditText, val time: EditText,
)

private fun MainActivity.renderActivityReview(words: String) {
    val drafts = activityDrafts(words).take(6)
    val types = EventType.entries
    content.removeAllViews()
    content.apply {
        eyebrow("Activities · Draft")
        heading("Review dictation")
        gap()
        copy(words)
        if (drafts.isEmpty()) {
            card {
                heading("No activity to save")
                copy("Try naming a meal or an appointment. You can also add it by hand.")
            }
            action("Add an activity", Tone.PRIMARY) { renderEventEditor(null) }
            action("Back to activities", Tone.TEXT) { navigate(Screen.FAMILY_EVENTS) }
            return
        }
        gap(5)
        copy("Check each date and time before saving. Add an exact time if your words could mean AM or PM.")
        val entries = drafts.map { draft ->
            lateinit var entry: ReviewEntry
            card {
                heading(draft.type.label)
                val type = choice("Type", types.map { it.label }, draft.type.ordinal)
                val title = field("Title", initial = draft.title).limited(120)
                val day = dateField("Date · IST", today().toString())
                val time = timeField("Time · IST", draft.time)
                entry = ReviewEntry(newId(), type, title, day, time)
            }
            entry
        }
        val feedback = status()
        gap(5)
        action(if (entries.size == 1) "Save reviewed activity" else "Save reviewed activities", Tone.PRIMARY) {
            val reviewed = entries.map { row ->
                DayEvent(row.id, types[row.type.selectedItemPosition], row.title.text.toString().trim(),
                    row.day.text.toString().trim(), row.time.text.toString().trim(), System.currentTimeMillis())
            }
            val invalid = reviewed.firstNotNullOfOrNull { event ->
                eventError(event, today(), now())?.let { error -> "${event.title.ifBlank { event.type.label }}. $error" }
            }
            if (invalid != null) feedback.text = invalid
            else saveFamilyChange(feedback, Screen.FAMILY_EVENTS) {
                val database = store.writableDatabase
                database.beginTransaction()
                try {
                    reviewed.forEach(store::saveEvent)
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
            }
        }
        action("Discard draft", Tone.TEXT) { navigate(Screen.FAMILY_EVENTS) }
    }
}

fun MainActivity.renderFamilyInbox() {
    val requests = store.questions().sortedByDescending { it.askedAt }
    content.apply {
        eyebrow("Family space")
        heading("Answer requests")
        gap()
        copy("Only questions someone chose to share appear here.")
        if (requests.isEmpty()) {
            card {
                heading("No requests yet")
                copy("Shared questions will appear here.")
            }
        }
        renderRequestCards(this, requests) { renderFamilyReply(it) }
    }
}

fun renderRequestCards(host: LinearLayout, requests: List<Question>, review: ((Question) -> Unit)?) {
    for (request in requests.sortedBy { it.replyAt != null }) {
        host.card {
            eyebrow(if (request.replyAt == null) "Awaiting reply" else "Reply saved")
            heading(request.text)
            copy("Asked ${timestamp(request.askedAt)}")
            gap(5)
            val replyAt = request.replyAt
            if (replyAt == null && review != null) {
                action("Review and reply", Tone.PRIMARY) { review(request) }
            } else if (replyAt != null) {
                copy(when {
                    request.unconfirmed -> "Couldn’t confirm."
                    request.lunchTime != null -> "Lunch at ${timeLabel(request.lunchTime)}."
                    else -> request.reply.orEmpty()
                })
                eyebrow("Reported by ${request.author}")
                copy(timestamp(replyAt))
            }
        }
    }
}

fun MainActivity.renderFamilyReply(request: Question, connected: Boolean = false) {
    val lunch = request.key == LUNCH_KEY
    val inbox = if (connected) Screen.SHARED_LUNCH else Screen.FAMILY_INBOX
    content.removeAllViews()
    content.apply {
        eyebrow("Shared question")
        heading(request.text)
        gap()
        copy("Asked ${timestamp(request.askedAt)}")
        val reply = if (lunch) {
            gap(8)
            copy("Only enter a lunch time if you can confirm it.")
            timeField("Confirmed lunch time · IST", "")
        } else {
            field("Answer to read aloud", "Write a short, confirmed answer.", lines = 3).limited(480)
        }
        val feedback = status()
        gap(5)
        lateinit var saveButton: Button
        lateinit var unsureButton: Button
        fun save(unconfirmed: Boolean) {
            val current = if (connected) request else store.questions().firstOrNull { it.id == request.id }
            if (current == null || current.replyAt != null) {
                feedback.text = "This request is no longer waiting for a reply."
                return
            }
            val input = reply.text.toString().trim()
            val at = System.currentTimeMillis()
            val error = when {
                unconfirmed -> null
                lunch -> eventError(DayEvent(newId(), EventType.LUNCH, "Lunch", current.day, input, at), today(), now())
                input.isBlank() -> "Enter a confirmed answer or choose I can’t confirm."
                isMedication(input) -> "Use this space for everyday, non-medical information."
                else -> null
            }
            if (error != null) {
                feedback.text = error
                return
            }
            if (connected) {
                val time = if (lunch && !unconfirmed) checkNotNull(timeOrNull(input)) else null
                val message = input.takeUnless { unconfirmed || lunch }
                saveButton.isEnabled = false
                unsureButton.isEnabled = false
                feedback.text = "Saving your reply…"
                cloudWork(feedback, { cloud.reply(current, time, message) }) { result ->
                    saveButton.isEnabled = true
                    unsureButton.isEnabled = true
                    result.onSuccess { navigate(inbox) }.onFailure { feedback.text = cloudFeedback(it) }
                }
            } else {
                saveFamilyChange(feedback, inbox) {
                    store.saveQuestion(current.copy(
                        reply = input.takeUnless { unconfirmed || lunch }, replyAt = at,
                        author = store.helperName,
                        lunchTime = input.takeIf { lunch && !unconfirmed }, unconfirmed = unconfirmed,
                    ))
                }
            }
        }
        saveButton = action("Save reply", Tone.PRIMARY) { save(unconfirmed = false) }
        unsureButton = action("I can’t confirm") { save(unconfirmed = true) }
        action("Cancel", Tone.TEXT) { navigate(inbox) }
    }
}

private class TypeChoice(var selectedItemPosition: Int)

private fun LinearLayout.choice(label: String, entries: List<String>, initial: Int): TypeChoice {
    val activity = context as MainActivity
    val choice = TypeChoice(initial)
    gap(10)
    val inputId = View.generateViewId()
    eyebrow(label).labelFor = inputId
    lateinit var button: Button
    button = action(entries[initial], Tone.BLUE) {
        activity.openPanel("Choose an activity type") { dialog ->
            entries.forEachIndexed { index, entry ->
                val selected = index == choice.selectedItemPosition
                action(entry, if (selected) Tone.PRIMARY else Tone.SECONDARY) {
                    choice.selectedItemPosition = index
                    button.text = entry
                    dialog.dismiss()
                }.isSelected = selected
            }
            action("Cancel") { dialog.cancel() }
        }
    }
    button.id = inputId
    return choice
}

private fun LinearLayout.dateField(label: String, initial: String): EditText {
    val activity = context as MainActivity
    val value = field(label, "YYYY-MM-DD", initial, inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE)
    action("Choose date", Tone.TEXT) {
        val date = runCatching { LocalDate.parse(value.text.toString()) }.getOrElse { activity.today() }
        activity.chooseDate(date) { value.setText(it.toString()) }
    }
    return value
}

private fun LinearLayout.timeField(label: String, initial: String): EditText {
    val activity = context as MainActivity
    val value = field(label, "HH:MM in 24-hour format", initial,
        inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME)
    action("Choose time", Tone.TEXT) {
        val time = timeOrNull(value.text.toString()) ?: activity.now()
        activity.chooseTime(time) { value.setText("%02d:%02d".format(Locale.ROOT, it.hour, it.minute)) }
    }
    return value
}

private fun EditText.limited(length: Int) = apply { filters = arrayOf(android.text.InputFilter.LengthFilter(length)) }

private fun MainActivity.saveFamilyChange(feedback: android.widget.TextView, screen: Screen, save: () -> Unit) {
    if (screen.isFamily && !familyUnlocked) {
        navigate(Screen.FAMILY_LOCK)
        return
    }
    runCatching(save).onSuccess { navigate(screen) }
        .onFailure { feedback.text = "Couldn’t save your changes. Please try again." }
}

private fun MainActivity.confirmDelete(
    name: String, kind: String, id: String, screen: Screen, feedback: android.widget.TextView,
) {
    confirmAction("Delete $name?", "This will remove the saved record from this phone.", "Delete", "Cancel") {
        saveFamilyChange(feedback, screen) { store.delete(kind, id) }
    }
}
