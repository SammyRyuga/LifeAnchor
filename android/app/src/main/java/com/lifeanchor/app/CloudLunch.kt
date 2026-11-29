package com.lifeanchor.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.security.KeyStore
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

const val LUNCH_KEY = "meal:LUNCH"

internal val familyConnectionAvailable: Boolean
    get() = BuildConfig.LIFE_ANCHOR_INTERNAL_BACKEND || BuildConfig.LIFE_ANCHOR_URL.isNotBlank()

internal const val FAMILY_CONNECTION_UNAVAILABLE =
    "Family sharing is temporarily unavailable. You can still use your memories, day, and routines on this phone."

enum class CloudRole(val title: String, val description: String) {
    ASHA("Family starter", "Find saved memories, check your day, and follow routines. Invite one person you trust to help."),
    PRIYA("Trusted person", "Reply when someone you support asks for help through Family sharing."),
}

class CloudProblem(message: String) : Exception(message)
internal enum class RegistrationResult { SIGNED_IN, CHECK_EMAIL }

internal data class InvitationPreview(
    val household: String,
    val name: String,
    val avatar: ProfileAvatar,
    val expiresAt: Long,
    val previousHousehold: String?,
)

private class CloudHttpError(val status: Int, val code: String) : IOException()

class CloudLunch private constructor(private val context: Context) {
    internal val worker = Executors.newSingleThreadExecutor()
    private val prefs = context.getSharedPreferences("connected-lunch", Context.MODE_PRIVATE)
    @Volatile private var session: LunchSession? = restore()
    val role: CloudRole? get() = session?.role
    val displayName: String? get() = session?.displayName
    internal val profileAvatar: ProfileAvatar get() = session?.auth?.avatar ?: ProfileAvatar.SUNRISE
    val signedIn: Boolean get() = session != null
    val reconnectRequired: Boolean get() = session == null && prefs.getBoolean("connected", false)
    internal val localAccountSpace: String?
        get() = session?.let { accountSpace(it.endpoint, it.auth.userId) } ?: prefs.getString("local-account-space", null)
    internal val alertScope: String?
        get() = session?.let { current ->
            val household = current.household ?: return null
            val role = current.role ?: return null
            "${current.endpoint}/$household/${role.name}"
        }

    private fun accountEndpoint(project: String, publishableKey: String): String {
        val endpoint = validateProject(project)
        if (!Regex("^sb_publishable_[A-Za-z0-9_-]+$").matches(publishableKey)) {
            throw CloudProblem(connectionConfigurationMessage("Enter the Supabase publishable key."))
        }
        return endpoint
    }

    internal fun signUp(project: String, publishableKey: String, email: String, password: String): RegistrationResult {
        val endpoint = accountEndpoint(project, publishableKey)
        if (email.isBlank() || password.length < 8) throw CloudProblem("Enter an email and a password of at least eight characters.")
        val settings = JSONObject(request(endpoint, publishableKey, null, "/auth/v1/settings"))
        if (settings.optBoolean("disable_signup")) {
            throw CloudProblem("Account sign-up is unavailable right now. You can still log in with an existing account.")
        }
        val response = try {
            JSONObject(request(endpoint, publishableKey, null, "/auth/v1/signup", "POST",
                JSONObject().put("email", email).put("password", password)))
        } catch (error: CloudHttpError) {
            when (error.code) {
                "email_exists", "user_already_exists" -> throw CloudProblem("Couldn’t create this account. Log in if you’ve already registered.")
                "email_address_invalid", "validation_failed" -> throw CloudProblem("Check your email and password and try again.")
                "weak_password" -> throw CloudProblem("Choose a stronger password.")
                "over_request_rate_limit" -> throw CloudProblem("Wait a little before trying again.")
                "signup_disabled", "email_provider_disabled", "email_address_not_authorized", "unexpected_failure" ->
                    throw CloudProblem("Account sign-up is unavailable right now. You can still log in with an existing account.")
                else -> throw error
            }
        }
        if (response.optString("access_token").isBlank()) {
            if (!settings.optBoolean("mailer_autoconfirm")) return RegistrationResult.CHECK_EMAIL
            throw CloudProblem("We couldn’t open your session. Try logging in with your email and password.")
        }
        save(loadMembership(LunchSession(endpoint, publishableKey, null, null, null, readAuth(response))))
        return RegistrationResult.SIGNED_IN
    }

