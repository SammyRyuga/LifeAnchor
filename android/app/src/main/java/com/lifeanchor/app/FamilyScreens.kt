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
    val eventsToday = localEvents()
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
        action("Family space access", Tone.SECONDARY) { openFamilyAccess() }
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
                    action("View all activities", Tone.SECONDARY) { navigate(Screen.FAMILY_EVENTS) }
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
        heading(if (setup && !store.allowsDeviceUnlock) "Protect Family space" else "Unlock Family space")
        gap()
        val feedback = status()
        copy("Use your phone’s screen lock to protect caregiver records and settings.")
        if (!store.hasPin || store.allowsDeviceUnlock) deviceUnlockControl(this, feedback)
        if (setup && store.allowsDeviceUnlock) {
            action("Back to Home") { navigate(Screen.HOME) }
            return@apply
        }
        val name = if (setup) field("Your name", "Name shown on records you save").limited(40) else null
        val password = store.usesPassword
        val pin = secretField(if (setup) "Six-digit LifeAnchor PIN" else "Family passcode", password)
        val repeated = if (setup) secretField("Confirm PIN", false) else null
        gap(5)
        lateinit var unlock: android.widget.Button
        unlock = action(if (setup) "Set a LifeAnchor PIN" else "Unlock", if (setup) Tone.SECONDARY else Tone.PRIMARY) {
            val value = pin.text.toString()
            val author = name?.text?.toString()?.trim().orEmpty()
            if (setup && author.isEmpty()) {
                feedback.text = "Enter the name to show on records you save."
                name?.requestFocus()
                return@action
            }
            if (!validFamilySecret(value, password)) {
                feedback.text = if (password) "Enter at least eight characters, including letters and numbers." else "Enter six digits."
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
                val check = runCatching {
                    if (setup) {
                        profile.setPin(value, author)
                        true
                    } else profile.checkPin(value)
                }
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
        action("Back to Home") { navigate(Screen.HOME) }
    }
}

internal fun LinearLayout.secretField(label: String, password: Boolean): EditText =
    field(label, inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        else InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD).apply {
        transformationMethod = PasswordTransformationMethod.getInstance()
        isSaveEnabled = false
        filters = arrayOf(android.text.InputFilter.LengthFilter(if (password) 64 else 6))
    }

fun MainActivity.renderFamilyMemories() {
    val memories = store.memories().filterNot { it.recordedByYou }.sortedByDescending { it.recordedAt }
    content.apply {
        eyebrow("Family space")
        heading("Manage memories")
        gap()
        copy("Save a clear answer about a person, object, or place.")
        action("Add a memory", Tone.PRIMARY) { renderMemoryEditor(null) }
        action("Say something to remember") { renderQuickMemory(Screen.FAMILY_MEMORY, preferVoice = true) }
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
                eyebrow("${memory.author} · ${regionalTimestamp(memory.recordedAt)}")
                memory.expires?.let {
                    val date = runCatching { displayDate(LocalDate.parse(it)) }.getOrDefault(it)
                    val label = if (it < today().toString()) "Expired on $date" else "Available through $date"
                    copy(label)
                }
                action("Edit ${memory.name}") { renderMemoryEditor(memory) }
                if (memory.category == Category.OBJECT) action("Update location") {
                    renderLocationUpdate(memory, "", Screen.FAMILY_MEMORY)
                }
            }
        }
    }
}

