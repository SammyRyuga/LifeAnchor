package com.lifeanchor.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

enum class Tone { MIC, KEYBOARD, PRIMARY, SECONDARY, TEXT, LAVENDER, BLUE }

internal object UiSpace {
    const val XS = 4
    const val S = 8
    const val M = 12
    const val L = 16
    const val XL = 24
    const val XXL = 32
    const val TARGET = 48
    const val PRIMARY = 56
    const val RADIUS = 11
}

internal object UiType {
    const val TITLE = 30f
    const val SECTION = 23f
    const val CARD = 21f
    const val BODY = 17f
    const val SUPPORT = 16f
    const val ACTION = 16f
}

internal val semibold: Typeface get() = if (Build.VERSION.SDK_INT >= 28)
    Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 600, false)
else Typeface.create("sans-serif-medium", Typeface.NORMAL)

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()

internal const val SCREEN_WIDTH_DP = 600
internal const val SETUP_WIDTH_DP = 488

internal fun Context.contentColumn(child: View, widthDp: Int = SCREEN_WIDTH_DP, balance: Boolean = false): FrameLayout =
    object : FrameLayout(this) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val available = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            child.layoutParams.width = available.coerceIn(0, context.dp(widthDp))
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }.apply {
        val alignment = Gravity.CENTER_HORIZONTAL or (if (balance) Gravity.CENTER_VERTICAL else Gravity.TOP)
        addView(child, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, alignment))
    }

fun Context.surface(fill: Int, border: Int = Palette.border.color, thickness: Int = 2): GradientDrawable =
    GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(UiSpace.RADIUS).toFloat()
        setStroke(dp(thickness), border)
    }

// Keep both layers inside the view so the shadow needs no external layout space.
private fun Context.stampedSurface(
    fill: Int, offset: Int, border: Int = Palette.border.color, thickness: Int = 2,
): Drawable = LayerDrawable(arrayOf(
    surface(Palette.shadow.color, thickness = 0),
    surface(fill, border, thickness),
)).apply {
    val depth = dp(offset)
    setLayerInset(0, depth, depth, 0, 0)
    setLayerInset(1, 0, 0, depth, depth)
}

internal fun Context.controlBackground(fill: Palette, offset: Int = 0, border: Int = 1): Drawable {
    val edge = if (fill.accent) Palette.onAccent.color else Palette.border.color
    val focus = if (fill.accent && Palette.dark) Palette.onAccent.color else Palette.focus.color
    val states = StateListDrawable().apply {
        addState(intArrayOf(-android.R.attr.state_enabled), surface(Palette.paper.color, Palette.quiet.color, border))
        addState(intArrayOf(android.R.attr.state_focused),
            if (offset == 0) surface(fill.color, focus, 3) else stampedSurface(fill.color, offset, focus, 3))
        addState(intArrayOf(), if (offset == 0) surface(fill.color, edge, border) else stampedSurface(fill.color, offset, edge))
    }
    return RippleDrawable(ColorStateList.valueOf(if (Palette.dark) 0x36BAC7B8 else 0x261859A5),
        states, surface(Color.WHITE, thickness = 0)).apply {
        if (offset > 0) setLayerInset(findIndexByLayerId(android.R.id.mask), 0, 0, dp(offset), dp(offset))
    }
}

internal fun Button.themeControl(fill: Palette, offset: Int = 0, border: Int = 1, tintIcon: Boolean = true) =
    themed {
        val colors = ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(Palette.quiet.color, if (fill.accent) Palette.onAccent.color else Palette.ink.color),
        )
        background = context.controlBackground(fill, offset, border)
        setTextColor(colors)
        compoundDrawableTintList = if (tintIcon) colors else null
    }

class PaperTexture(private val context: Context) : Drawable() {
    private val grain = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(22, 33, 39, 31) }
    private val barPaint = Paint()
    private var navLeft = 0
    private var navRight = 0
    private var navBottom = 0

    internal fun setNavigationEdges(left: Int, right: Int, bottom: Int) {
        navLeft = left
        navRight = right
        navBottom = bottom
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Palette.paper.color)
        grain.color = Color.argb(22, Color.red(Palette.ink.color), Color.green(Palette.ink.color), Color.blue(Palette.ink.color))
        barPaint.color = Palette.navBar.color
        val step = context.dp(17)
        for (y in bounds.top + step / 2 until bounds.bottom step step) {
            for (x in bounds.left + step / 2 until bounds.right step step) {
                canvas.drawCircle(x.toFloat(), y.toFloat(), context.dp(1) / 1.35f, grain)
            }
        }
        val left = bounds.left.toFloat()
        val right = bounds.right.toFloat()
        val top = bounds.top.toFloat()
        val bottom = bounds.bottom.toFloat()
        if (navLeft > 0) canvas.drawRect(left, top, left + navLeft, bottom, barPaint)
        if (navRight > 0) canvas.drawRect(right - navRight, top, right, bottom, barPaint)
        if (navBottom > 0) canvas.drawRect(left, bottom - navBottom, right, bottom, barPaint)
    }

    override fun setAlpha(alpha: Int) { grain.alpha = alpha.coerceAtMost(22) }
    override fun setColorFilter(colorFilter: ColorFilter?) { grain.colorFilter = colorFilter }
    @Deprecated("Drawable pixel format remains required for platform compatibility.")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

