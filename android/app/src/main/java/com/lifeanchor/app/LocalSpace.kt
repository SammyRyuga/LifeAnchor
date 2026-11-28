package com.lifeanchor.app

import android.content.Context
import java.security.MessageDigest
import java.util.UUID

internal enum class SetupStage { WELCOME, LANGUAGE, TUTORIAL, ROLE, PROFILE, COMPLETE }
internal enum class ProfileRole { PERSONAL, HELPER }

internal fun accountSpace(endpoint: String, userId: String): String {
    val uuid = UUID.fromString(userId).toString()
    val bytes = MessageDigest.getInstance("SHA-256").digest("$endpoint\n$uuid".toByteArray(Charsets.UTF_8))
    return "account-" + bytes.joinToString("") { "%02x".format(it) }
}

internal data class LocalSpace(val id: String, val usesLegacyFiles: Boolean) {
    val suffix: String get() = if (usesLegacyFiles) "" else "-$id"

    companion object {
        private val phone = LocalSpace("device", usesLegacyFiles = true)

        // v1.2.5 never recorded a local owner. Keep those files in the phone profile.
        internal fun forAccount(account: String?): LocalSpace =
            account?.let { LocalSpace(it, usesLegacyFiles = false) } ?: phone

        fun current(context: Context): LocalSpace = forAccount(CloudLunch.get(context).localAccountSpace)
    }
}
