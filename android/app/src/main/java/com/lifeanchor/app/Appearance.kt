package com.lifeanchor.app

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.widget.NumberPicker
import android.widget.TextView
import android.widget.TimePicker

internal enum class Appearance(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("Use device settings");

    fun isDark(configuration: Configuration): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        SYSTEM -> configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
}

private fun Context.appearancePreferences() = getSharedPreferences("lifeanchor-appearance", Context.MODE_PRIVATE)

internal fun Context.appearance(): Appearance {
    val saved = appearancePreferences().getString("mode", null)
    return Appearance.entries.firstOrNull { it.name == saved } ?: Appearance.SYSTEM
}

internal fun Context.saveAppearance(mode: Appearance) {
    appearancePreferences().edit().putString("mode", mode.name).apply()
}

enum class Palette(private val light: Int, private val night: Int, val accent: Boolean = false) {
    paper(0xFFF6F2E5.toInt(), 0xFF191E19.toInt()),
    surface(0xFFFFFDF4.toInt(), 0xFF29332B.toInt()),
    ink(0xFF21271F.toInt(), 0xFFF6F2E5.toInt()),
    quiet(0xFF4D574B.toInt(), 0xFFBCC7BA.toInt()),
    mint(0xFFB9E9A2.toInt(), 0xFFB9E9A2.toInt(), true),
    yellow(0xFFFFDB75.toInt(), 0xFFFFDB75.toInt(), true),
    lavender(0xFFE9E0F9.toInt(), 0xFFCBBBE3.toInt(), true),
    blue(0xFFD9EEF5.toInt(), 0xFFB8DCE5.toInt(), true),
    onAccent(0xFF21271F.toInt(), 0xFF21271F.toInt()),
    border(0xFF737E6E.toInt(), 0xFF9AA897.toInt()),
    divider(0xFFCDD4C5.toInt(), 0xFF536455.toInt()),
    disabled(0xFFE8EBE2.toInt(), 0xFF303B31.toInt()),
    selected(0xFFE3F1DA.toInt(), 0xFF354A38.toInt()),
    transparent(0, 0),
    focus(0xFF1859A5.toInt(), 0xFFA4D4FF.toInt()),
    navBar(0xFF21271F.toInt(), 0xFF101610.toInt()),
    shadow(0xFF21271F.toInt(), 0xFF101610.toInt());

    val color: Int get() = if (dark) night else light
    val cardColor: Int get() = if (!dark) light else when (this) {
        mint -> 0xFF304333.toInt()
        blue -> 0xFF2A3C41.toInt()
        lavender -> 0xFF3C3547.toInt()
        else -> night
    }

    companion object {
        internal var dark = false
    }
}

internal fun Activity.prepareAppearance() {
    Palette.dark = appearance().isDark(resources.configuration)
}

@Suppress("DEPRECATION")
internal fun Activity.applyAppearance(panel: View? = null) {
    prepareAppearance()
    val decor = window.decorView
    if (Build.VERSION.SDK_INT >= 29) {
        decor.isForceDarkAllowed = false
        panel?.isForceDarkAllowed = false
    }
    if (Build.VERSION.SDK_INT >= 30) {
        val lightStatus = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
        val mask = lightStatus or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (Palette.dark) 0 else lightStatus, mask)
    } else {
        window.statusBarColor = Palette.paper.color
        window.navigationBarColor = Palette.navBar.color
        val flags = decor.systemUiVisibility and (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).inv()
        decor.systemUiVisibility = flags or if (Palette.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    }
    decor.refreshPalette()
    panel?.refreshPalette()
}

internal fun Context.platformAppearance() = ContextThemeWrapper(
    this, if (Palette.dark) R.style.Theme_LifeAnchor_Dark else R.style.Theme_LifeAnchor_Base,
)

internal fun TimePicker.themePicker() = themed { recolorPicker() }

private fun View.recolorPicker() {
    if (Build.VERSION.SDK_INT >= 29 && this is NumberPicker) textColor = Palette.ink.color
    if (this is TextView) setTextColor(Palette.ink.color)
    if (this is ViewGroup) for (i in 0 until childCount) getChildAt(i).recolorPicker()
}

internal fun <T : View> T.themed(update: T.() -> Unit): T = apply {
    setTag(R.id.apply_palette, { update(this) })
    update(this)
}

private fun View.refreshPalette() {
    (getTag(R.id.apply_palette) as? Function0<*>)?.invoke()
    if (this is ViewGroup) for (i in 0 until childCount) getChildAt(i).refreshPalette()
    invalidate()
}