    fun signIn(project: String, publishableKey: String, email: String, password: String) {
        val endpoint = accountEndpoint(project, publishableKey)
        if (email.isBlank() || password.isBlank()) throw CloudProblem("Enter your account email and password.")
        val auth = try {
            token(endpoint, publishableKey, "password", JSONObject().put("email", email).put("password", password))
        } catch (error: CloudHttpError) {
            if (error.code == "email_not_confirmed") throw CloudProblem("Confirm your email, then try logging in again.")
            if (error.status in setOf(400, 401, 403)) throw CloudProblem("Couldn’t log in. Check your email and password and try again.")
            throw error
        }
        save(loadMembership(LunchSession(endpoint, publishableKey, null, null, null, auth)))
    }

    internal fun sendRecoveryCode(email: String) {
        val key = BuildConfig.LIFE_ANCHOR_PUBLISHABLE_KEY
        val endpoint = accountEndpoint(BuildConfig.LIFE_ANCHOR_URL, key)
        try {
            request(endpoint, key, null, "/auth/v1/recover", "POST", JSONObject().put("email", email))
        } catch (error: CloudHttpError) {
            if (error.status !in setOf(400, 404, 422, 429)) throw error
        }
    }

    internal fun changePasswordWithCode(email: String, code: String, password: String) {
        val key = BuildConfig.LIFE_ANCHOR_PUBLISHABLE_KEY
        val endpoint = accountEndpoint(BuildConfig.LIFE_ANCHOR_URL, key)
        val response = try {
            JSONObject(request(endpoint, key, null, "/auth/v1/verify", "POST",
                JSONObject().put("type", "recovery").put("email", email).put("token", code)))
        } catch (error: CloudHttpError) {
            if (error.status in setOf(400, 401, 403, 404, 422, 429)) {
                throw CloudProblem("That code couldn’t be used. Check the code or request a new one.")
            }
            throw error
        }
        val access = response.optString("access_token")
        if (access.isBlank()) throw CloudProblem("That code couldn’t be used. Request a new one.")
        try {
            request(endpoint, key, access, "/auth/v1/user", "PUT", JSONObject().put("password", password))
        } catch (_: IOException) {
            throw CloudProblem("We couldn’t confirm the password change. Try logging in or request a new code.")
        }
    }

    private fun loadMembership(current: LunchSession): LunchSession {
        val rows = JSONArray(request(current, "/rest/v1/lifeanchor_members?select=household_id,role,display_name&limit=2"))
        if (rows.length() == 0) return current.copy(household = null, role = null, displayName = null)
        if (rows.length() != 1) throw CloudProblem("This account needs one household assignment.")
        val membership = rows.getJSONObject(0)
        val role = when (membership.getString("role")) {
            "asha" -> CloudRole.ASHA
            "priya" -> CloudRole.PRIYA
            else -> throw CloudProblem("This account needs a household role.")
        }
        return current.copy(household = membership.getString("household_id"), role = role,
            displayName = membership.getString("display_name").trim())
    }

