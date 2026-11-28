package com.lifeanchor.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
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

enum class CloudRole(val title: String, val description: String) {
    ASHA("Family starter", "You can share lunch questions and invite one trusted person."),
    PRIYA("Trusted person", "You can see and reply to the lunch questions shared with you."),
}

class CloudProblem(message: String) : Exception(message)

private class CloudHttpError(val status: Int, val code: String) : IOException()

class CloudLunch private constructor(private val context: Context) {
    internal val worker = Executors.newSingleThreadExecutor()
    private val prefs = context.getSharedPreferences("connected-lunch", Context.MODE_PRIVATE)
    private val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    @Volatile private var session: LunchSession? = restore()
    val role: CloudRole? get() = session?.role
    val displayName: String? get() = session?.displayName
    val signedIn: Boolean get() = session != null
    val reconnectRequired: Boolean get() = session == null && prefs.getBoolean("connected", false)
    internal val alertScope: String?
        get() = session?.let { current ->
            val household = current.household ?: return null
            val role = current.role ?: return null
            "${current.endpoint}/$household/${role.name}"
        }

    fun signIn(project: String, publishableKey: String, email: String, password: String) {
        val endpoint = validateProject(project)
        if (!Regex("^sb_publishable_[A-Za-z0-9_-]+$").matches(publishableKey)) {
            throw CloudProblem("Enter the Supabase publishable key.")
        }
        if (email.isBlank() || password.isBlank()) throw CloudProblem("Enter your account email and password.")
        val auth = try {
            token(endpoint, publishableKey, "password", JSONObject().put("email", email).put("password", password))
        } catch (error: CloudHttpError) {
            if (error.status in setOf(400, 401, 403)) throw CloudProblem("Sign-in failed. Check the project and account details.")
            throw error
        }
        save(loadMembership(LunchSession(endpoint, publishableKey, null, null, null, auth)))
    }

