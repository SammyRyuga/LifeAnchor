package com.lifeanchor.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class LifeStore internal constructor(
    private val context: Context,
    internal val space: LocalSpace = LocalSpace.current(context),
) : SQLiteOpenHelper(context, "life-anchor${space.suffix}.db", null, 2) {
    private val prefs = context.getSharedPreferences("life-anchor${space.suffix}", Context.MODE_PRIVATE)
    private val audioDirectory = File(context.filesDir, "approved-audio${space.suffix}")

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE entries (kind TEXT NOT NULL, id TEXT NOT NULL, data TEXT NOT NULL, PRIMARY KEY(kind, id))")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion >= 2) return
        val seeds = mapOf("sample-glasses" to "memory", "sample-ravi" to "memory", "sample-ready" to "routine")
        for ((id, kind) in seeds) {
            val record = db.query("entries", arrayOf("data"), "kind = ? AND id = ?", arrayOf(kind, id),
                null, null, null).use { cursor -> if (cursor.moveToFirst()) JSONObject(cursor.getString(0)) else null } ?: continue
            val untouched = when (id) {
                "sample-glasses" -> record.optString("name") == "Glasses" && record.optString("category") == "OBJECT" &&
                    record.optString("detail") == "Your glasses were last recorded on the bedside table." &&
                    record.strings("aliases") == listOf("glasses", "चश्मा", "चश्मे")
                "sample-ravi" -> record.optString("name") == "Ravi" && record.optString("category") == "PERSON" &&
                    record.optString("detail") == "Ravi is a family member in this fictional household." &&
                    record.strings("aliases") == listOf("रवि")
                else -> record.optString("name") == "Get ready" && record.strings("aliases") == listOf("तैयार हो जाओ") &&
                    record.optJSONArray("steps")?.toString() ==
                    """[{"words":"Brush your teeth."},{"words":"Choose your clothes."},{"words":"Put your glasses on."}]"""
            }
            if (untouched && record.isNull("expires") && !record.has("author")) {
                db.delete("entries", "kind = ? AND id = ?", arrayOf(kind, id))
                if (kind == "routine") db.delete("entries", "kind = ? AND id = ?", arrayOf("progress", id))
            }
        }
    }

    private fun write(db: SQLiteDatabase, kind: String, id: String, data: JSONObject) {
        val values = ContentValues().apply { put("kind", kind); put("id", id); put("data", data.toString()) }
        db.insertWithOnConflict("entries", null, values, SQLiteDatabase.CONFLICT_REPLACE).also {
            check(it != -1L) { "The record could not be saved." }
        }
    }

    private fun save(kind: String, id: String, data: JSONObject) = write(writableDatabase, kind, id, data)

    private fun rows(kind: String): List<Pair<String, JSONObject>> =
        readableDatabase.query("entries", arrayOf("id", "data"), "kind = ?", arrayOf(kind), null, null, "rowid")
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0) to JSONObject(cursor.getString(1))) } }

    private fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else getString(key)
    private fun JSONObject.strings(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        return List(array.length()) { array.getString(it) }
    }

    fun memories() = rows("memory").map { (id, j) -> Memory(id, Category.valueOf(j.getString("category")),
        j.getString("name"), j.getString("detail"), j.strings("aliases"), j.stringOrNull("expires"), j.getLong("at"),
        j.optString("author", "Trusted person"), j.optBoolean("recordedByYou"), j.optBoolean("locationKnown"), j.optBoolean("locationOutdated")) }

    fun saveMemory(memory: Memory) = save("memory", memory.id, JSONObject()
        .put("category", memory.category.name).put("name", memory.name).put("detail", memory.detail)
        .put("aliases", JSONArray(memory.aliases)).put("expires", memory.expires).put("at", memory.recordedAt)
        .put("author", if (memory.recordedByYou) "You" else helperName).put("recordedByYou", memory.recordedByYou)
        .put("locationKnown", memory.locationKnown).put("locationOutdated", memory.locationOutdated))

    internal fun markLocationOutdated(previous: Memory) {
        require(previous.category == Category.OBJECT)
        val db = writableDatabase
        db.beginTransaction()
        try {
            check(memories().singleOrNull { it.id == previous.id } == previous)
            val row = rows("memory").single { it.first == previous.id }.second
            write(db, "memory", previous.id, row.put("locationOutdated", true))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    internal fun updateLocation(previous: Memory, detail: String, byYou: Boolean) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            check(memories().singleOrNull { it.id == previous.id } == previous)
            write(db, "memory-location-history", newId(), JSONObject().put("memoryId", previous.id)
                .put("detail", previous.detail).put("at", previous.recordedAt).put("author", previous.author))
            saveMemory(previous.copy(detail = detail, recordedAt = System.currentTimeMillis(), recordedByYou = byYou,
                expires = previous.expires?.takeIf { it >= LocalDate.now(regionalZone).toString() },
                locationKnown = true, locationOutdated = false))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    internal fun locationHistory(id: String): List<Pair<String, Source>> = rows("memory-location-history").mapNotNull { (_, row) ->
        if (row.optString("memoryId") != id) null else row.getString("detail") to Source(row.getString("author"), row.getLong("at"))
    }.sortedByDescending { it.second.at }

    fun events() = rows("event").map { (id, j) -> DayEvent(id, EventType.valueOf(j.getString("type")),
        j.getString("title"), j.getString("day"), j.getString("time"), j.getLong("at"), j.optString("author", "Trusted person"),
        j.optString("zone", MainActivity.HOUSEHOLD_ZONE.id), j.optBoolean("recordedByYou")) }

    fun saveEvent(event: DayEvent) = save("event", event.id, JSONObject().put("type", event.type.name)
        .put("title", event.title).put("day", event.day).put("time", event.time).put("at", event.recordedAt)
        .put("author", if (event.recordedByYou) "You" else helperName).put("zone", event.zone)
        .put("recordedByYou", event.recordedByYou))

    fun routines() = rows("routine").map { (id, j) ->
        val steps = j.getJSONArray("steps")
        Routine(id, j.getString("name"), j.strings("aliases"), List(steps.length()) { index ->
            val step = steps.getJSONObject(index)
            RoutineStep(step.getString("words"), step.stringOrNull("audio"))
        }, j.getLong("at"), j.optString("author", "Trusted person"), j.optBoolean("recordedByYou"))
    }

    fun saveRoutine(routine: Routine) = save("routine", routine.id, JSONObject().put("name", routine.name)
        .put("aliases", JSONArray(routine.aliases)).put("at", routine.recordedAt)
        .put("steps", JSONArray(routine.steps.map { JSONObject().put("words", it.words).put("audio", it.audio) }))
        .put("author", if (routine.recordedByYou) "You" else helperName).put("recordedByYou", routine.recordedByYou))

    fun progress(id: String): Progress = rows("progress").firstOrNull { it.first == id }?.second?.let {
        Progress(id, it.getInt("index"), it.getBoolean("paused"))
    } ?: Progress(id, 0, false)

    fun saveProgress(progress: Progress) = save("progress", progress.routineId,
        JSONObject().put("index", progress.index).put("paused", progress.paused))

    fun questions() = rows("question").map { (id, j) -> Question(
        id, j.getString("key"), j.getString("text"), j.getString("day"), j.getLong("askedAt"),
        j.stringOrNull("reply"), if (j.isNull("replyAt")) null else j.getLong("replyAt"),
        author = j.optString("author", "Trusted person"), lunchTime = j.stringOrNull("lunchTime"), unconfirmed = j.optBoolean("unconfirmed"),
    ) }

    fun ask(key: String, text: String, day: LocalDate): Question {
        require(!isMedication(text) && key.isNotBlank())
        val dayKey = day.toString()
        questions().lastOrNull { it.key == key && it.day == dayKey }?.let { return it }
        val question = Question(newId(), key, text, dayKey, System.currentTimeMillis())
        saveQuestion(question)
        return question
    }

    fun saveQuestion(question: Question) = save("question", question.id, JSONObject()
        .put("key", question.key).put("text", question.text).put("day", question.day).put("askedAt", question.askedAt)
        .put("reply", question.reply).put("replyAt", question.replyAt)
        .put("lunchTime", question.lunchTime).put("unconfirmed", question.unconfirmed)
        .put("author", question.author.takeIf { question.replyAt != null }))

    fun delete(kind: String, id: String) {
        require(kind in setOf("memory", "event", "routine"))
        if (kind == "memory") {
            val db = writableDatabase
            db.beginTransaction()
            try {
                rows("memory-location-history").filter { it.second.optString("memoryId") == id }.forEach { (entry, _) ->
                    db.delete("entries", "kind = ? AND id = ?", arrayOf("memory-location-history", entry))
                }
                db.delete("entries", "kind = ? AND id = ?", arrayOf(kind, id))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            return
        }
        writableDatabase.delete("entries", "kind = ? AND id = ?", arrayOf(kind, id))
        if (kind == "routine") LifeNotifications(context, space).removeReminder(id)
    }

    fun saveAudio(temp: File): String {
        check(temp.isFile && temp.length() in 1..2_000_000) { "The recording is empty or too large." }
        val name = newId() + ".m4a"
        check(audioDirectory.isDirectory || audioDirectory.mkdirs()) { "Could not open recording storage." }
        val target = File(audioDirectory, name)
        temp.copyTo(target)
        return name
    }

    fun audio(name: String?): File? =
        name?.takeIf { it.matches(Regex("[a-f0-9-]{36}\\.m4a")) }
            ?.let { File(audioDirectory, it) }?.takeIf { it.isFile }

    fun removeAudio(name: String?) { audio(name)?.delete() }

    val hasPin: Boolean get() = prefs.contains("family-pin-hash")
    internal val usesPassword: Boolean get() = prefs.getBoolean("family-uses-password", false)
    internal val allowsDeviceUnlock: Boolean get() = prefs.getBoolean("family-device-unlock", false)
    val lockedUntil: Long get() = prefs.getLong("family-pin-lock", 0)

    val helperName: String get() = prefs.getString("helper-name", null) ?: "Trusted person"

    fun setPin(pin: String, name: String) {
        require(!hasPin)
        saveFamilySecret(pin, name, password = false)
    }

    internal fun setFamilyPassword(password: String, name: String) {
        require(!hasPin)
        saveFamilySecret(password, name, password = true)
    }

    @Synchronized internal fun changeFamilyAccess(current: String, replacement: String?, password: Boolean, enableDevice: Boolean): Boolean {
        if (!checkPin(current)) return false
        if (replacement == null) return prefs.edit().putBoolean("family-device-unlock", enableDevice).commit()
        saveFamilySecret(replacement, helperName, password, enableDevice)
        return true
    }

    private fun saveFamilySecret(pin: String, name: String, password: Boolean, enableDevice: Boolean = false) {
        require(validFamilySecret(pin, password) && name.length in 1..40)
        val salt = ByteArray(24).also { SecureRandom().nextBytes(it) }
        check(prefs.edit().putString("family-pin-salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("family-pin-hash", Base64.encodeToString(hashPin(pin, salt), Base64.NO_WRAP))
            .putBoolean("family-uses-password", password).putBoolean("family-device-unlock", enableDevice)
            .putString("helper-name", name).commit())
    }

    @Synchronized fun checkPin(pin: String): Boolean {
        if (System.currentTimeMillis() < lockedUntil) return false
        val expected = prefs.getString("family-pin-hash", null) ?: return false
        val salt = prefs.getString("family-pin-salt", null) ?: return false
        if (MessageDigest.isEqual(Base64.decode(expected, Base64.NO_WRAP), hashPin(pin, Base64.decode(salt, Base64.NO_WRAP)))) {
            prefs.edit().remove("family-pin-attempts").remove("family-pin-lock").apply()
            return true
        }
        val attempts = prefs.getInt("family-pin-attempts", 0) + 1
        val editor = prefs.edit()
        if (attempts >= 5) editor.putInt("family-pin-attempts", 0).putLong("family-pin-lock", System.currentTimeMillis() + 30_000)
        else editor.putInt("family-pin-attempts", attempts)
        editor.apply()
        return false
    }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    var language: Language
        get() = Language.valueOf(prefs.getString("language", "ENGLISH") ?: "ENGLISH")
        set(value) { prefs.edit().putString("language", value.name).apply() }

    var speechMode: SpeechMode
        get() = SpeechMode.valueOf(prefs.getString("speech-mode", SpeechMode.AUTOMATIC.name) ?: SpeechMode.AUTOMATIC.name)
        set(value) { prefs.edit().putString("speech-mode", value.name).apply() }

    var autoSpeak: Boolean
        get() = prefs.getBoolean("auto-speak", true)
        set(value) { prefs.edit().putBoolean("auto-speak", value).apply() }

    internal var datePreference: DatePreference
        get() = prefs.getString("date-preference", null)?.let(DatePreference::valueOf)
            ?: if (zonePreference == "Asia/Kolkata" || java.util.Locale.getDefault().country == "IN") DatePreference.INDIA else DatePreference.PHONE
        set(value) { prefs.edit().putString("date-preference", value.name).apply() }

    internal var clockPreference: ClockPreference
        get() = prefs.getString("clock-preference", null)?.let(ClockPreference::valueOf) ?: ClockPreference.PHONE
        set(value) { prefs.edit().putString("clock-preference", value.name).apply() }

    internal var zonePreference: String
        get() = prefs.getString("zone-preference", null) ?: if (setupStage == SetupStage.COMPLETE) "Asia/Kolkata" else "phone"
        set(value) { prefs.edit().putString("zone-preference", value).apply() }

    internal val regionalZone: java.time.ZoneId
        get() = if (zonePreference == "phone") java.time.ZoneId.systemDefault() else java.time.ZoneId.of(zonePreference)

    internal var setupStage: SetupStage
        get() = prefs.getString("setup-stage", null)?.let { if (it == "ROLE") SetupStage.PROFILE else SetupStage.valueOf(it) }
            ?: if (prefs.getBoolean("finished-onboarding", false)) SetupStage.COMPLETE else SetupStage.WELCOME
        set(value) { prefs.edit().putString("setup-stage", value.name).apply() }

    val profileName: String get() = prefs.getString("profile-name", null) ?: "My space"

    internal var profileAvatar: ProfileAvatar
        get() = ProfileAvatar.fromKey(prefs.getString("profile-avatar", null))
        set(value) { prefs.edit().putString("profile-avatar", value.key).apply() }

    internal var setupPractice: Int
        get() = prefs.getInt("setup-practice", -1)
        set(value) { prefs.edit().putInt("setup-practice", value).apply() }

    internal var setupPracticeActions: Set<PracticeAction>
        get() {
            val saved = prefs.getStringSet("setup-practice-actions", emptySet()).orEmpty()
            return PracticeAction.entries.filterTo(mutableSetOf()) { it.name in saved }
        }
        set(value) { prefs.edit().putStringSet("setup-practice-actions", value.mapTo(mutableSetOf()) { it.name }).apply() }

    internal var setupName: String
        get() = prefs.getString("setup-name", "").orEmpty()
        set(value) { prefs.edit().putString("setup-name", value).apply() }

    internal fun finishSetup(name: String? = null) {
        val edit = prefs.edit().putString("setup-stage", SetupStage.COMPLETE.name)
            .remove("setup-practice").remove("setup-practice-actions").remove("setup-name")
        if (!prefs.contains("zone-preference")) edit.putString("zone-preference", zonePreference)
        if (!name.isNullOrBlank()) edit.putString("profile-name", name)
        edit.apply()
    }

    companion object {
        internal fun hasEarlierProfile(context: Context): Boolean =
            context.getSharedPreferences("life-anchor", Context.MODE_PRIVATE).getBoolean("finished-onboarding", false)
    }
}

fun newId(): String = UUID.randomUUID().toString()
