package dev.stride.routine

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.*
import android.app.NotificationManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.*

@RunWith(AndroidJUnit4::class)
class RoutineTest {
    private val app = ApplicationProvider.getApplicationContext<Stride>()
    private val store = Room.inMemoryDatabaseBuilder(app, Store::class.java).build()
    private val db = store.journal()
    private val mon = LocalDate.of(2026, 12, 21).toEpochDay()
    private val base = Routine(title = "Workout", minutes = 30, slot = 0, steps = "Run\nPlank", since = mon)

    @After fun finish() = store.close()

    @Test fun resetAndHistory() = runBlocking {
        val id = db.save(base, mon)
        db.toggle(id, mon, "Run")
        assertFalse(db.rows(mon).first().single().complete)
        db.toggle(id, mon, "Plank")
        assertTrue(db.rows(mon).first().single().complete)
        assertFalse(db.rows(mon + 1).first().single().complete)
        db.toggle(id, mon + 1)
        assertEquals(base.steps, db.mark(mon + 1, id)?.checked)
        db.toggle(id, mon + 1, "Run")
        assertFalse(db.mark(mon + 1, id)!!.complete)
        assertTrue(db.mark(mon, id)!!.complete)
    }

    @Test fun changesPreservePriorVersions() = runBlocking {
        val id = db.save(base, mon)
        db.toggle(id, mon)
        db.toggle(id, mon + 1)
        val edited = base.copy(id = id, title = "Training", steps = "Run\nPlank\nSquats")
        val next = db.save(edited, mon + 1)
        val current = db.rows(mon + 1).first().single()
        assertEquals("Training", current.routine.title)
        assertFalse(current.complete)
        assertEquals("Run\nPlank", current.checked)
        db.archive(db.task(next)!!, mon + 2)
        assertTrue(db.rows(mon + 2).first().isEmpty())
        assertEquals("Workout", db.rows(mon).first().single().routine.title)
        assertTrue(db.rows(mon).first().single().complete)
        assertEquals("Training", db.rows(mon + 1).first().single().routine.title)
    }

    @Test fun seedOnlyOnce() = runBlocking {
        db.seed(mon)
        db.seed(mon)
        val rows = db.rows(mon).first()
        assertEquals(7, rows.size)
        rows.forEach { db.archive(it.routine, mon) }
        db.seed(mon + 1)
        assertTrue(db.rows(mon + 1).first().isEmpty())
    }

    @Test fun repeatAndReminder() {
        val weekdays = base.copy(days = "12345", reminder = "08:00")
        val fri = LocalDate.ofEpochDay(mon + 4).atTime(9, 0).atZone(ZoneId.of("Asia/Kolkata"))
        assertFalse(weekdays.due(mon - 1))
        assertFalse(weekdays.due(mon + 5))
        assertTrue(weekdays.due(mon + 4))
        assertEquals(fri.plusDays(3).minusHours(1), weekdays.nextReminder(fri))
        assertEquals(fri.plusDays(2).minusHours(1), weekdays.copy(days = "7").nextReminder(fri))
        assertNull(weekdays.copy(until = mon + 4).nextReminder(fri))
        assertNull(base.nextReminder(fri))
    }

    // Opt in only on a disposable emulator. This exercises real WorkManager delivery.
    @Test fun notificationAndSuppression() = runBlocking {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("disposable") == "yes")
        val day = LocalDate.now().toEpochDay()
        val manager = app.getSystemService(NotificationManager::class.java)
        assertTrue(manager.areNotificationsEnabled())
        val work = WorkManager.getInstance(app)
        for (completed in listOf(false, true)) {
            val id = app.db.save(base.copy(reminder = "00:00", until = day), day)
            try {
                if (completed) app.db.toggle(id, day)
                val job = OneTimeWorkRequestBuilder<Reminder>()
                    .setInputData(workDataOf("task" to id, "day" to day)).build()
                work.enqueue(job)
                withTimeout(60000) {
                    while (work.getWorkInfoById(job.id).get()?.state?.isFinished != true) delay(250)
                }
                assertEquals(WorkInfo.State.SUCCEEDED, work.getWorkInfoById(job.id).get()?.state)
                delay(1000)
                assertEquals(!completed, manager.activeNotifications.any { it.id == id.toInt() })
            } finally {
                app.db.archive(app.db.task(id)!!, day)
                app.cancelReminder(id)
            }
        }
    }
}
