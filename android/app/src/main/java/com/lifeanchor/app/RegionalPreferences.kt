package com.lifeanchor.app

import android.text.format.DateFormat
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.format.ResolverStyle
import java.time.chrono.IsoChronology
import java.util.Locale

internal enum class DatePreference(val label: String, private val pattern: String?) {
    PHONE("Use phone region", null), INDIA("India · DD/MM/YYYY", "dd/MM/uuuu"), US("United States · MM/DD/YYYY", "MM/dd/uuuu"),
    ISO("YYYY-MM-DD", "uuuu-MM-dd");

    fun formatter(locale: Locale): DateTimeFormatter =
        DateTimeFormatter.ofPattern(pattern ?: DateTimeFormatterBuilder.getLocalizedDateTimePattern(
            FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale,
        ).replace('y', 'u'), locale).withResolverStyle(ResolverStyle.STRICT)

    fun display(date: LocalDate, locale: Locale): String = date.format(formatter(locale))

    fun read(value: String, locale: Locale): LocalDate? =
        runCatching { LocalDate.parse(value.trim()) }.getOrElse {
            runCatching { LocalDate.parse(value.trim(), formatter(locale)) }.getOrNull()
        }
}

internal enum class ClockPreference(val label: String) { PHONE("Use phone settings"), TWELVE("12-hour"), TWENTY_FOUR("24-hour") }

internal val MainActivity.use24Hour: Boolean get() = when (store.clockPreference) {
    ClockPreference.PHONE -> DateFormat.is24HourFormat(this)
    ClockPreference.TWELVE -> false
    ClockPreference.TWENTY_FOUR -> true
}

internal fun MainActivity.displayDate(date: LocalDate): String = store.datePreference.display(date, Locale.getDefault())
internal fun MainActivity.regionalTimestamp(milliseconds: Long): String =
    java.time.Instant.ofEpochMilli(milliseconds).atZone(localZone).let {
        displayDate(it.toLocalDate()) + ", " + displayTime(it.toLocalTime().withSecond(0).withNano(0).toString())
    }
internal fun MainActivity.readDate(value: String): LocalDate? = store.datePreference.read(value, Locale.getDefault())
internal fun MainActivity.displayTime(value: String): String =
    timeOrNull(value)?.let { if (use24Hour) it.toString() else it.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)) }
        ?: value

internal fun MainActivity.readTime(value: String): LocalTime? = readClock(value)

internal fun readClock(value: String): LocalTime? = timeOrNull(value) ?: runCatching {
    LocalTime.parse(value.trim().uppercase(Locale.ENGLISH),
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT))
}.getOrNull()

internal fun DayEvent.inZone(target: ZoneId): DayEvent {
    val declared = runCatching { ZoneId.of(zone) }.getOrDefault(MainActivity.HOUSEHOLD_ZONE)
    if (declared == target) return this
    val original = runCatching { LocalDateTime.of(LocalDate.parse(day), LocalTime.parse(time)) }.getOrNull() ?: return this
    val converted = original.atZone(declared).withZoneSameInstant(target)
    return copy(day = converted.toLocalDate().toString(), time = converted.toLocalTime().toString(), zone = target.id)
}

internal val MainActivity.localZone: ZoneId get() = store.regionalZone
internal fun MainActivity.localEvents() = store.events().map { it.inZone(localZone) }

internal fun MainActivity.openRegionalPreferences() {
    openPanel("Region and time") { dialog ->
        copy("Choose how dates and times look on this phone. Connected Family sharing uses India time.")
        var selectedDate = store.datePreference
        var selectedClock = store.clockPreference
        var selectedZone = store.zonePreference
        addRegionalChoices("Date format", DatePreference.entries.map { it.name to it.label }, selectedDate.name) {
            selectedDate = DatePreference.valueOf(it)
        }
        addRegionalChoices("Time format", ClockPreference.entries.map { it.name to it.label }, selectedClock.name) {
            selectedClock = ClockPreference.valueOf(it)
        }
        addRegionalChoices("Time zone", listOf(
            "phone" to "Use phone time zone",
            "Asia/Kolkata" to "India",
            "Europe/London" to "United Kingdom",
            "America/New_York" to "US Eastern",
            "America/Los_Angeles" to "US Pacific",
        ), selectedZone) { selectedZone = it }
        action("Save preferences", Tone.PRIMARY) {
            store.datePreference = selectedDate
            store.clockPreference = selectedClock
            store.zonePreference = selectedZone
            dialog.dismiss()
        }
        action("Cancel", Tone.TEXT) { dialog.cancel() }
    }
}

private fun LinearLayout.addRegionalChoices(label: String, choices: List<Pair<String, String>>, initial: String, select: (String) -> Unit) {
    eyebrow(label)
    options(choices, initial, select)
}
