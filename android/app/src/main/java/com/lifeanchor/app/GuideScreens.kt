package com.lifeanchor.app

import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.TimePicker
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun MainActivity.renderGuideList() {
    content.eyebrow("Guide")
    content.heading("Your routines")
    content.action("Create routine", Tone.PRIMARY) { navigate(Screen.LOCAL_ROUTINE) }
    val routines = store.routines()
    if (routines.isEmpty()) {
        content.card {
            illustration(R.drawable.illustration_routine, 70)
            copy("No routines have been saved yet.")
            copy("Create a routine to use it here.")
        }
        return
    }
    content.copy("Choose a familiar routine and take it one step at a time.")
    for (routine in routines) {
        val progress = store.progress(routine.id)
        content.card {
            heading(routine.name)
            copy(when {
                progress.index >= routine.steps.size -> "Finished · ${routine.steps.size} steps"
                progress.paused -> "Paused at step ${progress.index + 1} of ${routine.steps.size}"
                progress.index > 0 -> "Step ${progress.index + 1} of ${routine.steps.size}"
                else -> "${routine.steps.size} steps"
            })
            action(when {
                progress.index >= routine.steps.size -> "View finished routine"
                progress.paused || progress.index > 0 -> "Continue routine"
                else -> "Open routine"
            }, Tone.PRIMARY) { navigate(Screen.GUIDE_DETAIL, routine.id) }
            if (routine.recordedByYou) action("Edit ${routine.name}", Tone.TEXT) { navigate(Screen.LOCAL_ROUTINE, routine.id) }
        }
    }
}

fun MainActivity.renderGuideDetail(id: String?, speakStep: Boolean = false) {
    val routine = store.routines().firstOrNull { it.id == id }
    if (routine == null || routine.steps.isEmpty()) {
        content.heading("Routine unavailable")
        content.copy("Open your list to choose a saved routine.")
        content.action("Back to routines", Tone.PRIMARY) { navigate(Screen.GUIDE_LIST) }
        return
    }
    val progress = store.progress(routine.id)
    val total = routine.steps.size
    fun move(command: GuideCommand, readNext: Boolean) {
        if (progress != store.progress(routine.id)) return
        val next = command.updatedProgress(progress, total) ?: return
        store.saveProgress(next)
        navigate(Screen.GUIDE_DETAIL, routine.id, speakGuideStep = readNext)
    }
    content.eyebrow("Guide")
    content.heading(routine.name)
    content.card {
        when {
            progress.index >= total -> {
                eyebrow("Complete")
                heading("You reached the end")
                copy("You’ve gone through all $total steps.")
                action("Back to routines", Tone.PRIMARY) { navigate(Screen.GUIDE_LIST) }
                action("Start over", Tone.TEXT) { confirmGuideRestart(routine) }
                if (speakStep) {
                    val announcement = status()
                    announcement.post { if (announcement.isAttachedToWindow) speak("You reached the end.", announcement, Language.ENGLISH) }
                }
            }
            progress.paused -> {
                eyebrow("Step ${progress.index + 1} of $total")
                heading("Your routine is paused")
                copy("Start from this step whenever you’re ready.")
                guideAction("Resume routine", R.drawable.ic_step_resume, Tone.PRIMARY) { move(GuideCommand.RESUME, false) }
                routineVoiceControls(this, paused = true) { move(it, store.autoSpeak) }
                action("Start over", Tone.TEXT) { confirmGuideRestart(routine) }
                if (speakStep) {
                    val announcement = status()
                    announcement.post { if (announcement.isAttachedToWindow) speak("Your routine is paused.", announcement, Language.ENGLISH) }
                }
            }
            else -> {
                val step = routine.steps[progress.index]
                eyebrow("Step ${progress.index + 1} of $total")
                heading(step.words).minLines = 2
                val audio = store.audio(step.audio)
                lateinit var announcement: TextView
                fun readStep() {
                    voice.cancelPendingPermission()
                    voice.cancelListening()
                    if (audio == null) speak(step.words, announcement, stepLanguage(step.words))
                    else voice.play(audio) { announcement.text = it }
                }
                guideAction("Repeat step", R.drawable.ic_step_repeat, onClick = ::readStep)
                val finalStep = progress.index + 1 == total
                guideAction(if (finalStep) "Finish routine" else "Next step",
                    if (finalStep) R.drawable.ic_step_finish else R.drawable.ic_step_next, Tone.PRIMARY) {
                    move(GuideCommand.NEXT, false)
                }
                guideAction("Pause routine", R.drawable.ic_step_pause) { move(GuideCommand.PAUSE, false) }
                if (audio != null) copy(if (routine.recordedByYou) "Your recording" else "Recording from ${routine.author}")
                announcement = status()
                routineVoiceControls(this, paused = false) {
                    if (it == GuideCommand.REPEAT) readStep() else move(it, store.autoSpeak)
                }
                if (speakStep) announcement.post { if (announcement.isAttachedToWindow) readStep() }
            }
        }
    }
    content.copy("${if (routine.recordedByYou) "Saved by you" else "Saved by ${routine.author}"} · ${regionalTimestamp(routine.recordedAt)}")
    routineReminder(routine)
}