internal fun MainActivity.renderMemoryEditor(memory: Memory?, destination: Screen = Screen.FAMILY_MEMORY, draft: MemoryDraft? = null) {
    if (!canEditRecord(destination, memory?.recordedByYou)) return
    content.removeAllViews()
    content.apply {
        eyebrow(if (destination == Screen.REMEMBER) "Remember" else "Manage memories")
        heading(if (memory == null) "Add a memory" else "Edit memory")
        gap()
        copy("Write the answer as it should be read aloud.")
        val startingCategory = memory?.category ?: draft?.category ?: Category.OBJECT
        val examples = memoryExamples(startingCategory)
        lateinit var name: EditText
        lateinit var detail: EditText
        lateinit var aliases: EditText
        val category = choice("Category", Category.entries.map { it.label }, startingCategory.ordinal) { index ->
            val hints = memoryExamples(Category.entries[index])
            name.hint = hints.name
            detail.hint = hints.answer
            aliases.hint = hints.alias
        }
        name = field("Name", examples.name, memory?.name ?: draft?.name.orEmpty()).limited(80)
        this@renderMemoryEditor.dictateField(this, "Dictate name", name) { transcript ->
            name.setText(transcript)
            name.requestFocus()
        }
        detail = field("Answer to read aloud", examples.answer, memory?.detail ?: draft?.detail.orEmpty(), lines = 3).limited(480)
        this@renderMemoryEditor.dictateField(this, "Dictate answer", detail) { transcript ->
            detail.setText(transcript)
            detail.requestFocus()
        }
        aliases = field("Other ways to ask (Optional)", examples.alias,
            memory?.aliases?.joinToString(", ").orEmpty()).limited(240)
        this@renderMemoryEditor.dictateField(this, "Dictate other ways to ask", aliases) { transcript ->
            aliases.setText(transcript)
            aliases.requestFocus()
        }
        val expires = dateField("Available through (Optional)", memory?.expires.orEmpty())
        val feedback = status()
        gap(5)
        action("Save memory", Tone.PRIMARY) {
            val title = name.text.toString().trim()
            val words = detail.text.toString().trim()
            val endText = expires.text.toString().trim()
            val end = readDate(endText)?.toString()
            val otherNames = aliases.text.toString().split(',', '،', '，').map(String::trim)
                .filter(String::isNotEmpty).distinctBy(::normalized)
            when {
                title.isBlank() || words.isBlank() -> feedback.text = "Enter a name and the answer to read aloud."
                (listOf(title, words) + otherNames).any(::isMedication) ->
                    feedback.text = "Save an everyday, non-medical memory."
                endText.isNotEmpty() && end == null -> feedback.text = "Choose a date or leave it empty."
                else -> saveLocalChange(feedback, destination, memory?.recordedByYou) {
                    store.saveMemory(Memory(memory?.id ?: newId(), Category.entries[category.selectedItemPosition],
                        title, words, otherNames, end, System.currentTimeMillis(),
                        recordedByYou = !destination.isFamily,
                        locationKnown = memory?.locationKnown == true && words == memory.detail,
                        locationOutdated = memory?.locationOutdated == true && words == memory.detail))
                }
            }
        }
        action("Cancel") { navigate(destination) }
        if (memory != null) {
            action("Delete memory", Tone.DESTRUCTIVE) {
                confirmDelete(memory.name, "memory", memory.id, destination, feedback, memory.recordedByYou)
            }
        }
    }
}

internal fun MainActivity.renderActivityLog(destination: Screen) {
    val personal = !destination.isFamily
    val events = localEvents().filter { it.recordedByYou == personal }
        .sortedWith(compareByDescending<DayEvent> { it.day }.thenBy { it.time })
    content.apply {
        eyebrow(if (personal) "My day" else "Family space")
        heading("Record activities")
        gap()
        copy("Save completed activities and upcoming appointments.")
        val add = action("Add an activity or appointment", Tone.PRIMARY) { renderEventEditor(null, destination) }
        dictation(this, "Dictate an activity", add) { renderActivityReview(it, destination) }
        if (events.isEmpty()) {
            card {
                illustratedHeading("No activities yet", R.drawable.illustration_calendar)
                gap(UiSpace.XS)
                supporting("Saved activities and appointments appear here.")
            }
        }
        for (event in events) {
            card {
                heading(event.title)
                gap(5)
                copy(eventSummary(event))
                eyebrow(runCatching { displayDate(LocalDate.parse(event.day)) }.getOrDefault(event.day))
                eyebrow(if (event.recordedByYou) "Recorded by you" else "Reported by ${event.author}")
                action("Edit ${event.title}") { renderEventEditor(event, destination) }
            }
        }
    }
}

private fun MainActivity.eventSummary(event: DayEvent): String =
    if (event.type == EventType.APPOINTMENT) "Scheduled for ${displayTime(event.time)}"
    else "Activity time entered as ${displayTime(event.time)}"