    private fun loadMembership(current: LunchSession): LunchSession {
        val rows = JSONArray(request(current, "/rest/v1/lifeanchor_members?select=household_id,role,display_name&limit=2"))
        if (rows.length() == 0) return current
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

    fun connectHousehold(name: String, invite: String?) {
        if (name.trim().length !in 1..40) throw CloudProblem("Enter a name between 1 and 40 characters.")
        val code = invite?.let {
            FamilyInvitation.parseCode(it) ?: throw CloudProblem("Enter the invitation code you received.")
        }
        try {
            withSession { current ->
                request(current, "/rest/v1/rpc/lifeanchor_connect_household", "POST", JSONObject()
                    .put("display_name", name.trim()).put("invite_code", code ?: JSONObject.NULL))
            }
        } catch (error: CloudHttpError) {
            if (error.code !in setOf("22023", "23505")) throw error
            if (error.code == "22023") throw CloudProblem("This invitation is invalid or has expired.")
            // A previous attempt may have connected the account before its response was lost.
        }
        val updated = withSession(::loadMembership)
        if (updated.household == null) throw CloudProblem("Couldn’t connect this household. Check the invitation and try again.")
        save(updated)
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

    fun invitationSender(invite: String): String = withSession { current ->
        val code = FamilyInvitation.parseCode(invite)
            ?: throw CloudProblem("Enter the invitation code you received.")
        try {
            val result = request(current, "/rest/v1/rpc/lifeanchor_preview_invitation", "POST",
                JSONObject().put("invite_code", code))
            JSONArray("[$result]").getString(0)
        } catch (error: CloudHttpError) {
            when (error.code) {
                "22023" -> throw CloudProblem("This invitation is invalid or has expired. Ask for a new one.")
                "23505" -> throw CloudProblem("This account is already connected to a family.")
                "42501" -> throw CloudProblem("Sign in with a confirmed account to review this invitation.")
                else -> throw error
            }
        }
    }

    fun signOut() {
        val previous = session
        clear()
        if (previous != null) runCatching {
            request(previous.endpoint, previous.key, previous.auth.access, "/auth/v1/logout?scope=local", "POST")
        }
    }

    fun questions(day: LocalDate? = null): List<Question> = withSession { current ->
        val household = current.household ?: throw CloudProblem("Connect a household first.")
        val dayFilter = if (day == null) "" else "&household_day=eq.$day"
        val path = "/rest/v1/lifeanchor_lunch_questions?household_id=eq.$household" +
            "$dayFilter&select=id,household_day,language,asked_at,lifeanchor_lunch_replies(outcome,lunch_time,source_name,reported_at)" +
            "&order=household_day.desc&limit=100"
        val rows = JSONArray(request(current, path))
        List(rows.length()) { readQuestion(rows.getJSONObject(it)) }
    }

    fun share(day: LocalDate, language: Language): Question? {
        if (role != CloudRole.ASHA) throw CloudProblem("Use the account that asks questions to share this.")
        return try {
            withSession { current ->
                request(current, "/rest/v1/lifeanchor_lunch_questions", "POST", JSONObject()
                    .put("household_id", current.household)
                    .put("household_day", day.toString())
                    .put("language", if (language == Language.HINDI) "hi" else "en")
                    .put("sharing_confirmed", true))
            }
            null
        } catch (error: CloudHttpError) {
            if (error.code == "23505") {
                questions(day).firstOrNull() ?: throw error
            } else if (error.status == 403) {
                throw CloudProblem("Couldn’t share this question. Ask again to check today’s date and your connection.")
            } else {
                throw error
            }
        }
    }

    fun reply(question: Question, time: LocalTime?) {
        if (role != CloudRole.PRIYA) throw CloudProblem("Use the trusted person’s account to reply.")
        try {
            withSession { current ->
                request(current, "/rest/v1/lifeanchor_lunch_replies", "POST", JSONObject()
                    .put("question_id", question.id)
                    .put("outcome", if (time == null) "unconfirmed" else "confirmed")
                    .put("lunch_time", time?.format(minuteFormat) ?: JSONObject.NULL))
            }
        } catch (error: CloudHttpError) {
            when {
                error.code == "23505" -> throw CloudProblem("A reply is already saved. Go back and refresh the inbox.")
                error.status == 403 -> throw CloudProblem("This reply couldn’t be saved. Check that the lunch time has passed and the request is still available.")
                else -> throw error
            }
        }
    }

    private fun readQuestion(row: JSONObject): Question {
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
        return previous.copy(auth = auth).also(::save)
    }

    private fun token(endpoint: String, key: String, grant: String, body: JSONObject): LunchAuth {
        val response = JSONObject(request(endpoint, key, null, "/auth/v1/token?grant_type=$grant", "POST", body))
        return LunchAuth(response.getString("access_token"), response.getString("refresh_token"), response.getLong("expires_at"))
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
                if (path.startsWith("/rest/v1/lifeanchor_lunch_")) connection.setRequestProperty("Prefer", "return=minimal")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val message = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val code = runCatching { JSONObject(message).optString("code") }.getOrDefault("")
                throw CloudHttpError(status, code)
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun validateProject(value: String): String {
        val project = runCatching { URI(value.trim().removeSuffix("/")) }.getOrNull()
            ?: throw CloudProblem("Enter the Supabase project URL.")
        val hosted = project.scheme == "https" && project.port == -1 &&
            project.host?.matches(Regex("[a-z0-9]+\\.supabase\\.co")) == true
        val local = debug && project.scheme == "http" && project.host == "127.0.0.1" && project.port in 1..65535
        if (!(hosted || local) || project.userInfo != null || project.path != "" ||
            project.query != null || project.fragment != null) {
            throw CloudProblem("Enter the project URL from Supabase.")
        }
        return project.toString()
    }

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
            .put("access", value.auth.access).put("refresh", value.auth.refresh).put("expires", value.auth.expiresAt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(true)) }
        val saved = cipher.iv + cipher.doFinal(payload.toString().toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString("session", Base64.encodeToString(saved, Base64.NO_WRAP)).putBoolean("connected", true).commit())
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
            LunchSession(validateProject(json.getString("endpoint")), json.getString("key"),
                json.optString("household").takeIf(String::isNotBlank),
                json.optString("role").takeIf(String::isNotBlank)?.let(CloudRole::valueOf),
                json.optString("displayName").takeIf(String::isNotBlank),
                LunchAuth(json.getString("access"), json.getString("refresh"), json.getLong("expires")))
        }.getOrNull()
    }

    private fun clear(keepConnected: Boolean = false) {
        check(prefs.edit().remove("session").putBoolean("connected", keepConnected).commit())
        session = null
        if (!keepConnected) LifeNotifications(context).disableFamilyAlerts()
    }

    private data class LunchAuth(val access: String, val refresh: String, val expiresAt: Long)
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