private fun LinearLayout.guideAction(label: String, icon: Int, tone: Tone = Tone.SECONDARY, onClick: () -> Unit) =
    action(label, tone, onClick).apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
        compoundDrawablePadding = context.dp(8)
    }

private fun MainActivity.routineVoiceControls(
    card: LinearLayout,
    paused: Boolean,
    onCommand: (GuideCommand) -> Unit,
) {
    if (!voice.canRecognize) return
    val hindi = (store.speechMode.fixedLanguage ?: store.language) == Language.HINDI
    val hint = if (hindi) {
        if (paused) "“जारी रखें” बोलें।" else "“दोहराएँ”, “अगला कदम” या “रुकें” बोलें।"
    } else {
        if (paused) "Say “resume”." else "Say “repeat”, “next”, or “pause”."
    }
    val allowed = if (paused) setOf(GuideCommand.RESUME) else setOf(GuideCommand.REPEAT, GuideCommand.NEXT, GuideCommand.PAUSE)
    val prompt = "Say a command"
    val meter = MicLevelMeter(this).apply { visibility = View.INVISIBLE }
    lateinit var mic: Button
    lateinit var feedback: TextView
    lateinit var cancel: Button
    lateinit var finish: Button
    mic = card.guideAction(prompt, R.drawable.ic_step_voice, Tone.MIC) {
        voice.listen(
            store.language, store.speechMode,
            status = { message -> if (card.isAttachedToWindow && !voice.listening) feedback.text = message },
            onLevel = meter::showLevel,
            onPhase = { phase ->
                if (card.isAttachedToWindow) {
                    mic.isEnabled = phase == null
                    finish.isEnabled = phase == VoiceInputPhase.LISTENING
                    cancel.isEnabled = phase != null
                    feedback.text = when (phase) {
                        null -> ""
                        VoiceInputPhase.PREPARING -> "Getting ready…"
                        VoiceInputPhase.LISTENING -> "Listening… $hint"
                        VoiceInputPhase.PROCESSING -> "Checking your words…"
                    }
                }
            },
            onUncertain = { heard, _ ->
                if (card.isAttachedToWindow) {
                    val command = guideCommand(heard, paused)
                    if (command == null || command !in allowed) {
                        feedback.text = "I heard “$heard”. $hint"
                    } else openPanel("Use this command?") { dialog ->
                        copy("I heard “$heard”.")
                        action("Confirm command", Tone.PRIMARY) { dialog.dismiss(); onCommand(command) }
                        action("Keep my place", Tone.TEXT) { dialog.dismiss() }
                    }
                }
            },
            commandMode = true,
            needsReview = { candidates, scores ->
                val review = routineCommandNeedsReview(candidates, scores, paused)
                if (BuildConfig.DEBUG) {
                    val matched = candidates.take(3).mapIndexed { index, words ->
                        val phrase = if (guideCommand(words, paused) != null) normalized(words) else "[unrecognized]"
                        "$phrase:${scores?.getOrNull(index) ?: "unavailable"}"
                    }
                    Log.d("LifeAnchorGuideVoice", "candidates=$matched review=$review paused=$paused")
                }
                review
            },
        ) { heard, _ ->
            if (card.isAttachedToWindow) {
                val command = guideCommand(heard, paused)
                if (command != null && command in allowed) onCommand(command)
                else feedback.text = "I heard “$heard”. $hint"
            }
        }
    }
    finish = card.action("Finish listening") { voice.stopListening() }.apply { isEnabled = false }
    cancel = card.action("Cancel listening", Tone.TEXT) {
        voice.cancelPendingPermission()
        voice.cancelListening()
    }.apply { isEnabled = false }
    card.copy(hint)
    card.addView(meter, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(32)))
    feedback = card.status().apply { minLines = 2 }
}