private fun MainActivity.renderEventEditor(event: DayEvent?, destination: Screen, initialTitle: String = "") {
    if (!canEditRecord(destination, event?.recordedByYou)) return
    voice.cancelPendingPermission()
    voice.cancelListening()
    content.removeAllViews()
    content.apply {
        eyebrow("Activities")
        heading(if (event == null) "Add an activity" else "Edit activity")
        val types = EventType.entries
        val type = choice("Type", types.map { it.label }, event?.type?.ordinal ?: EventType.ACTIVITY.ordinal)
        val title = field("Title", "For example, Morning walk", event?.title ?: initialTitle).limited(120)
        dictateField(this, "Dictate activity title", title)
        val date = dateField("Date", event?.day ?: today().toString())
        val time = timeField("Time", event?.time.orEmpty())
        val feedback = status()
        gap(5)
        action("Save activity", Tone.PRIMARY) {
            val kind = types[type.selectedItemPosition]
            val label = title.text.toString().trim().ifEmpty { kind.label }
            val updated = DayEvent(event?.id ?: newId(), kind, label, readDate(date.text.toString())?.toString().orEmpty(),
                readTime(time.text.toString())?.toString().orEmpty(), System.currentTimeMillis(), zone = localZone.id,
                recordedByYou = !destination.isFamily)
            val error = eventError(updated, today(), now())
            if (error != null) feedback.text = when {
                updated.day.isBlank() -> "Choose a valid date."
                updated.time.isBlank() -> "Choose a valid time."
                else -> error
            }
            else saveLocalChange(feedback, destination, event?.recordedByYou) { store.saveEvent(updated) }
        }
        action("Cancel") { navigate(destination) }
        if (event != null) {
            action("Delete activity", Tone.DESTRUCTIVE) {
                confirmDelete(event.title, "event", event.id, destination, feedback, event.recordedByYou)
            }
        }
    }
}

private data class ReviewEntry(
    val id: String, val type: TypeChoice, val title: EditText, val day: EditText, val time: EditText,
)

