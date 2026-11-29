package com.lifeanchor.app

import android.text.format.DateFormat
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

internal fun phoneDateFormat(locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern(DateTimeFormatterBuilder.getLocalizedDateTimePattern(
        FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale,
    ).replace('y', 'u'), locale).withResolverStyle(ResolverStyle.STRICT)

internal enum class ClockPreference(val label: String) { PHONE("Use phone settings"), TWELVE("12-hour"), TWENTY_FOUR("24-hour") }

internal val MainActivity.use24Hour: Boolean get() = when (store.clockPreference) {
    ClockPreference.PHONE -> DateFormat.is24HourFormat(this)
    ClockPreference.TWELVE -> false
    ClockPreference.TWENTY_FOUR -> true
}

internal fun MainActivity.displayDate(date: LocalDate): String = date.format(phoneDateFormat(Locale.getDefault()))
internal fun MainActivity.regionalTimestamp(milliseconds: Long): String =
    java.time.Instant.ofEpochMilli(milliseconds).atZone(localZone).let {
        displayDate(it.toLocalDate()) + ", " + displayTime(it.toLocalTime().withSecond(0).withNano(0).toString())
    }
internal fun MainActivity.readDate(value: String): LocalDate? =
    runCatching { LocalDate.parse(value.trim()) }.getOrElse {
        runCatching { LocalDate.parse(value.trim(), phoneDateFormat(Locale.getDefault())) }.getOrNull()
    }
private fun MainActivity.clockFormatter(): DateTimeFormatter {
    val locale = Locale.getDefault()
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (use24Hour) "Hm" else "hm"), locale)
        .withResolverStyle(ResolverStyle.STRICT)
}

internal fun MainActivity.displayTime(value: String): String = timeOrNull(value)?.format(clockFormatter()) ?: value

internal fun MainActivity.readTime(value: String): LocalTime? =
    readClock(value) ?: runCatching { LocalTime.parse(value.trim(), clockFormatter()) }.getOrNull()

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

internal fun MainActivity.openClockPreference() {
    openPanel("Time format") { dialog ->
        copy("Dates and time zones follow this phone. Connected Family sharing uses the current date in India.")
        var selectedClock = store.clockPreference
        options(ClockPreference.entries.map { it to it.label }, selectedClock) {
            selectedClock = it
        }
        action("Save preferences", Tone.PRIMARY) {
            store.clockPreference = selectedClock
            dialog.dismiss()
        }
        action("Cancel", Tone.TEXT) { dialog.cancel() }
    }
}
