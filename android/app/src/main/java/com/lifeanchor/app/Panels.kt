package com.lifeanchor.app

import android.animation.ValueAnimator
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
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
    val dialog = Dialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setOnCancelListener { onCancel() }
    dialog.setOnDismissListener { if (activePanel === dialog) activePanel = null }
    val scroll = ScrollView(this).apply {
        background = surface(Palette.surface)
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
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setDimAmount(0.36f)
        setLayout(dp((resources.configuration.screenWidthDp - 24).coerceIn(240, 540)), WRAP_CONTENT)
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
    val currentDay = today()
    val minMonth = YearMonth.of(1, 1)
    val maxMonth = YearMonth.of(9999, 12)
    var month = YearMonth.from(initial).coerceIn(minMonth, maxMonth)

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
            val offset = month.atDay(1).dayOfWeek.value - 1
            val dayCount = month.lengthOfMonth()
            for (start in 0 until offset + dayCount step 7) {
                val week = LinearLayout(context)
                weeks.addView(week)
                for (column in 0 until 7) {
                    val number = start + column + 1 - offset
                    val cell = if (number in 1..dayCount) {
                        val date = month.atDay(number)
                        val selected = date == initial
                        Button(context).apply {
                            text = number.toString()
                            textSize = 15f
                            minWidth = 0
                            minimumWidth = 0
                            minHeight = dp(48)
                            setPadding(0, 0, 0, 0)
                            setTextColor(Palette.ink)
                            isSelected = selected
                            contentDescription = date.format(dayFormat)
                            if (selected || date == currentDay) setTypeface(typeface, Typeface.BOLD)
                            stateListAnimator = null
                            background = RippleDrawable(
                                ColorStateList.valueOf(0x331859A5),
                                surface(
                                    if (selected) Palette.mint else Palette.surface,
                                    thickness = if (selected || date == currentDay) 2 else 0,
                                ),
                                surface(Color.WHITE, thickness = 0),
                            )
                            setOnClickListener { select(date) }
                        }
                    } else View(context)
                    week.addView(cell, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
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
        val weekdays = LinearLayout(context)
        for (day in DayOfWeek.entries) {
            weekdays.addView(TextView(context).apply {
                text = day.getDisplayName(TextStyle.NARROW, locale)
                contentDescription = day.getDisplayName(TextStyle.FULL, locale)
                gravity = Gravity.CENTER
                setTextColor(Palette.quiet)
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        gap(8)
        addView(weekdays)
        addView(weeks)
        updateCalendar()
        action(if (hindi) "आज" else "Today", Tone.BLUE) { select(currentDay) }
        action(if (hindi) "रद्द करें" else "Cancel") { dialog.cancel() }
    }
}

fun MainActivity.chooseTime(initial: LocalTime, onSelect: (LocalTime) -> Unit) {
    openPanel("Choose a time") { dialog ->
        copy("Use 24-hour time in IST. For example, 13:00 is 1:00 pm.")
        val hour = field("Hour (00–23)", initial = "%02d".format(Locale.ROOT, initial.hour),
            inputType = InputType.TYPE_CLASS_NUMBER)
        val minute = field("Minute (00–59)", initial = "%02d".format(Locale.ROOT, initial.minute),
            inputType = InputType.TYPE_CLASS_NUMBER)
        for (input in listOf(hour, minute)) input.filters = arrayOf(InputFilter.LengthFilter(2))
        val feedback = status()
        action("Use this time", Tone.PRIMARY) {
            val hours = hour.text.toString().toIntOrNull()
            val minutes = minute.text.toString().toIntOrNull()
            if (hours == null || hours !in 0..23) {
                feedback.text = "Enter an hour from 00 to 23."
                hour.requestFocus()
            } else if (minutes == null || minutes !in 0..59) {
                feedback.text = "Enter minutes from 00 to 59."
                minute.requestFocus()
            } else {
                dialog.dismiss()
                onSelect(LocalTime.of(hours, minutes))
            }
        }
        action("Cancel") { dialog.cancel() }
    }
}