    internal fun connectHousehold(name: String, invite: String?, preview: InvitationPreview?) {
        if (name.trim().length !in 1..40) throw CloudProblem("Enter a name between 1 and 40 characters.")
        val code = invite?.let {
            FamilyInvitation.parseCode(it) ?: throw CloudProblem("Enter the invitation code you received.")
        }
        if (code != null && preview == null) throw CloudProblem("Review the invitation before joining.")
        val previousScope = alertScope
        val updated = withSession { current ->
            val expected = try {
                val response = request(current, "/rest/v1/rpc/lifeanchor_change_household", "POST", JSONObject()
                    .put("display_name", name.trim()).put("invite_code", code ?: JSONObject.NULL)
                    .put("expected_household", preview?.household ?: JSONObject.NULL)
                    .put("replace_household", preview?.previousHousehold ?: JSONObject.NULL))
                JSONArray("[$response]").getString(0)
            } catch (error: CloudHttpError) {
                throw familyConnectionError(error)
            }
            val membership = loadMembership(current)
            val expectedRole = if (code == null) CloudRole.ASHA else CloudRole.PRIYA
            if (membership.household != expected || membership.role != expectedRole ||
                (preview != null && expected != preview.household)
            ) throw CloudProblem("The family connection couldn’t be confirmed. Log in again to check your account.")
            membership
        }
        save(updated)
        val updatedScope = alertScope
        if (previousScope != null && previousScope != updatedScope) {
            val alerts = LifeNotifications(context)
            if (alerts.familyAlerts(previousScope)) {
                if (updatedScope != null) alerts.enableFamilyAlerts(updatedScope) else alerts.disableFamilyAlerts()
            }
        }
    }

    fun createInvite(): String = withSession { current ->
        try {
            val result = request(current, "/rest/v1/rpc/lifeanchor_create_invite", "POST", JSONObject())
            JSONArray("[$result]").getString(0)
        } catch (error: CloudHttpError) {
            if (error.code == "23505") throw CloudProblem("Your trusted person is already connected.")
            throw error
        }
    }

    internal fun setProfileAvatar(avatar: ProfileAvatar) = withSession { current ->
        request(current, "/auth/v1/user", "PUT",
            JSONObject().put("data", JSONObject().put("lifeanchor_avatar", avatar.key)))
        save(current.copy(auth = current.auth.copy(avatar = avatar)))
    }

    internal fun invitationPreview(invite: String): InvitationPreview = withSession { current ->
        val code = FamilyInvitation.parseCode(invite)
            ?: throw CloudProblem("Enter the invitation code you received.")
        try {
            val details = JSONObject(request(current, "/rest/v1/rpc/lifeanchor_family_invitation", "POST",
                JSONObject().put("invite_code", code)))
            if (details.getString("role") != "priya") throw CloudProblem("This invitation is for a different role.")
            InvitationPreview(details.getString("household_id"), details.getString("display_name"),
                ProfileAvatar.fromKey(details.optString("avatar")), details.getLong("expires_at"),
                details.optString("previous_household").takeUnless { details.isNull("previous_household") })
        } catch (error: CloudHttpError) {
            throw familyConnectionError(error)
        }
    }

    private fun familyConnectionError(error: CloudHttpError): Exception = when (error.code) {
        "22023" -> CloudProblem("This invitation could not be used. Check the code or ask for a new invitation.")
        "23505" -> CloudProblem("This account already belongs to a family that can’t be replaced here. To use another account, go to Family sharing and sign out.")
        "42501" -> CloudProblem("Log in with a confirmed email account to connect a family.")
        "PGRST202", "42883" -> CloudProblem("This Family sharing update isn’t available on the server yet.")
        else -> error
    }

    fun signOut() {
        val previous = session
        clear()
        if (previous != null) worker.execute {
            runCatching {
                request(previous.endpoint, previous.key, previous.auth.access, "/auth/v1/logout?scope=local", "POST")
            }
        }
    }

