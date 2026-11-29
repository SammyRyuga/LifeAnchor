package com.lifeanchor.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

internal const val OPEN_FAMILY_ALERT = "com.lifeanchor.app.OPEN_FAMILY_ALERT"
internal const val OPEN_ROUTINE_REMINDER = "com.lifeanchor.app.OPEN_ROUTINE_REMINDER"
private const val ROUTINE_ALARM = "com.lifeanchor.app.ROUTINE_ALARM"
private const val FAMILY_CHANNEL = "family-activity"
private const val ROUTINE_CHANNEL = "routine-reminders"
private const val FAMILY_JOB = 110
private const val FAMILY_NOTIFICATION = 110
private const val ROUTINE_NOTIFICATION = 111

internal fun nextReminder(time: LocalTime, now: ZonedDateTime): ZonedDateTime {
    val today = now.toLocalDate().atTime(time).atZone(now.zone)
    return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}

internal fun familyAlertIds(role: CloudRole, questions: List<Question>, enabledAt: Long): Set<String> =
    questions.filter { question ->
        when (role) {
            CloudRole.PRIYA -> question.replyAt == null && question.askedAt >= enabledAt
            CloudRole.ASHA -> question.replyAt?.let { it >= enabledAt } == true
        }
    }.mapTo(mutableSetOf()) { it.id }

