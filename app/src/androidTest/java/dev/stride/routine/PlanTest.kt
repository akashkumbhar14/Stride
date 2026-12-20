package dev.stride.routine

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PlanTest {
    private val app = ApplicationProvider.getApplicationContext<Stride>()
    private val store = Room.inMemoryDatabaseBuilder(app, Store::class.java).build()
    private val db = store.journal()
    private val day = 20800L

    @Before fun seed() = runBlocking { db.seed(day); db.seedPlan() }
    @After fun close() = store.close()

    @Test fun migrationPreservesCheckmarks() = runBlocking {
        val name = "upgrade-${UUID.randomUUID()}.db"
        app.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
            old.execSQL("""CREATE TABLE Routine(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                title TEXT NOT NULL, minutes INTEGER NOT NULL, slot INTEGER NOT NULL, steps TEXT NOT NULL,
                days TEXT NOT NULL, reminder TEXT NOT NULL, since INTEGER NOT NULL, until INTEGER NOT NULL)""")
            old.execSQL("""CREATE TABLE Mark(day INTEGER NOT NULL, task INTEGER NOT NULL,
                complete INTEGER NOT NULL, checked TEXT NOT NULL, PRIMARY KEY(day,task))""")
            old.execSQL("INSERT INTO Routine VALUES(9,'Revision',15,2,'','1234567','18:00',1,99999)")
            old.execSQL("INSERT INTO Routine VALUES(10,'Personal',10,0,'Run','12345','',1,99999)")
            old.execSQL("INSERT INTO Mark VALUES(20800,10,1,'Run')")
            old.version = 1
        }
        val migrated = Room.databaseBuilder(app, Store::class.java, name).addMigrations(upgradePlan, upgradeFocus, upgradePlanner).build()
        try {
            val data = migrated.journal()
            data.seed(day)
            data.seedPlan()
            assertEquals(2, data.rows(day).first().size)
            assertEquals("18:00", data.linked(day, REVIEW)?.reminder)
            assertEquals("Run", data.mark(day, 10)?.checked)
            assertEquals("", data.task(10)?.role)
            assertEquals(8, data.plans().first().size)
        } finally {
            migrated.close()
            app.deleteDatabase(name)
        }
    }

    @Test fun repeatRevisionsAndArchive() = runBlocking {
        val id = db.savePlan(PlanItem(kind = STUDY, name = "Economics"), day)
        db.choose(day, id)
        repeat(3) { db.revise(day, id) }
        assertEquals(3, db.revisions().first().count { it.subject == id })
        assertEquals(1, db.rows(day).first().count { it.complete })
        assertFalse(db.rows(day + 1).first().any { it.complete })
        db.savePlan(db.item(id)!!.copy(name = "Macro"), day + 1)
        assertEquals("Economics", db.active(day, STUDY)?.name)
        db.choose(day + 1, id)
        db.savePlan(db.item(id)!!.copy(archived = true), day + 1)
        assertNull(db.active(day + 1, STUDY))
        assertEquals(3, db.revisions().first().size)
    }

    @Test fun groupsSyncBothWaysAndReset() = runBlocking {
        val group = db.savePlan(PlanItem(kind = SSB, name = "Practice", steps = "Run\nSpeak"), day)
        val other = db.plans().first().first { it.kind == SSB }.id
        val task = db.linked(day, SSB)!!.id
        db.choose(day, group)
        db.togglePlan(day, group, "Run")
        assertEquals("Run", db.mark(day, task)?.checked)
        db.choose(day, other)
        assertEquals("", db.mark(day, task)?.checked)
        db.toggle(task, day)
        assertTrue(db.snapshot(day, other)!!.complete)
        db.choose(day, group)
        assertFalse(db.mark(day, task)!!.complete)
        db.toggle(task, day, "Speak")
        assertTrue(db.snapshot(day, group)!!.complete)
        db.savePlan(db.item(group)!!.copy(steps = "Run\nRead"), day)
        assertEquals("Run", db.mark(day, task)?.checked)
        assertFalse(db.mark(day, task)!!.complete)
        db.choose(day + 1, group)
        assertEquals("", db.snapshot(day + 1, group)?.checked)
        assertEquals("Run", db.snapshot(day, group)?.checked)
    }
}