internal fun MainActivity.renderActivityReview(words: String, destination: Screen) {
    if (!canEditRecord(destination)) return
    val drafts = activityDrafts(words, today()).take(6)
    val types = EventType.entries
    content.removeAllViews()
    content.apply {
        eyebrow("Activities · Draft")
        heading("Review dictation")
        gap()
        transcriptPreview(words)
        listenControl("Listen to what I said") { words }
        if (drafts.isEmpty()) {
            card {
                heading("No activity to save")
                copy("Try naming a meal or an appointment. You can also add it by hand.")
            }
            action("Enter details by hand", Tone.PRIMARY) {
                renderEventEditor(null, destination, words.take(120).takeUnless(::isMedication).orEmpty())
            }
            action("Back to activities") { navigate(destination) }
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
                dictateField(this, "Dictate activity title", title)
                val day = dateField("Date", draft.day?.toString().orEmpty())
                val time = timeField("Time", draft.time)
                entry = ReviewEntry(newId(), type, title, day, time)
            }
            entry
        }
        val feedback = status()
        gap(5)
        action(if (entries.size == 1) "Save reviewed activity" else "Save reviewed activities", Tone.PRIMARY) {
            val reviewed = entries.map { row ->
                DayEvent(row.id, types[row.type.selectedItemPosition], row.title.text.toString().trim(),
                    readDate(row.day.text.toString())?.toString().orEmpty(), readTime(row.time.text.toString())?.toString().orEmpty(),
                    System.currentTimeMillis(), zone = localZone.id, recordedByYou = !destination.isFamily)
            }
            val invalid = reviewed.firstNotNullOfOrNull { event ->
                eventError(event, today(), now())?.let { error -> "${event.title.ifBlank { event.type.label }}. $error" }
            }
            if (invalid != null) feedback.text = invalid
            else saveLocalChange(feedback, destination) {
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
        action("Discard draft", Tone.DESTRUCTIVE) { navigate(destination) }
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
        renderRequestCards(this, requests, { renderFamilyReply(it) })
    }
}

fun renderRequestCards(host: LinearLayout, requests: List<Question>, review: ((Question) -> Unit)?,
    listenToReplies: Boolean = false) {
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
                val reply = when {
                    request.unconfirmed -> "Couldn’t confirm."
                    request.lunchTime != null -> "Lunch at ${timeLabel(request.lunchTime)}."
                    else -> request.reply.orEmpty()
                }
                copy(reply)
                eyebrow("Reported by ${request.author}")
                copy(timestamp(replyAt))
                if (listenToReplies) listenControl("Listen to reply") {
                    "$reply. Reported by ${request.author}. ${timestamp(replyAt)}."
                }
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
            field("Answer to read aloud", "Write a short, confirmed answer.", lines = 3).limited(480).also {
                dictateField(this, "Dictate reply", it)
            }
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
            val typed = reply.text.toString().trim()
            val input = if (lunch) readTime(typed)?.toString() ?: typed else typed
            val at = System.currentTimeMillis()
            val questionNow = java.time.ZonedDateTime.now(if (connected) MainActivity.HOUSEHOLD_ZONE else localZone)
            val error = when {
                unconfirmed -> null
                lunch -> eventError(DayEvent(newId(), EventType.LUNCH, "Lunch", current.day, input, at, zone = questionNow.zone.id),
                    questionNow.toLocalDate(), questionNow.toLocalTime())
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
                saveLocalChange(feedback, inbox) {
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
        action("Cancel") { navigate(inbox) }
    }
}

private class TypeChoice(var selectedItemPosition: Int)

private fun LinearLayout.choice(label: String, entries: List<String>, initial: Int, onChange: (Int) -> Unit = {}): TypeChoice {
    val activity = context as MainActivity
    val choice = TypeChoice(initial)
    gap(10)
    val inputId = View.generateViewId()
    eyebrow(label).labelFor = inputId
    lateinit var button: Button
    button = action(entries[initial], Tone.BLUE) {
        activity.openPanel("Choose ${label.lowercase()}") { dialog ->
            entries.forEachIndexed { index, entry ->
                val selected = index == choice.selectedItemPosition
                action(entry, if (selected) Tone.PRIMARY else Tone.SECONDARY) {
                    choice.selectedItemPosition = index
                    button.text = entry
                    onChange(index)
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
    val example = activity.displayDate(LocalDate.of(2026, 11, 29))
    val shown = runCatching { LocalDate.parse(initial) }.getOrNull()?.let(activity::displayDate).orEmpty()
    val value = field(label, example, shown, inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE)
    accessoryRow(value).iconAction("Choose date", R.drawable.ic_context_date) {
        val date = activity.readDate(value.text.toString()) ?: activity.today()
        activity.chooseDate(date) { value.setText(activity.displayDate(it)) }
    }
    return value
}

private fun LinearLayout.timeField(label: String, initial: String): EditText {
    val activity = context as MainActivity
    val value = field(label, activity.displayTime("16:00"), activity.displayTime(initial),
        inputType = InputType.TYPE_CLASS_TEXT)
    accessoryRow(value).iconAction("Choose time", R.drawable.ic_context_time) {
        val time = activity.readTime(value.text.toString()) ?: activity.now()
        activity.chooseTime(time) { value.setText(activity.displayTime(it.toString())) }
    }
    return value
}

internal fun EditText.limited(length: Int) = apply { filters = arrayOf(android.text.InputFilter.LengthFilter(length)) }

internal fun MainActivity.canEditRecord(destination: Screen, recordedByYou: Boolean? = null): Boolean =
    store.space == LocalSpace.current(this) && (!destination.isFamily || familyUnlocked) &&
        (recordedByYou == null || recordedByYou == !destination.isFamily)

internal fun MainActivity.saveLocalChange(
    feedback: android.widget.TextView, screen: Screen, recordedByYou: Boolean? = null, save: () -> Unit,
) {
    if (!canEditRecord(screen, recordedByYou)) {
        feedback.text = "This record can’t be edited here."
        return
    }
    runCatching(save).onSuccess { navigate(screen) }
        .onFailure { feedback.text = "Couldn’t save your changes. Please try again." }
}

private fun MainActivity.confirmDelete(
    name: String, kind: String, id: String, screen: Screen, feedback: android.widget.TextView, recordedByYou: Boolean,
) {
    confirmAction("Delete $name?", "This will remove the saved record from this phone.", "Delete", "Cancel", acceptTone = Tone.DESTRUCTIVE) {
        saveLocalChange(feedback, screen, recordedByYou) { store.delete(kind, id) }
    }
}