internal class LifeNotifications(
    private val context: Context,
    private val space: LocalSpace = LocalSpace.current(context),
) {
    private val prefs = context.getSharedPreferences("life-anchor-notifications", Context.MODE_PRIVATE)
    private val routinePrefs = if (space.usesLegacyFiles) prefs
        else context.getSharedPreferences("life-anchor-reminders${space.suffix}", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val jobs = context.getSystemService(JobScheduler::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    val allowed: Boolean get() = manager.areNotificationsEnabled()
    val routineReminders: Boolean get() = routinePrefs.getBoolean("routine-enabled", false)

    fun familyAlerts(scope: String?): Boolean = scope != null && prefs.getString("family-scope", null) == scope

    fun enableFamilyAlerts(scope: String): Boolean {
        val job = JobInfo.Builder(FAMILY_JOB, ComponentName(context, FamilyAlertJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .setPeriodic(TimeUnit.MINUTES.toMillis(15))
            .build()
        val saved = prefs.edit().putString("family-scope", scope).putLong("family-start", System.currentTimeMillis())
            .remove("family-delivered").commit()
        if (saved && jobs.schedule(job) == JobScheduler.RESULT_SUCCESS) return true
        disableFamilyAlerts()
        return false
    }

    fun disableFamilyAlerts() {
        prefs.edit().remove("family-scope").remove("family-start").remove("family-delivered").apply()
        jobs.cancel(FAMILY_JOB)
        manager.cancel(FAMILY_NOTIFICATION)
    }

    fun familyEvents(role: CloudRole, questions: List<Question>): Set<String> =
        familyAlertIds(role, questions, prefs.getLong("family-start", Long.MAX_VALUE))

    fun deliverFamilyAlert(scope: String, role: CloudRole, events: Set<String>) {
        if (!familyAlerts(scope) || !allowed) return
        val delivered = prefs.getStringSet("family-delivered", emptySet()).orEmpty()
        if (events.all(delivered::contains)) return
        val title = if (role == CloudRole.PRIYA) "A family question is ready" else "A family reply is ready"
        if (notify(FAMILY_CHANNEL, null, FAMILY_NOTIFICATION, title, "Open LifeAnchor to view it.", OPEN_FAMILY_ALERT)) {
            prefs.edit().putStringSet("family-delivered", events).apply()
        }
    }

    fun reminderTime(id: String): LocalTime? = routinePrefs.getString("routine:$id", null)?.let(LocalTime::parse)

    internal fun agendaReminders(routines: List<Routine>, at: ZonedDateTime): List<AgendaReminder> {
        if (!routineReminders || !allowed) return emptyList()
        return routines.flatMap { routine ->
            val time = reminderTime(routine.id)
            if (time == null || reminderPaused(routine.id)) emptyList()
            else {
                val zone = reminderZone(routine.id)
                val next = nextReminder(time, at.withZoneSameInstant(zone))
                listOf(next, next.toLocalDate().plusDays(1).atTime(time).atZone(zone)).map {
                    val local = it.withZoneSameInstant(at.zone)
                    AgendaReminder(routine.name, local.toLocalTime(), local.toLocalDate())
                }
            }
        }
    }

    fun setRoutineReminders(enabled: Boolean) {
        routinePrefs.edit().putBoolean("routine-enabled", enabled).apply()
        if (enabled) {
            rescheduleReminders()
        } else {
            suspendRoutineReminders()
        }
    }

    fun saveReminder(id: String, time: LocalTime, zone: java.time.ZoneId? = null) {
        routinePrefs.edit().putString("routine:$id", time.toString()).putString("zone:$id", zone?.id).apply()
        manager.cancel(reminderTag(id), ROUTINE_NOTIFICATION)
        scheduleReminder(id, time)
    }

    fun removeReminder(id: String) {
        routinePrefs.edit().remove("routine:$id").remove("zone:$id").remove("paused:$id").apply()
        cancelReminder(id)
    }

    fun reminderPaused(id: String): Boolean = routinePrefs.getBoolean("paused:$id", false)

    fun pauseReminder(id: String, paused: Boolean) {
        routinePrefs.edit().putBoolean("paused:$id", paused).apply()
        if (paused) cancelReminder(id) else reminderTime(id)?.let { scheduleReminder(id, it) }
    }

    fun rescheduleReminders() {
        if (!routineReminders) return
        for (id in reminderIds()) reminderTime(id)?.let { scheduleReminder(id, it) }
    }

    fun suspendRoutineReminders() {
        for (id in reminderIds()) cancelReminder(id)
    }

    private fun reminderIds(): List<String> =
        routinePrefs.all.keys.filter { it.startsWith("routine:") }.map { it.removePrefix("routine:") }

    private fun scheduleReminder(id: String, time: LocalTime) {
        if (!routineReminders || reminderPaused(id) || space != LocalSpace.current(context)) return
        val intent = alarmIntent(id).putExtra("time", time.toString())
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val zone = reminderZone(id)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextReminder(time, ZonedDateTime.now(zone)).toInstant().toEpochMilli(), pending)
    }

    fun savedReminderZone(id: String): java.time.ZoneId? =
        routinePrefs.getString("zone:$id", null)?.let(java.time.ZoneId::of)

    private fun reminderZone(id: String): java.time.ZoneId =
        savedReminderZone(id) ?: java.time.ZoneId.systemDefault()

    fun deliverReminder(id: String, scheduledTime: String?) {
        if (!routineReminders || reminderPaused(id) || space != LocalSpace.current(context)) return
        val time = reminderTime(id) ?: return
        if (time.toString() != scheduledTime) return
        val routineExists = LifeStore(context, space).use { store -> store.routines().any { it.id == id && it.steps.isNotEmpty() } }
        if (!routineExists) {
            removeReminder(id)
            return
        }
        scheduleReminder(id, time)
        notify(ROUTINE_CHANNEL, id, ROUTINE_NOTIFICATION, "It’s time for a routine", "Open LifeAnchor to follow your steps.", OPEN_ROUTINE_REMINDER)
    }

    private fun cancelReminder(id: String) {
        PendingIntent.getBroadcast(context, 0, alarmIntent(id), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            alarms.cancel(it)
            it.cancel()
        }
        manager.cancel(reminderTag(id), ROUTINE_NOTIFICATION)
    }

    private fun alarmIntent(id: String) = Intent(context, RoutineReminderReceiver::class.java)
        .setAction(ROUTINE_ALARM).setData(reminderUri(id))

    private fun reminderUri(id: String): Uri =
        Uri.Builder().scheme("lifeanchor").authority("routine").appendPath(space.id).appendPath(id).build()

    private fun reminderTag(id: String): String = "${space.id}:$id"

    private fun notify(channel: String, tag: String?, id: Int, title: String, message: String, action: String): Boolean {
        if (!allowed) return false
        val name = if (channel == FAMILY_CHANNEL) "Family questions and replies" else "Routine reminders"
        manager.createNotificationChannel(NotificationChannel(channel, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        })
        if (manager.getNotificationChannel(channel).importance == NotificationManager.IMPORTANCE_NONE) return false
        val intent = Intent(context, MainActivity::class.java).setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("space", space.id)
        if (tag != null) intent.data = reminderUri(tag)
        val target = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return runCatching {
            manager.notify(tag?.let(::reminderTag), id, Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_notification_anchor)
                .setContentTitle(title).setContentText(message).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true).setContentIntent(target).build())
        }.isSuccess
    }
}

class RoutineReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notifications = LifeNotifications(context)
        if (intent.action == ROUTINE_ALARM) {
            val segments = intent.data?.pathSegments.orEmpty()
            if (segments.size == 2 && segments[0] == LocalSpace.current(context).id) {
                notifications.deliverReminder(segments[1], intent.getStringExtra("time"))
            }
        } else {
            notifications.rescheduleReminders()
        }
    }
}

class FamilyAlertJob : JobService() {
    private val main = Handler(Looper.getMainLooper())
    private var active: JobParameters? = null
    private var work: Future<*>? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val cloud = CloudLunch.get(this)
        val scope = cloud.alertScope ?: return false
        val role = cloud.role ?: return false
        val notifications = LifeNotifications(this)
        if (!notifications.familyAlerts(scope) || !notifications.allowed) return false
        active = params
        work = cloud.worker.submit {
            val events = runCatching { notifications.familyEvents(role, cloud.questions()) }
            main.post {
                if (active !== params) return@post
                if (cloud.alertScope == scope) {
                    events.onSuccess { notifications.deliverFamilyAlert(scope, role, it) }
                }
                active = null
                work = null
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        active = null
        work?.cancel(false)
        work = null
        return false
    }
}