    fun questions(day: LocalDate? = null, key: String? = null): List<Question> = withSession { current ->
        val household = current.household ?: throw CloudProblem("Connect a household first.")
        val dayFilter = if (day == null) "" else "&household_day=eq.$day"
        val scope = "household_id=eq.$household$dayFilter"
        val order = "&order=asked_at.desc&limit=100"
        val lunch = if (key == null || key == LUNCH_KEY) {
            val rows = JSONArray(request(current, "/rest/v1/lifeanchor_lunch_questions?$scope" +
                "&select=id,household_day,language,asked_at,lifeanchor_lunch_replies(outcome,lunch_time,source_name,reported_at)$order"))
            List(rows.length()) { readLunchQuestion(rows.getJSONObject(it)) }
        } else emptyList()
        if (key == LUNCH_KEY) return@withSession lunch

        val keyFilter = key?.let { "&question_key=eq.${URLEncoder.encode(it, "UTF-8").replace("+", "%20")}" }.orEmpty()
        val shared = try {
            val rows = JSONArray(request(current, "/rest/v1/lifeanchor_shared_questions?$scope$keyFilter" +
                "&select=id,question_key,question_text,household_day,asked_at,lifeanchor_shared_replies(answer_text,source_name,reported_at)$order"))
            List(rows.length()) { readSharedQuestion(rows.getJSONObject(it)) }
        } catch (error: CloudHttpError) {
            if (error.code !in setOf("PGRST205", "42P01")) throw error
            emptyList()
        }
        (lunch + shared).sortedByDescending { it.askedAt }.take(100)
    }

    internal fun familyPartner(): String? = withSession { current ->
        val response = request(current, "/rest/v1/rpc/lifeanchor_family_partner", "POST", JSONObject())
        JSONArray("[$response]").let { if (it.isNull(0)) null else it.getString(0) }
    }

    fun share(key: String, text: String, day: LocalDate, language: Language): Question? {
        if (role != CloudRole.ASHA) throw CloudProblem("Use the account that asks questions to share this.")
        return try {
            withSession { current ->
                val body = JSONObject()
                    .put("household_id", current.household)
                    .put("household_day", day.toString())
                    .put("sharing_confirmed", true)
                if (key == LUNCH_KEY) {
                    body.put("language", if (language == Language.HINDI) "hi" else "en")
                    request(current, "/rest/v1/lifeanchor_lunch_questions", "POST", body)
                } else {
                    body.put("question_key", key).put("question_text", text)
                    request(current, "/rest/v1/lifeanchor_shared_questions", "POST", body)
                }
            }
            null
        } catch (error: CloudHttpError) {
            if (error.code == "23505") {
                questions(day, key).firstOrNull() ?: throw error
            } else if (error.code in setOf("PGRST205", "42P01")) {
                throw CloudProblem("Sharing this kind of question isn’t available on this server yet.")
            } else if (error.status == 403) {
                throw CloudProblem("Couldn’t share this question. Ask again to check today’s date and your connection.")
            } else {
                throw error
            }
        }
    }

    fun reply(question: Question, time: LocalTime?, message: String?) {
        if (role != CloudRole.PRIYA) throw CloudProblem("Use the trusted person’s account to reply.")
        try {
            withSession { current ->
                val body = JSONObject().put("question_id", question.id)
                if (question.key == LUNCH_KEY) {
                    body.put("outcome", if (time == null) "unconfirmed" else "confirmed")
                        .put("lunch_time", time?.format(minuteFormat) ?: JSONObject.NULL)
                    request(current, "/rest/v1/lifeanchor_lunch_replies", "POST", body)
                } else {
                    body.put("answer_text", message ?: JSONObject.NULL)
                    request(current, "/rest/v1/lifeanchor_shared_replies", "POST", body)
                }
            }
        } catch (error: CloudHttpError) {
            when {
                error.code == "23505" -> throw CloudProblem("A reply is already saved. Go back and refresh the inbox.")
                error.status == 403 -> throw CloudProblem("This reply couldn’t be saved. Check that the request is still available.")
                else -> throw error
            }
        }
    }

