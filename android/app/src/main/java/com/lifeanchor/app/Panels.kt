package com.lifeanchor.app

import android.animation.ValueAnimator
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

fun MainActivity.openPanel(
    title: String,
    onCancel: () -> Unit = {},
    animateEntry: Boolean = false,
    showKeyboard: Boolean = false,
    content: LinearLayout.(Dialog) -> Unit,
) {
    activePanel?.dismiss()
    val dialog = Dialog(platformAppearance())
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setOnCancelListener { onCancel() }
    dialog.setOnDismissListener { if (activePanel === dialog) activePanel = null }
    val scroll = ScrollView(this).apply {
        themed { background = surface(Palette.surface.color) }
        isFillViewport = true
        isFocusable = false
        if (Build.VERSION.SDK_INT >= 28) accessibilityPaneTitle = title
    }
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        tag = "card"
        setPadding(dp(15), dp(15), dp(15), dp(15))
        heading(title).apply {
            isFocusableInTouchMode = true
            requestFocus()
        }
        content(dialog)
    }
    scroll.addView(panel)
    val reveal = animateEntry && ValueAnimator.areAnimatorsEnabled()
    if (animateEntry) dialog.window?.setWindowAnimations(0)
    if (reveal) {
        scroll.alpha = .65f
        scroll.translationY = dp(8).toFloat()
    }
    dialog.setContentView(scroll)
    val keyboardState = if (showKeyboard) WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        else WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or keyboardState)
    activePanel = dialog
    dialog.show()
    if (Build.VERSION.SDK_INT >= 29) dialog.window?.decorView?.isForceDarkAllowed = false
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setDimAmount(0.36f)
        setLayout(dp((resources.configuration.screenWidthDp - 32).coerceIn(1, 540)), WRAP_CONTENT)
        setTitle(title)
    }
    if (reveal) {
        scroll.animate().alpha(1f).translationY(0f).setDuration(280)
            .setInterpolator(PathInterpolator(.2f, 0f, 0f, 1f)).start()
    }
}

fun MainActivity.confirmAction(
    title: String,
    message: String,
    accept: String,
    cancel: String,
    onCancel: () -> Unit = {},
    onConfirm: () -> Unit,
) {
    openPanel(title, onCancel) { dialog ->
        gap(5)
        copy(message)
        action(accept, Tone.PRIMARY) {
            dialog.dismiss()
            onConfirm()
        }
        action(cancel) { dialog.cancel() }
    }
}

