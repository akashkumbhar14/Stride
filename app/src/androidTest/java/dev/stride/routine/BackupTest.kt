package dev.stride.routine

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupTest {
    @Test fun roundTripAndInvalidFile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Stride>()
        val a = Room.inMemoryDatabaseBuilder(context, Store::class.java).build()
        val b = Room.inMemoryDatabaseBuilder(context, Store::class.java).build()
        try {
            val day = java.time.LocalDate.now().toEpochDay()
            a.journal().seed(day)
            a.journal().seedPlan()
            val task = a.journal().rows(day).first().first().routine
            a.journal().toggle(task.id, day)
            val subject = a.journal().plans().first().first { it.kind == STUDY }
            a.journal().revise(day, subject.id)
            a.journal().savePlanner(PlannerRecord(category = "review", day = day - 1,
                label = "Topic", details = subject.id.toString()))
            val planner = a.journal().plannerRecords().first().single()
            repeat(2) { a.journal().completeScheduledReview(planner.id, 0, day) }
            val json = Backup(a).export()
            Backup(b).restore(json)
            assertEquals(a.journal().rows(day).first(), b.journal().rows(day).first())
            assertEquals(2, b.journal().revisions().first().size)
            assertEquals(1, b.journal().plannerRecords().first().single().amount)
            val legacy = org.json.JSONObject(json).apply { put("version", 1); remove("PlannerRecord") }
            Backup(b).restore(legacy.toString())
            assertTrue(b.journal().plannerRecords().first().isEmpty())
            val before = Backup(b).export()
            assertTrue(runCatching { Backup(b).restore("{invalid") }.isFailure)
            assertEquals(before, Backup(b).export())
            val session = Session(subject = subject.id, name = subject.name, topic = "Test", target = 60000, boot = 0)
            b.journal().begin(session)
            assertTrue(runCatching { Backup(b).restore(json) }.isFailure)
            assertNotNull(b.journal().currentSession())
        } finally { a.close(); b.close() }
    }
}