    private fun readLunchQuestion(row: JSONObject): Question {
        val reply = row.optJSONObject("lifeanchor_lunch_replies")
        return Question(
            id = row.getString("id"),
            key = LUNCH_KEY,
            text = if (row.getString("language") == "hi") "क्या मैंने आज दोपहर का खाना खाया?" else "Did I have lunch today?",
            day = row.getString("household_day"),
            askedAt = Instant.parse(row.getString("asked_at")).toEpochMilli(),
            replyAt = reply?.let { Instant.parse(it.getString("reported_at")).toEpochMilli() },
            author = reply?.getString("source_name").orEmpty(),
            lunchTime = reply?.takeUnless { it.isNull("lunch_time") }?.let {
                LocalTime.parse(it.getString("lunch_time")).format(minuteFormat)
            },
            unconfirmed = reply?.getString("outcome") == "unconfirmed",
        )
    }

    private fun readSharedQuestion(row: JSONObject): Question {
        val reply = row.optJSONObject("lifeanchor_shared_replies")
        return Question(
            id = row.getString("id"),
            key = row.getString("question_key"),
            text = row.getString("question_text"),
            day = row.getString("household_day"),
            askedAt = Instant.parse(row.getString("asked_at")).toEpochMilli(),
            reply = reply?.takeUnless { it.isNull("answer_text") }?.getString("answer_text"),
            replyAt = reply?.let { Instant.parse(it.getString("reported_at")).toEpochMilli() },
            author = reply?.getString("source_name").orEmpty(),
            unconfirmed = reply?.isNull("answer_text") == true,
        )
    }

    private fun <T> withSession(work: (LunchSession) -> T): T {
        val previous = session ?: throw CloudProblem("Sign in again to continue.")
        val current = if (previous.auth.expiresAt <= Instant.now().epochSecond + 30) refresh(previous) else previous
        return try {
            work(current)
        } catch (error: CloudHttpError) {
            if (error.status != 401) throw error
            work(refresh(current))
        }
    }

    private fun refresh(previous: LunchSession): LunchSession {
        val auth = try {
            token(previous.endpoint, previous.key, "refresh_token", JSONObject().put("refresh_token", previous.auth.refresh))
        } catch (error: CloudHttpError) {
            if (error.status in setOf(400, 401, 403)) {
                clear(keepConnected = true)
                throw CloudProblem("Your connection expired. Open Family sharing to sign in again.")
            }
            throw error
        }
        if (auth.userId != previous.auth.userId) {
            clear(keepConnected = true)
            throw CloudProblem("Your connection changed. Open Family sharing to log in again.")
        }
        return previous.copy(auth = auth.copy(avatar = auth.avatar ?: previous.auth.avatar)).also(::save)
    }

    private fun token(endpoint: String, key: String, grant: String, body: JSONObject): LunchAuth {
        val response = JSONObject(request(endpoint, key, null, "/auth/v1/token?grant_type=$grant", "POST", body))
        return readAuth(response)
    }

    private fun readAuth(response: JSONObject): LunchAuth {
        val user = response.getJSONObject("user")
        val avatar = ProfileAvatar.fromKey(user.optJSONObject("user_metadata")?.optString("lifeanchor_avatar"))
        val userId = java.util.UUID.fromString(user.getString("id")).toString()
        return LunchAuth(response.getString("access_token"), response.getString("refresh_token"), response.getLong("expires_at"), avatar, userId)
    }

    private fun request(session: LunchSession, path: String, method: String = "GET", body: JSONObject? = null): String =
        request(session.endpoint, session.key, session.auth.access, path, method, body)