private fun MainActivity.routineReminder(routine: Routine, host: LinearLayout = content, family: Boolean = false) {
    val notifications = LifeNotifications(this)
    val saved = notifications.reminderTime(routine.id)
    val paused = notifications.reminderPaused(routine.id)
    fun refresh() {
        if (family) navigate(Screen.FAMILY_GUIDES) else navigate(Screen.GUIDE_DETAIL, routine.id)
    }
    host.card {
        heading("Daily reminder")
        status(when {
            saved == null -> "Choose a time to get a reminder on this phone."
            !notifications.routineReminders || paused -> "Paused · ${reminderLabel(saved)}"
            else -> "Every day around ${reminderLabel(saved)}"
        })
        action(if (saved == null) "Set reminder time" else "Change reminder time") {
            openPanel("Daily reminder") { dialog ->
                val initial = saved ?: LocalTime.of(9, 0)
                val picker = (layoutInflater.cloneInContext(platformAppearance())
                    .inflate(R.layout.reminder_time_picker, this, false) as TimePicker).themePicker()
                picker.setIs24HourView(use24Hour)
                picker.hour = initial.hour
                picker.minute = initial.minute
                addView(picker)
                val feedback = status()
                val saveLabel = if (notifications.routineReminders) "Save reminder" else "Save and turn on reminders"
                action(saveLabel, Tone.PRIMARY) {
                    picker.clearFocus()
                    val time = LocalTime.of(picker.hour, picker.minute)
                    requestNotifications { allowed ->
                        if (allowed && store.routines().any { it.id == routine.id }) {
                            if (activePanel !== dialog) return@requestNotifications
                            notifications.saveReminder(routine.id, time, localZone)
                            if (!notifications.routineReminders) notifications.setRoutineReminders(true)
                            dialog.dismiss()
                            refresh()
                        } else {
                            feedback.text = if (allowed) "This routine is no longer available."
                            else "Allow LifeAnchor notifications in Android Settings to set a reminder."
                        }
                    }
                }
                action("Cancel", Tone.TEXT) { dialog.cancel() }
            }
        }
        if (saved != null) action(if (paused) "Resume this reminder" else "Pause this reminder") {
            notifications.pauseReminder(routine.id, !paused)
            refresh()
        }
        if (saved != null) action("Remove reminder", Tone.TEXT) {
            notifications.removeReminder(routine.id)
            refresh()
        }
    }
}

private fun MainActivity.reminderLabel(time: LocalTime): String =
    displayTime(time.toString())

private fun stepLanguage(words: String): Language =
    if (words.any { it in '\u0900'..'\u097f' }) Language.HINDI else Language.ENGLISH

private fun MainActivity.confirmGuideRestart(routine: Routine) {
    confirmAction("Start from step one?", "Your current place in this routine will be reset.", "Start over", "Keep my place") {
        store.saveProgress(Progress(routine.id, 0, false))
        navigate(Screen.GUIDE_DETAIL, routine.id)
    }
}

fun MainActivity.renderFamilyGuides() {
    if (!familyUnlocked) {
        content.heading("Unlock the family space")
        content.action("Unlock", Tone.PRIMARY) { navigate(Screen.FAMILY_LOCK) }
        return
    }
    content.eyebrow("Family space")
    content.heading("Teach a routine")
    content.copy("Save short steps someone can follow at their own pace.")
    content.action("Create routine", Tone.PRIMARY) { showGuideEditor(null, Screen.FAMILY_GUIDES) }
    val routines = store.routines().filterNot { it.recordedByYou }
    if (routines.isEmpty()) content.copy("Your saved routines will appear here.")
    for (routine in routines) {
        content.card {
            heading(routine.name)
            copy("${routine.steps.size} steps · saved by ${routine.author} · ${regionalTimestamp(routine.recordedAt)}")
            action("Edit ${routine.name}") { showGuideEditor(routine, Screen.FAMILY_GUIDES) }
            routineReminder(routine, this, family = true)
        }
    }
}