fun MainActivity.chooseDate(initial: LocalDate, language: Language = Language.ENGLISH, onSelect: (LocalDate) -> Unit) {
    val hindi = language == Language.HINDI
    val locale = Locale.forLanguageTag(language.tag)
    val monthFormat = DateTimeFormatter.ofPattern("MMMM uuuu", locale)
    val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    val compactDayFormat = DateTimeFormatter.ofPattern("EEE d", locale)
    val currentDay = today()
    val minMonth = YearMonth.of(1, 1)
    val maxMonth = YearMonth.of(9999, 12)
    var month = YearMonth.from(initial).coerceIn(minMonth, maxMonth)
    val configuration = resources.configuration
    val grid = configuration.screenWidthDp >= 400 && configuration.fontScale <= 1.3f
    val columns = when {
        grid -> 7
        configuration.fontScale > 1.3f -> 1
        else -> 2
    }

    openPanel(if (hindi) "तारीख चुनें" else "Choose a date") { dialog ->
        fun select(day: LocalDate) {
            dialog.dismiss()
            onSelect(day)
        }
        val monthLabel = heading(month.format(monthFormat)).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val controls = LinearLayout(context)
        addView(controls)
        lateinit var previous: Button
        lateinit var next: Button
        val weeks = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun updateCalendar() {
            monthLabel.text = month.format(monthFormat)
            previous.isEnabled = month > minMonth
            next.isEnabled = month < maxMonth
            weeks.removeAllViews()
            val offset = if (grid) month.atDay(1).dayOfWeek.value - 1 else 0
            val dayCount = month.lengthOfMonth()
            for (start in 0 until offset + dayCount step columns) {
                val week = LinearLayout(context)
                weeks.addView(week)
                for (column in 0 until columns) {
                    val number = start + column + 1 - offset
                    val cell = if (number in 1..dayCount) {
                        val date = month.atDay(number)
                        val selected = date == initial
                        Button(context).apply {
                            text = if (grid) number.toString() else date.format(compactDayFormat)
                            textSize = 15f
                            isAllCaps = false
                            minWidth = 0
                            minimumWidth = 0
                            minHeight = dp(48)
                            setPadding(0, dp(4), 0, dp(4))
                            isSelected = selected
                            contentDescription = date.format(dayFormat)
                            if (selected || date == currentDay) setTypeface(typeface, Typeface.BOLD)
                            stateListAnimator = null
                            themeControl(
                                if (selected) Palette.mint else Palette.surface,
                                border = if (selected || date == currentDay) 2 else if (grid) 0 else 1,
                            )
                            setOnClickListener { select(date) }
                        }
                    } else View(context)
                    week.addView(cell, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                        if (!grid) setMargins(dp(3), dp(3), dp(3), dp(3))
                    })
                }
            }
        }
        previous = controls.action(if (hindi) "पिछला" else "Previous") {
            month = month.minusMonths(1)
            updateCalendar()
        }
        next = controls.action(if (hindi) "अगला" else "Next") {
            month = month.plusMonths(1)
            updateCalendar()
        }
        for (button in listOf(previous, next)) {
            val margin = dp(4)
            button.layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                setMargins(margin, margin, margin, margin)
            }
        }
        previous.contentDescription = if (hindi) "पिछला महीना" else "Previous month"
        next.contentDescription = if (hindi) "अगला महीना" else "Next month"
        val shortcuts = LinearLayout(context)
        addView(shortcuts)
        val today = shortcuts.action(if (hindi) "आज" else "Today", Tone.BLUE) { select(currentDay) }
        val cancel = shortcuts.action(if (hindi) "रद्द करें" else "Cancel", Tone.TEXT) { dialog.cancel() }
        for (button in listOf(today, cancel)) {
            button.layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
        }
        if (!grid) {
            val selectedDate = initial.format(dayFormat)
            status(if (hindi) "चुनी हुई तारीख · $selectedDate" else "Selected date · $selectedDate")
        }
        if (grid) {
            val weekdays = LinearLayout(context)
            for (day in DayOfWeek.entries) {
                weekdays.addView(TextView(context).apply {
                    text = day.getDisplayName(TextStyle.NARROW, locale)
                    contentDescription = day.getDisplayName(TextStyle.FULL, locale)
                    gravity = Gravity.CENTER
                    themeText(Palette.quiet)
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
            gap(8)
            addView(weekdays)
        }
        addView(weeks)
        updateCalendar()
    }
}

fun MainActivity.chooseTime(initial: LocalTime, onSelect: (LocalTime) -> Unit) {
    openPanel("Choose a time") { dialog ->
        copy(if (use24Hour) "Choose a time in 24-hour format." else "Choose a time and check AM or PM.")
        val use24 = use24Hour
        var period = if (initial.hour < 12) "AM" else "PM"
        val hour = field(if (use24) "Hour (00–23)" else "Hour (1–12)",
            initial = if (use24) "%02d".format(Locale.ROOT, initial.hour) else ((initial.hour + 11) % 12 + 1).toString(),
            inputType = InputType.TYPE_CLASS_NUMBER)
        val minute = field("Minute (00–59)", initial = "%02d".format(Locale.ROOT, initial.minute),
            inputType = InputType.TYPE_CLASS_NUMBER)
        for (input in listOf(hour, minute)) input.filters = arrayOf(InputFilter.LengthFilter(2))
        if (!use24) options(listOf("AM" to "AM", "PM" to "PM"), period) { period = it }
        val feedback = status()
        action("Use this time", Tone.PRIMARY) {
            val hours = hour.text.toString().toIntOrNull()
            val minutes = minute.text.toString().toIntOrNull()
            if (hours == null || hours !in (if (use24) 0..23 else 1..12)) {
                feedback.text = if (use24) "Enter an hour from 00 to 23." else "Enter an hour from 1 to 12."
                hour.requestFocus()
            } else if (minutes == null || minutes !in 0..59) {
                feedback.text = "Enter minutes from 00 to 59."
                minute.requestFocus()
            } else {
                dialog.dismiss()
                onSelect(LocalTime.of(if (use24) hours else hours % 12 + if (period == "PM") 12 else 0, minutes))
            }
        }
        action("Cancel") { dialog.cancel() }
    }
}