    private fun request(
        endpoint: String, key: String, access: String?, path: String, method: String = "GET", body: JSONObject? = null,
    ): String {
        val connection = URI(endpoint + path).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("apikey", key)
            connection.setRequestProperty("Accept", "application/json")
            if (access != null) connection.setRequestProperty("Authorization", "Bearer $access")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (path.startsWith("/rest/v1/lifeanchor_lunch_") || path.startsWith("/rest/v1/lifeanchor_shared_")) {
                    connection.setRequestProperty("Prefer", "return=minimal")
                }
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val message = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val code = runCatching {
                    val details = JSONObject(message)
                    details.optString("error_code").ifBlank { details.optString("code") }
                }.getOrDefault("")
                throw CloudHttpError(status, code)
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun validateProject(value: String): String {
        val project = runCatching { URI(value.trim().removeSuffix("/")) }.getOrNull()
            ?: throw CloudProblem(connectionConfigurationMessage("Enter the Supabase project URL."))
        val hosted = project.scheme == "https" && project.port == -1 &&
            project.host?.matches(Regex("[a-z0-9]+\\.supabase\\.co")) == true
        val local = BuildConfig.LIFE_ANCHOR_INTERNAL_BACKEND &&
            project.scheme == "http" && project.host == "127.0.0.1" && project.port in 1..65535
        if (!(hosted || local) || project.userInfo != null || project.path != "" ||
            project.query != null || project.fragment != null) {
            throw CloudProblem(connectionConfigurationMessage("Enter the project URL from Supabase."))
        }
        return project.toString()
    }

    private fun connectionConfigurationMessage(internal: String) =
        if (BuildConfig.LIFE_ANCHOR_INTERNAL_BACKEND) internal else FAMILY_CONNECTION_UNAVAILABLE

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private fun save(value: LunchSession) {
        val payload = JSONObject().put("endpoint", value.endpoint).put("key", value.key)
            .put("household", value.household).put("role", value.role?.name)
            .put("displayName", value.displayName)
            .put("avatar", value.auth.avatar?.key)
            .put("userId", value.auth.userId)
            .put("access", value.auth.access).put("refresh", value.auth.refresh).put("expires", value.auth.expiresAt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(true)) }
        val saved = cipher.iv + cipher.doFinal(payload.toString().toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString("session", Base64.encodeToString(saved, Base64.NO_WRAP))
            .putString("local-account-space", accountSpace(value.endpoint, value.auth.userId))
            .putBoolean("connected", true).commit())
        session = value
    }

    private fun restore(): LunchSession? {
        val encoded = prefs.getString("session", null) ?: return null
        return runCatching {
            val saved = Base64.decode(encoded, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, saved.copyOfRange(0, 12)))
            }
            val json = JSONObject(cipher.doFinal(saved.copyOfRange(12, saved.size)).toString(Charsets.UTF_8))
            val access = json.getString("access")
            // Older encrypted sessions stored only the issuer's token, which already includes the user ID.
            val userId = json.optString("userId").ifBlank {
                val claims = Base64.decode(access.split('.')[1], Base64.URL_SAFE or Base64.NO_WRAP)
                JSONObject(claims.toString(Charsets.UTF_8)).getString("sub")
            }
            LunchSession(validateProject(json.getString("endpoint")), json.getString("key"),
                json.optString("household").takeIf(String::isNotBlank),
                json.optString("role").takeIf(String::isNotBlank)?.let(CloudRole::valueOf),
                json.optString("displayName").takeIf(String::isNotBlank),
                LunchAuth(access, json.getString("refresh"), json.getLong("expires"),
                    ProfileAvatar.fromKey(json.optString("avatar")), java.util.UUID.fromString(userId).toString()))
        }.getOrNull()
    }

    private fun clear(keepConnected: Boolean = false) {
        val edit = prefs.edit().remove("session").putBoolean("connected", keepConnected)
        val scope = localAccountSpace
        if (keepConnected && scope != null) edit.putString("local-account-space", scope)
        else edit.remove("local-account-space")
        check(edit.commit())
        session = null
        if (!keepConnected) LifeNotifications(context).disableFamilyAlerts()
    }

    private data class LunchAuth(
        val access: String, val refresh: String, val expiresAt: Long, val avatar: ProfileAvatar?, val userId: String,
    )
    private data class LunchSession(
        val endpoint: String, val key: String, val household: String?, val role: CloudRole?, val displayName: String?,
        val auth: LunchAuth,
    )

    companion object {
        private const val KEY_ALIAS = "life-anchor-connected-lunch"
        private val minuteFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        private var instance: CloudLunch? = null

        @Synchronized
        fun get(context: Context): CloudLunch = instance ?: CloudLunch(context.applicationContext).also { instance = it }
    }
}