internal fun MainActivity.renderPersonalRoutine(id: String?) {
    val routine = id?.let { key -> store.routines().singleOrNull { it.id == key && it.recordedByYou } }
    if (id != null && routine == null) navigate(Screen.GUIDE_LIST) else showGuideEditor(routine, Screen.GUIDE_LIST)
}

private fun MainActivity.showGuideEditor(routine: Routine?, destination: Screen) {
    if (!canEditRecord(destination, routine?.recordedByYou)) return
    val host = content
    host.removeAllViews()
    val editor = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    host.addView(editor, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    GuideEditor(this, editor, routine, destination).render()
}

private class StepDraft(
    var words: String = "",
    var originalAudio: String? = null,
    var recordedWords: String = words,
    var draftFile: File? = null,
)

private class GuideEditor(
    private val activity: MainActivity,
    private val view: LinearLayout,
    private val original: Routine?,
    private val destination: Screen,
) {
    private val store = activity.store
    private val voice = activity.voice
    private val drafts = original?.steps?.map { StepDraft(it.words, it.audio) }?.toMutableList() ?: mutableListOf()
    private var recordingStep: StepDraft? = null
    private var disposed = false

    fun render() = with(view) {
        eyebrow(if (destination.isFamily) "Family space" else "Guide")
        heading(if (original == null) "Create a routine" else "Edit routine")
        copy("Review each step before saving. Each step is shown separately.")
        val name = field("Routine name", "For example, Get ready", original?.name.orEmpty())
        val aliases = field("Other names, optional", "Separate names with commas", original?.aliases.orEmpty().joinToString(", "))

        val phrase = field("Draft steps", "Type one step per line or dictate a draft", lines = 3)
        val announcement = status()
        if (voice.canRecognize) {
            activity.dictation(this, "Dictate a draft") { words ->
                val draft = guideSteps(words).joinToString("\n")
                phrase.setText(listOf(phrase.text.toString(), draft).filter(String::isNotBlank).joinToString("\n"))
                announcement.text = "Review and edit the draft steps before applying them."
            }
        }
        val consent = CheckBox(activity).apply {
            text = "Keep new recordings in this routine"
            themed {
                setTextColor(Palette.ink.color)
                buttonTintList = android.content.res.ColorStateList.valueOf(Palette.ink.color)
            }
            minimumHeight = (48 * resources.displayMetrics.density).toInt()
        }
        val rows = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        action("Use these draft steps") {
            val steps = guideSteps(phrase.text.toString())
            when {
                voice.captureBusy -> announcement.text = "Finish the current microphone action first."
                steps.isEmpty() -> announcement.text = "Type or dictate at least one step first."
                steps.size > MAX_STEPS -> announcement.text = "Keep the routine to $MAX_STEPS steps or fewer."
                steps.any(::isMedication) -> announcement.text = "Use everyday, non-medical steps."
                drafts.isNotEmpty() -> activity.confirmAction(
                    "Replace the reviewed steps?",
                    "The current steps and their recordings will be replaced when you save.",
                    "Replace steps", "Keep current steps",
                ) {
                    replaceSteps(steps)
                    renderRows(rows, consent, announcement)
                    announcement.text = "Review the new steps below."
                }
                else -> {
                    replaceSteps(steps)
                    renderRows(rows, consent, announcement)
                    announcement.text = "Review your steps below."
                }
            }
        }
        addView(consent)
        copy("Start recording only when you’re ready. Review the audio before you save.")
        addView(rows, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        renderRows(rows, consent, announcement)
        action("Add a step") {
            if (drafts.size >= MAX_STEPS) {
                announcement.text = "Keep the routine to $MAX_STEPS steps or fewer."
            } else if (recordingStep != null) {
                announcement.text = "Finish recording the step first."
            } else {
                drafts.add(StepDraft())
                renderRows(rows, consent, announcement)
            }
        }
        action("Save routine", Tone.PRIMARY) {
            save(name.text.toString().trim(), aliases.text.toString(), consent.isChecked, announcement)
        }
        action("Cancel editing", Tone.TEXT) { activity.navigate(destination) }
        if (original != null) action("Delete routine", Tone.TEXT) {
            activity.confirmAction(
                "Delete this routine?", "The steps and saved recordings will be removed from this phone.",
                "Delete routine", "Keep routine",
            ) {
                if (disposed || activity.store !== store ||
                    !activity.canEditRecord(destination, original.recordedByYou)) return@confirmAction
                try {
                    store.delete("routine", original.id)
                    original.steps.forEach { store.removeAudio(it.audio) }
                    activity.navigate(destination)
                } catch (_: Exception) {
                    activity.showError("Couldn’t delete the routine.")
                }
            }
        }
        consent.setOnCheckedChangeListener { _, _ ->
            if (recordingStep != null) {
                voice.cancelPendingPermission()
                voice.cancelRecording()
            }
            renderRows(rows, consent, announcement)
        }
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                disposed = true
                if (recordingStep != null && voice.recording) voice.cancelRecording()
                discardDrafts()
            }
        })
    }

    private fun replaceSteps(steps: List<String>) {
        discardDrafts()
        drafts.clear()
        drafts.addAll(steps.map { StepDraft(words = it) })
    }

    private fun discardDrafts() {
        drafts.forEach { it.draftFile?.delete() }
    }

    private fun renderRows(rows: LinearLayout, consent: CheckBox, announcement: TextView) {
        rows.removeAllViews()
        for ((index, step) in drafts.withIndex()) rows.card {
            eyebrow("Step ${index + 1}")
            val words = field("Step ${index + 1} words", "One short action", step.words, lines = 2)
            words.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    step.words = s?.toString().orEmpty()
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
            val file = step.draftFile ?: store.audio(step.originalAudio)
            if (file != null) {
                action("Preview recording") { voice.play(file) { announcement.text = it } }
                    .contentDescription = "Preview recording for step ${index + 1}"
                action("Remove recording", Tone.TEXT) {
                    if (recordingStep != null) {
                        announcement.text = "Finish recording the step first."
                    } else {
                        voice.stopPlayback()
                        step.draftFile?.delete()
                        step.draftFile = null
                        step.originalAudio = null
                        renderRows(rows, consent, announcement)
                    }
                }.contentDescription = "Remove recording for step ${index + 1}"
            }
            if (consent.isChecked) {
                val recordingStatus = status(if (step.draftFile == null) "Ready to record." else "Recording ready to preview.")
                    .apply { minLines = 2 }
                lateinit var recordAction: Button
                lateinit var stop: Button
                lateinit var cancel: Button
                recordAction = action("Record this step") {
                    if (voice.captureBusy) {
                        recordingStatus.text = "Finish the current microphone action first."
                    } else if (step.words.isBlank() || isMedication(step.words)) {
                        recordingStatus.text = "Review the words for this step before recording."
                    } else {
                        val approvedWords = step.words.trim()
                        recordingStep = step
                        recordAction.isEnabled = false
                        stop.isEnabled = true
                        cancel.isEnabled = true
                        voice.record({ if (!disposed) recordingStatus.text = it }) { recording ->
                            recordingStep = null
                            if (disposed) {
                                recording?.delete()
                            } else {
                                recordAction.isEnabled = true
                                stop.isEnabled = false
                                cancel.isEnabled = false
                                if (recording != null) {
                                    step.draftFile?.delete()
                                    step.draftFile = recording
                                    step.recordedWords = approvedWords
                                    announcement.text = "Recording ready to preview."
                                    renderRows(rows, consent, announcement)
                                } else if (recordingStatus.text == "Recording this step…" ||
                                    recordingStatus.text == "Preparing your preview…") {
                                    recordingStatus.text = "Recording cancelled or too short. Try again."
                                }
                            }
                        }
                    }
                }
                recordAction.contentDescription = "Record step ${index + 1}"
                stop = action("Finish recording") {
                    if (voice.recording) {
                        recordingStatus.text = "Preparing your preview…"
                        voice.finishRecording()
                    }
                }.apply {
                    isEnabled = false
                    contentDescription = "Finish recording step ${index + 1}"
                }
                cancel = action("Cancel recording", Tone.TEXT) {
                    voice.cancelPendingPermission()
                    voice.cancelRecording()
                    recordingStatus.text = "Cancelled."
                }.apply {
                    isEnabled = false
                    contentDescription = "Cancel recording step ${index + 1}"
                }
            }
            action("Remove step", Tone.TEXT) {
                if (recordingStep != null) {
                    announcement.text = "Finish recording the step first."
                } else {
                    voice.stopPlayback()
                    step.draftFile?.delete()
                    drafts.removeAt(index)
                    renderRows(rows, consent, announcement)
                }
            }.contentDescription = "Remove step ${index + 1}"
        }
    }

    private fun save(name: String, aliasText: String, optedIn: Boolean, announcement: TextView) {
        val aliases = aliasText.split(',').map(String::trim).filter(String::isNotBlank).distinct()
        val names = (aliases + name).map(::normalized)
        val others = store.routines().filter { it.id != original?.id }
        val problem = when {
            !activity.canEditRecord(destination, original?.recordedByYou) -> "This routine can’t be edited here."
            voice.captureBusy -> "Finish the current microphone action before saving."
            normalized(name).isBlank() || name.length > 100 -> "Give the routine a name of 100 characters or fewer."
            isMedication(name) || aliases.any(::isMedication) || drafts.any { isMedication(it.words) } ->
                "Use everyday, non-medical steps."
            others.any { routine -> (routine.aliases + routine.name).map(::normalized).any(names::contains) } ->
                "That name is already used. Choose a different name."
            drafts.isEmpty() || drafts.any { it.words.isBlank() || it.words.trim().length > 240 } ->
                "Give every step a short instruction of 240 characters or fewer."
            !optedIn && drafts.any { it.draftFile != null } ->
                "Choose to keep the new recordings, or remove them before saving."
            drafts.any { (it.draftFile != null || it.originalAudio != null) && it.words.trim() != it.recordedWords.trim() } ->
                "A recorded step changed. Remove or re-record its audio before saving."
            else -> null
        }
        if (problem != null) {
            announcement.text = problem
            return
        }
        val progress = original?.let { store.progress(it.id) }
        val stepTextChanged = original?.steps?.map { it.words } != drafts.map { it.words.trim() }
        val resetProgress = stepTextChanged && progress != null && (progress.index > 0 || progress.paused)
        if (resetProgress) {
            activity.confirmAction(
                "Save steps and reset progress?", "The routine will start with the first step next time.",
                "Save and reset", "Keep editing",
            ) { persist(name, aliases, progress, announcement) }
        } else {
            persist(name, aliases, null, announcement)
        }
    }

    private fun persist(name: String, aliases: List<String>, previousProgress: Progress?, announcement: TextView) {
        if (disposed || activity.store !== store || !activity.canEditRecord(destination, original?.recordedByYou)) return
        val createdAudio = mutableListOf<String>()
        val id = original?.id ?: newId()
        val routine: Routine
        var progressReset = false
        try {
            val steps = drafts.map { step ->
                val audio = step.draftFile?.let { store.saveAudio(it).also(createdAudio::add) } ?: step.originalAudio
                RoutineStep(step.words.trim(), audio)
            }
            routine = Routine(id, name, aliases, steps, System.currentTimeMillis(), recordedByYou = !destination.isFamily)
            if (previousProgress != null) {
                store.saveProgress(Progress(id, 0, false))
                progressReset = true
            }
            store.saveRoutine(routine)
        } catch (_: Exception) {
            createdAudio.forEach { store.removeAudio(it) }
            if (progressReset && previousProgress != null) runCatching { store.saveProgress(previousProgress) }
            announcement.text = "Couldn’t save the routine. Your draft is still here."
            return
        }
        val savedAudio = routine.steps.mapNotNull { it.audio }.toSet()
        for (oldAudio in original?.steps.orEmpty().mapNotNull { it.audio }) {
            if (oldAudio !in savedAudio) store.removeAudio(oldAudio)
        }
        activity.navigate(if (destination.isFamily) destination else Screen.GUIDE_DETAIL, routine.id)
    }

    companion object { private const val MAX_STEPS = 12 }
}
