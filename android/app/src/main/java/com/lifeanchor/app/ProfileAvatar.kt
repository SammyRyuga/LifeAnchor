package com.lifeanchor.app

import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.widget.Button
import android.widget.LinearLayout
import java.util.Locale

internal enum class ProfileAvatar(val label: String, val artwork: Int) {
    SUNRISE("Sunrise", R.drawable.avatar_sunrise),
    MEADOW("Meadow", R.drawable.avatar_meadow),
    SKY("Sky", R.drawable.avatar_sky),
    PEACH("Peach", R.drawable.avatar_peach),
    INDIGO("Indigo", R.drawable.avatar_indigo),
    ROSE("Rose", R.drawable.avatar_rose);

    val key: String get() = name.lowercase(Locale.ROOT)

    companion object {
        fun fromKey(key: String?): ProfileAvatar = entries.firstOrNull { it.key == key } ?: SUNRISE
    }
}

internal fun MainActivity.chooseProfilePicture() {
    openPanel("Choose profile picture") { dialog ->
        val connected = cloud.signedIn
        copy(if (connected) "Your picture appears on family invitations you create." else "Choose a picture for this phone’s profile.")
        var selected = if (connected) cloud.profileAvatar else store.profileAvatar
        val tiles = mutableMapOf<ProfileAvatar, Button>()
        val feedback = status()
        fun showSelection() {
            tiles.forEach { (avatar, tile) ->
                val active = avatar == selected
                tile.isSelected = active
                tile.background = RippleDrawable(
                    ColorStateList.valueOf(0x261859A5),
                    context.surface(if (active) Palette.mint else Palette.surface, thickness = if (active) 3 else 1),
                    null,
                )
            }
            feedback.text = "${selected.label} selected."
        }
        val columns = if (resources.configuration.screenWidthDp >= 360 && resources.configuration.fontScale <= 1.25f) 2 else 1
        ProfileAvatar.entries.chunked(columns).forEach { avatars ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            avatars.forEachIndexed { index, avatar ->
                tiles[avatar] = row.action(avatar.label) {
                    selected = avatar
                    showSelection()
                }.apply {
                    minWidth = 0
                    minimumWidth = 0
                    minHeight = dp(96)
                    setCompoundDrawablesRelativeWithIntrinsicBounds(0, avatar.artwork, 0, 0)
                    compoundDrawablePadding = dp(3)
                    layoutParams = (layoutParams as LinearLayout.LayoutParams).apply {
                        width = 0
                        weight = 1f
                        if (index > 0) marginStart = dp(8)
                    }
                }
            }
        }
        showSelection()
        lateinit var save: Button
        lateinit var cancel: Button
        save = action("Save picture", Tone.PRIMARY) {
            val choice = selected
            if (!connected) {
                store.profileAvatar = choice
                navigate(Screen.PROFILE)
                content.status("Profile picture saved.")
                return@action
            }
            save.isEnabled = false
            cancel.isEnabled = false
            dialog.setCancelable(false)
            tiles.values.forEach { it.isEnabled = false }
            feedback.text = "Saving your picture…"
            cloudWork(feedback, { cloud.setProfileAvatar(choice) }) { result ->
                save.isEnabled = true
                cancel.isEnabled = true
                dialog.setCancelable(true)
                tiles.values.forEach { it.isEnabled = true }
                result.onSuccess {
                    navigate(Screen.PROFILE)
                    content.status("Profile picture saved.")
                }.onFailure { feedback.text = cloudFeedback(it) }
            }
        }
        cancel = action("Cancel", Tone.TEXT) { dialog.cancel() }
    }
}
