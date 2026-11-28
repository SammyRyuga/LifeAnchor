package com.lifeanchor.app

internal fun MainActivity.renderPlansPreview() = with(content) {
    heading("Plan preview")
    copy("Essential assistance and accessibility features stay free.")
    card(Palette.mint) {
        heading("Life Anchor Free")
        copy("₹0")
        copy(listOf(
            "Personal memories",
            "Voice and typed questions",
            "Daily timeline",
            "Guided routines",
            "Basic family sharing",
            "Accessibility settings",
            "Essential reminders",
        ).joinToString("\n") { "• $it" })
    }
    card {
        heading("Life Anchor Family Plus")
        copy("Proposed price ₹149/month")
        copy("Planned offering. There is no purchase option yet.")
        copy(listOf(
            "Multiple trusted caregivers",
            "Optional secure backups",
            "Expanded family synchronization",
            "Extended care summaries",
            "Additional family administration capabilities",
        ).joinToString("\n") { "• $it" })
    }
}
