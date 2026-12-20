package dev.stride.routine

import android.app.*
import android.content.Context
import android.content.Intent
import androidx.work.*
import java.time.*
import java.util.concurrent.TimeUnit

fun Routine.nextReminder(now: ZonedDateTime, after: Long = Long.MIN_VALUE): ZonedDateTime? {
    if (reminder.isEmpty()) return null
    val time = LocalTime.parse(reminder)
    for (offset in 0L..7L) {
        val date = now.toLocalDate().plusDays(offset)
        if (!due(date.toEpochDay()) || date.toEpochDay() <= after) continue
        val candidate = date.atTime(time).atZone(now.zone)
        if (candidate > now) return candidate
    }
    return null
}

fun Stride.schedule(task: Routine, after: Long = Long.MIN_VALUE) {
    val now = ZonedDateTime.now()
    val next = task.nextReminder(now, after) ?: return
    val day = next.toLocalDate().toEpochDay()
    val work = OneTimeWorkRequestBuilder<Reminder>()
        .setInitialDelay(Duration.between(now, next).toMillis() + 1, TimeUnit.MILLISECONDS)
        .setInputData(workDataOf("task" to task.id, "day" to day))
        .addTag("task-${task.id}").build()
    WorkManager.getInstance(this).enqueueUniqueWork("task-${task.id}-$day", ExistingWorkPolicy.KEEP, work)
}

fun Stride.cancelReminder(id: Long) {
    WorkManager.getInstance(this).cancelAllWorkByTag("task-$id")
    getSystemService(NotificationManager::class.java).cancel(id.toInt())
}

fun Stride.notifyTask(task: Routine) {
    val manager = getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return
    manager.createNotificationChannel(NotificationChannel("routine", "Routine reminders",
        NotificationManager.IMPORTANCE_DEFAULT))
    val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
        .setAction("dev.stride.routine.TODAY"), PendingIntent.FLAG_IMMUTABLE)
    val notification = Notification.Builder(this, "routine")
        .setSmallIcon(R.drawable.tick).setContentTitle(task.title)
        .setContentText("Stride · ${slots[task.slot]}").setContentIntent(open)
        .setAutoCancel(true).setTimeoutAfter(3600000L).build()
    try {
        manager.notify(task.id.toInt(), notification)
    } catch (_: SecurityException) {
        // Notification access can change between the permission check and posting.
    }
}

class Reminder(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as Stride
        val id = inputData.getLong("task", -1)
        val day = inputData.getLong("day", -1)
        val task = app.db.task(id) ?: return Result.success()
        if (!task.due(day) || task.reminder.isBlank()) return Result.success()
        val now = ZonedDateTime.now()
        if (now.toLocalDate().toEpochDay() < day ||
            (now.toLocalDate().toEpochDay() == day && now.toLocalTime() < LocalTime.parse(task.reminder)))
            return Result.retry()
        app.schedule(task, day)
        if (day == now.toLocalDate().toEpochDay() && app.db.mark(day, id)?.complete != true)
            app.notifyTask(task)
        return Result.success()
    }
}