class NavigationIcon(private val target: Screen) : Drawable() {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.ink.color
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private var tint: ColorStateList? = null

    override fun draw(canvas: Canvas) {
        pen.color = tint?.getColorForState(state, tint?.defaultColor ?: Palette.ink.color) ?: Palette.ink.color
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        when (target) {
            Screen.HOME -> canvas.drawPath(Path().apply {
                moveTo(3f, 11f)
                lineTo(12f, 3.5f)
                lineTo(21f, 11f)
                moveTo(5f, 10f)
                lineTo(5f, 19f)
                quadTo(5f, 20.5f, 6.5f, 20.5f)
                lineTo(9.5f, 20.5f)
                lineTo(9.5f, 14f)
                lineTo(14.5f, 14f)
                lineTo(14.5f, 20.5f)
                lineTo(17.5f, 20.5f)
                quadTo(19f, 20.5f, 19f, 19f)
                lineTo(19f, 10f)
            }, pen)
            Screen.REMEMBER -> {
                canvas.drawRoundRect(4f, 4f, 20f, 20f, 2.8f, 2.8f, pen)
                canvas.drawPath(Path().apply {
                    moveTo(13f, 4f)
                    lineTo(13f, 12f)
                    lineTo(15.5f, 10f)
                    lineTo(18f, 12f)
                    lineTo(18f, 4f)
                    moveTo(7.5f, 14f)
                    lineTo(11f, 14f)
                    moveTo(7.5f, 17f)
                    lineTo(16.5f, 17f)
                }, pen)
            }
            Screen.DAY -> {
                canvas.drawRoundRect(3.5f, 6f, 20.5f, 20.5f, 2.8f, 2.8f, pen)
                canvas.drawLine(8f, 4f, 8f, 8f, pen)
                canvas.drawLine(16f, 4f, 16f, 8f, pen)
                canvas.drawLine(4f, 11f, 20f, 11f, pen)
                canvas.drawPath(Path().apply {
                    moveTo(9f, 16f)
                    lineTo(11f, 18f)
                    lineTo(15.5f, 13.5f)
                }, pen)
            }
            Screen.GUIDE_LIST -> {
                canvas.drawCircle(5.5f, 18.5f, 2f, pen)
                canvas.drawCircle(12f, 12f, 2f, pen)
                canvas.drawCircle(18.5f, 5.5f, 2f, pen)
                canvas.drawPath(Path().apply {
                    moveTo(7.5f, 18.5f)
                    lineTo(10f, 18.5f)
                    quadTo(12f, 18.5f, 12f, 16.5f)
                    lineTo(12f, 14f)
                    moveTo(14f, 12f)
                    lineTo(16.5f, 12f)
                    quadTo(18.5f, 12f, 18.5f, 10f)
                    lineTo(18.5f, 7.5f)
                }, pen)
            }
            else -> Unit
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) { pen.alpha = alpha }
    override fun isStateful(): Boolean = tint?.isStateful == true
    override fun onStateChange(state: IntArray): Boolean {
        invalidateSelf()
        return true
    }
    override fun setTintList(tint: ColorStateList?) {
        this.tint = tint
        invalidateSelf()
    }
    override fun setColorFilter(colorFilter: ColorFilter?) { pen.colorFilter = colorFilter }
    @Deprecated("Drawable pixel format remains required for platform compatibility.")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

internal fun TextView.themeText(color: Palette = Palette.ink) = themed { setTextColor(color.color) }

private fun LinearLayout.typeLine(text: String, size: Float, bold: Boolean = false, color: Palette = Palette.ink): TextView =
    TextView(context).apply {
        this.text = text
        textSize = size
        themeText(color)
        if (bold) typeface = semibold
        setLineSpacing(context.dp(2).toFloat(), 1f)
        addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

fun LinearLayout.heading(text: String): TextView = typeLine(text, if (tag == "card") UiType.CARD else UiType.TITLE, true)
    .apply { if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true }

internal fun LinearLayout.sectionTitle(text: String): TextView = typeLine(text, UiType.SECTION, true)
    .apply { if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true }
fun LinearLayout.eyebrow(text: String): TextView = typeLine(text, UiType.SUPPORT, true, Palette.support)
fun LinearLayout.copy(text: String): TextView = typeLine(text, UiType.BODY)
internal fun LinearLayout.supporting(text: String): TextView = typeLine(text, UiType.SUPPORT, color = Palette.support)
fun LinearLayout.status(text: String = ""): TextView = supporting(text).apply {
    accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
        override fun afterTextChanged(s: Editable?) = Unit
    })
}

fun LinearLayout.illustration(resource: Int, size: Int = 72) {
    addView(ImageView(context).apply {
        setImageResource(resource)
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LinearLayout.LayoutParams(context.dp(size), context.dp(size)))
}

fun LinearLayout.illustratedHeading(text: String, resource: Int) {
    val configuration = resources.configuration
    val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; isBaselineAligned = false }
    addView(row)
    row.heading(text).layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    if (configuration.screenWidthDp >= 350 && configuration.fontScale <= 1.3f) row.illustration(resource, 52)
}

internal fun LinearLayout.setupHeading(title: String, description: String, image: Int? = null) {
    if (image != null) {
        illustration(image, 86)
        gap(UiSpace.L)
    }
    heading(title)
    gap(8)
    supporting(description)
}

internal fun LinearLayout.backAndSkip(onBack: () -> Unit, onSkip: (() -> Unit)? = null) {
    if (onSkip == null) {
        action("Back", Tone.SECONDARY, onBack)
        return
    }
    val row = LinearLayout(context).apply {
        orientation = if (resources.configuration.fontScale > 1.45f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        isBaselineAligned = false
    }
    addView(row)
    val back = row.action("Back", Tone.SECONDARY, onBack)
    val skip = row.action("Skip tutorial", Tone.TEXT, onSkip)
    if (row.orientation == LinearLayout.HORIZONTAL) {
        listOf(back, skip).forEach { control ->
            control.layoutParams = (control.layoutParams as LinearLayout.LayoutParams).apply {
                width = 0
                weight = 1f
            }
        }
    }
}

fun LinearLayout.gap(dp: Int = 12) {
    addView(View(context), LinearLayout.LayoutParams(1, context.dp(dp)))
}

fun LinearLayout.toggle(label: String, active: Boolean, onChange: (Boolean) -> Unit): Switch {
    return Switch(context).apply {
        text = label
        textSize = 17f
        minHeight = context.dp(54)
        switchMinWidth = context.dp(56)
        switchPadding = context.dp(12)
        splitTrack = false
        showText = false
        trackTintList = null
        thumbTintList = null
        themed {
            setTextColor(Palette.ink.color)
            trackDrawable = StateListDrawable().apply {
                for ((state, fill) in listOf(android.R.attr.state_checked to Palette.mint, 0 to Palette.paper)) {
                    addState(if (state == 0) intArrayOf() else intArrayOf(state),
                        context.surface(fill.color).apply { setSize(context.dp(52), context.dp(26)) })
                }
            }
            thumbDrawable = context.surface(Palette.surface.color).apply { setSize(context.dp(24), context.dp(24)) }
        }
        isChecked = active
        setOnClickListener { onChange(isChecked) }
        addView(this)
    }
}

fun LinearLayout.card(fill: Palette = Palette.surface, block: LinearLayout.() -> Unit): LinearLayout = LinearLayout(context).apply {
    orientation = LinearLayout.VERTICAL
    tag = "card"
    themed { background = context.stampedSurface(fill.cardColor, 2) }
    val inset = context.dp(UiSpace.L)
    setPadding(inset, inset, inset, inset)
    val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    params.topMargin = context.dp(UiSpace.M)
    this@card.addView(this, params)
    block()
}

fun LinearLayout.action(text: String, tone: Tone = Tone.SECONDARY, onClick: () -> Unit): Button {
    val fill = when (tone) {
        Tone.MIC -> Palette.yellow
        Tone.PRIMARY -> Palette.mint
        Tone.SECONDARY -> Palette.surface
        Tone.TEXT -> Palette.paper
        Tone.LAVENDER -> Palette.lavender
        Tone.BLUE, Tone.KEYBOARD -> Palette.blue
    }
    return Button(context).apply {
        this.text = text
        isAllCaps = false
        textSize = UiType.ACTION
        typeface = semibold
        gravity = Gravity.CENTER
        minHeight = context.dp(if (tone == Tone.PRIMARY) UiSpace.PRIMARY else UiSpace.TARGET)
        minWidth = context.dp(UiSpace.TARGET)
        minimumHeight = minHeight
        stateListAnimator = null
        themeControl(fill, offset = if (tone == Tone.PRIMARY || tone == Tone.MIC) 2 else 0,
            border = if (tone == Tone.TEXT) 0 else 1)
        setPadding(context.dp(UiSpace.M), context.dp(UiSpace.S), context.dp(UiSpace.M), context.dp(UiSpace.S))
        if (tone == Tone.KEYBOARD) {
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_type_question, 0, 0, 0)
            compoundDrawablePadding = context.dp(8)
            val iconSpace = compoundDrawablesRelative[0].intrinsicWidth + compoundDrawablePadding
            setPaddingRelative(paddingStart, paddingTop, paddingEnd + iconSpace, paddingBottom)
        }
        setOnClickListener { onClick() }
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.topMargin = context.dp(UiSpace.S)
        addView(this, params)
    }
}

fun LinearLayout.field(
    label: String, hint: String = "", initial: String = "", lines: Int = 1,
    inputType: Int = InputType.TYPE_CLASS_TEXT,
): EditText {
    gap(UiSpace.M)
    val fieldId = View.generateViewId()
    typeLine(label, UiType.SUPPORT, true).apply {
        labelFor = fieldId
        val optional = label.lastIndexOf(" (Optional)").takeIf { label.endsWith(" (Optional)") }
        if (optional != null) themed {
            setTextColor(Palette.ink.color)
            text = SpannableString(label).apply {
                setSpan(ForegroundColorSpan(Palette.support.color), optional, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(TypefaceSpan("sans-serif"), optional, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }
    return EditText(context).apply {
        id = fieldId
        this.hint = hint
        setText(initial)
        textSize = UiType.BODY
        val flags = if (lines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0
        if (lines > 1) {
            minLines = lines
            gravity = Gravity.TOP or Gravity.START
        } else {
            setSingleLine(true)
        }
        this.inputType = inputType or flags
        minHeight = context.dp(UiSpace.TARGET)
        setPadding(context.dp(UiSpace.M), context.dp(UiSpace.S), context.dp(UiSpace.M), context.dp(UiSpace.S))
        fun fieldBackground(focused: Boolean) =
            context.surface(Palette.surface.color, if (focused) Palette.focus.color else Palette.border.color)
        themed {
            setTextColor(Palette.ink.color)
            setHintTextColor(Palette.quiet.color)
            highlightColor = Palette.focus.color and 0x00FFFFFF or 0x50000000
            background = fieldBackground(hasFocus())
            if (Build.VERSION.SDK_INT >= 29) {
                textCursorDrawable = GradientDrawable().apply {
                    setColor(Palette.focus.color)
                    setSize(context.dp(2), context.dp(24))
                }
            }
        }
        setOnFocusChangeListener { _, focused -> background = fieldBackground(focused) }
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.topMargin = context.dp(UiSpace.XS)
        addView(this, params)
    }
}

internal fun LinearLayout.accessoryRow(anchor: View): LinearLayout {
    val index = indexOfChild(anchor)
    val previous = anchor.layoutParams as LinearLayout.LayoutParams
    removeView(anchor)
    previous.width = ViewGroup.LayoutParams.MATCH_PARENT
    return LinearLayout(context).apply {
        gravity = if (anchor is Button) Gravity.CENTER_VERTICAL else Gravity.TOP
        isBaselineAligned = false
        this@accessoryRow.addView(this, index, previous)
        addView(anchor, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }
}

internal fun Button.accessoryIcon(resource: Int) {
    val size = context.dp(UiSpace.XL)
    val icon = context.getDrawable(resource)?.mutate()?.apply { setBounds(0, 0, size, size) }
    setCompoundDrawablesRelative(icon, null, null, null)
    setPaddingRelative((context.dp(UiSpace.TARGET) - size) / 2, 0, 0, 0)
    layoutParams = LinearLayout.LayoutParams(context.dp(UiSpace.TARGET), context.dp(UiSpace.TARGET)).apply {
        marginStart = context.dp(UiSpace.S)
    }
}

internal fun LinearLayout.iconAction(label: String, icon: Int, onClick: () -> Unit): Button =
    action("", Tone.SECONDARY, onClick).apply {
        contentDescription = label
        accessoryIcon(icon)
    }
