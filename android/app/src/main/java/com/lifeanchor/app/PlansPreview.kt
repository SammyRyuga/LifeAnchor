package com.lifeanchor.app

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout

internal fun MainActivity.renderPlansPreview() = with(content) {
    heading("Plans & Subscription")
    gap(UiSpace.XS)
    supporting("Essential assistance and accessibility features stay free.")
    card(Palette.mint) {
        heading("LifeAnchor Free")
        gap(UiSpace.XS)
        heading("₹0").textSize = UiType.TITLE
        gap(UiSpace.XS)
        supporting("Everyday assistance for you and one trusted person.")
        planFeatures(listOf(
            "Personal memories", "Voice and typed questions", "Daily timeline", "Guided routines",
            "Basic family sharing", "Accessibility features", "Essential reminders",
        ))
    }
    card {
        heading("LifeAnchor Family Plus")
        gap(UiSpace.XS)
        eyebrow("Planned")
        heading("Proposed price ₹149/month").textSize = UiType.SECTION
        gap(UiSpace.XS)
        supporting("Family Plus is unavailable for purchase.")
        planFeatures(listOf(
            "Multiple trusted caregivers", "Optional secure backups", "Expanded family synchronization",
            "Extended care summaries", "Additional family administration",
        ))
    }
    action("Back to Profile") { navigate(Screen.PROFILE) }
}

private fun LinearLayout.planFeatures(features: List<String>) {
    gap(UiSpace.M)
    for (feature in features) {
        val row = LinearLayout(context).apply { isBaselineAligned = false }
        addView(row)
        row.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_plan_check)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            themed { imageTintList = ColorStateList.valueOf(Palette.ink.color) }
        }, LinearLayout.LayoutParams(context.dp(22), context.dp(22)).apply {
            marginEnd = context.dp(UiSpace.S)
            topMargin = context.dp(UiSpace.XS)
        })
        row.copy(feature).layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        gap(UiSpace.XS)
    }
}
