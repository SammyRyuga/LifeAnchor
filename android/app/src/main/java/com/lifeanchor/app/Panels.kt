package com.lifeanchor.app

import android.animation.ValueAnimator
import android.app.Dialog
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Build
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
import android.widget.TimePicker
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

fun MainActivity.openPanel(
    title: String,
    onCancel: () -> Unit = {},
    animateEntry: Boolean = false,
    showKeyboard: Boolean = false,
    wide: Boolean = false,
    content: LinearLayout.(Dialog) -> Unit,
) {
    activePanel?.dismiss()
    val dialog = Dialog(platformAppearance())
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setOnCancelListener { onCancel() }
    dialog.setOnDismissListener { if (activePanel === dialog) activePanel = null }
    val scroll = object : ScrollView(this) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val visible = Rect()
            this@openPanel.window.decorView.getWindowVisibleDisplayFrame(visible)
            val cap = visible.height() - dp(UiSpace.XXL)
            val mode = View.MeasureSpec.getMode(heightMeasureSpec)
            val supplied = View.MeasureSpec.getSize(heightMeasureSpec)
            val resolved = if (cap <= 0 || mode == View.MeasureSpec.EXACTLY) heightMeasureSpec
                else View.MeasureSpec.makeMeasureSpec(
                    if (mode == View.MeasureSpec.AT_MOST) minOf(supplied, cap) else cap, View.MeasureSpec.AT_MOST,
                )
            super.onMeasure(widthMeasureSpec, resolved)
        }
    }.apply {
        themed { background = surface(Palette.surface.color) }
        clipToOutline = true
        isFillViewport = true
        isFocusable = false
        if (Build.VERSION.SDK_INT >= 28) accessibilityPaneTitle = title
    }
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        tag = "card"
        val side = dp(if (wide) UiSpace.S else UiSpace.L)
        setPadding(side, dp(UiSpace.L), side, dp(UiSpace.L))
        heading(title).apply {
            isFocusableInTouchMode = true
            requestFocus()
        }
        gap(UiSpace.XS)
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
        setLayout(dp((resources.configuration.screenWidthDp - if (wide) 8 else 32).coerceIn(1, 540)), WRAP_CONTENT)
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
    acceptTone: Tone = Tone.PRIMARY,
    onConfirm: () -> Unit,
) {
    openPanel(title, onCancel) { dialog ->
        gap(5)
        copy(message)
        action(accept, acceptTone) {
            dialog.dismiss()
            onConfirm()
        }
        action(cancel) { dialog.cancel() }
    }
}

fun MainActivity.chooseDate(initial: LocalDate, language: Language = Language.ENGLISH, onSelect: (LocalDate) -> Unit) {
    val hindi = language == Language.HINDI
    val locale = Locale.getDefault()
    val monthFormat = DateTimeFormatter.ofPattern("MMMM uuuu", locale)
    val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    val currentDay = today()
    val minMonth = YearMonth.of(1, 1)
    val maxMonth = YearMonth.of(9999, 12)
    var month = YearMonth.from(initial).coerceIn(minMonth, maxMonth)
    val configuration = resources.configuration
    val grid = configuration.screenWidthDp >= 360 && configuration.fontScale <= 1.3f
    val firstWeekday = WeekFields.of(locale).firstDayOfWeek
    var selected = initial

    openPanel(if (hindi) "तारीख चुनें" else "Choose a date", wide = grid) { dialog ->
        fun select(day: LocalDate) {
            dialog.dismiss()
            onSelect(day)
        }
        if (!grid) {
            val date = field(if (hindi) "तारीख" else "Date", initial = displayDate(initial))
            val feedback = status()
            action(if (hindi) "आज" else "Today", Tone.BLUE) { date.setText(displayDate(currentDay)) }
            action(if (hindi) "यह तारीख चुनें" else "Use this date", Tone.PRIMARY) {
                val entered = readDate(date.text.toString())
                if (entered != null && entered.year in 1..9999) select(entered)
                else {
                    feedback.text = "Enter a date like ${displayDate(currentDay)}."
                    date.requestFocus()
                }
            }
            action(if (hindi) "रद्द करें" else "Cancel", Tone.SECONDARY) { dialog.cancel() }
            return@openPanel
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
            val offset = Math.floorMod(month.atDay(1).dayOfWeek.value - firstWeekday.value, 7)
            val dayCount = month.lengthOfMonth()
            for (start in 0 until offset + dayCount step 7) {
                val week = LinearLayout(context)
                weeks.addView(week)
                for (column in 0 until 7) {
                    val number = start + column + 1 - offset
                    val cell = if (number in 1..dayCount) {
                        val date = month.atDay(number)
                        val isChosen = date == selected
                        Button(context).apply {
                            text = String.format(locale, "%d", number)
                            textSize = 15f
                            isAllCaps = false
                            minWidth = 0
                            minimumWidth = 0
                            minHeight = dp(48)
                            setPadding(0, dp(4), 0, dp(4))
                            isSelected = isChosen
                            contentDescription = date.format(dayFormat) + if (date == currentDay) {
                                if (hindi) ", आज" else ", Today"
                            } else ""
                            if (isChosen || date == currentDay) setTypeface(typeface, Typeface.BOLD)
                            stateListAnimator = null
                            themeControl(
                                if (isChosen) Palette.mint else Palette.surface,
                                border = if (isChosen || date == currentDay) 2 else 0,
                            )
                            setOnClickListener {
                                selected = date
                                updateCalendar()
                                (weeks.getChildAt(start / 7) as? LinearLayout)?.getChildAt(column)?.requestFocus()
                            }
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
        val shortcuts = LinearLayout(context)
        addView(shortcuts)
        val today = shortcuts.action(if (hindi) "आज" else "Today", Tone.BLUE) {
            selected = currentDay
            month = YearMonth.from(currentDay)
            updateCalendar()
        }
        val cancel = shortcuts.action(if (hindi) "रद्द करें" else "Cancel", Tone.SECONDARY) { dialog.cancel() }
        for (button in listOf(today, cancel)) {
            button.layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
        }
        run {
            val weekdays = LinearLayout(context)
            for (offset in 0L..6L) {
                val day = firstWeekday.plus(offset)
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
        action(if (hindi) "यह तारीख चुनें" else "Use this date", Tone.PRIMARY) { select(selected) }
        updateCalendar()
    }
}

fun MainActivity.chooseTime(
    initial: LocalTime,
    title: String = "Choose a time",
    accept: String = "Use this time",
    onSelect: (LocalTime) -> Unit,
) {
    openPanel(title) { dialog ->
        val picker = (layoutInflater.cloneInContext(platformAppearance())
            .inflate(R.layout.reminder_time_picker, this, false) as TimePicker).themePicker()
        picker.setIs24HourView(use24Hour)
        picker.hour = initial.hour
        picker.minute = initial.minute
        addView(picker)
        action(accept, Tone.PRIMARY) {
            picker.clearFocus()
            val time = LocalTime.of(picker.hour, picker.minute)
            dialog.dismiss()
            onSelect(time)
        }
        action("Cancel") { dialog.cancel() }
    }
}
