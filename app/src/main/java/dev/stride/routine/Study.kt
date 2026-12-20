package dev.stride.routine

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

const val STUDY = "study"
const val SSB = "ssb"
const val REVIEW = "review"

@Entity
data class PlanItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String, val name: String, val steps: String = "", val archived: Boolean = false
)

@Entity
data class Revision(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: Long, val day: Long, val time: Long = System.currentTimeMillis()
)

// A snapshot keeps yesterday's title and checklist even after an edit or removal.
@Entity(primaryKeys = ["day", "item"])
data class Selection(
    val day: Long, val item: Long, val kind: String, val name: String, val steps: String,
    val selected: Boolean = true, val complete: Boolean = false, val checked: String = ""
)

val upgradePlan = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Routine ADD COLUMN role TEXT NOT NULL DEFAULT ''")
        for ((name, role) in listOf("Study one topic" to STUDY, "SSB screening" to SSB, "Revision" to REVIEW)) {
            db.execSQL("""UPDATE Routine SET role = ? WHERE id =
                (SELECT id FROM Routine WHERE title = ? ORDER BY until DESC, id LIMIT 1)""",
                arrayOf(role, name))
        }
        db.execSQL("""CREATE TABLE PlanItem (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            kind TEXT NOT NULL, name TEXT NOT NULL, steps TEXT NOT NULL, archived INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE Revision (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            subject INTEGER NOT NULL, day INTEGER NOT NULL, time INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE Selection (day INTEGER NOT NULL, item INTEGER NOT NULL,
            kind TEXT NOT NULL, name TEXT NOT NULL, steps TEXT NOT NULL, selected INTEGER NOT NULL,
            complete INTEGER NOT NULL, checked TEXT NOT NULL, PRIMARY KEY(day, item))""")
    }
}

abstract class PlanQueries {
    @Query("SELECT * FROM PlanItem ORDER BY id")
    abstract fun plans(): Flow<List<PlanItem>>
    @Query("SELECT * FROM Selection WHERE day = :day")
    abstract fun selections(day: Long): Flow<List<Selection>>
    @Query("SELECT * FROM Revision ORDER BY id DESC")
    abstract fun revisions(): Flow<List<Revision>>
    @Query("SELECT * FROM PlanItem WHERE id = :id")
    abstract suspend fun item(id: Long): PlanItem?
    @Query("SELECT * FROM Selection WHERE day = :day AND item = :id")
    abstract suspend fun snapshot(day: Long, id: Long): Selection?
    @Query("SELECT * FROM Selection WHERE day = :day AND kind = :role AND selected = 1")
    abstract suspend fun active(day: Long, role: String): Selection?
    @Query("SELECT * FROM Routine WHERE role = :role AND since <= :day AND until >= :day ORDER BY id DESC LIMIT 1")
    abstract suspend fun linked(day: Long, role: String): Routine?
    @Query("SELECT COUNT(*) FROM PlanItem")
    protected abstract suspend fun planCount(): Int
    @Query("UPDATE Selection SET selected = 0 WHERE day = :day AND kind = :kind")
    protected abstract suspend fun deselect(day: Long, kind: String)
    @Insert protected abstract suspend fun addItem(item: PlanItem): Long
    @Update protected abstract suspend fun updateItem(item: PlanItem)
    @Insert protected abstract suspend fun log(entry: Revision)
    @Upsert protected abstract suspend fun storeSelection(value: Selection)
    @Upsert protected abstract suspend fun record(mark: Mark)
    @Query("SELECT * FROM Mark WHERE day = :day AND task = :id")
    abstract suspend fun mark(day: Long, id: Long): Mark?

    @Transaction
    open suspend fun seedPlan() {
        if (planCount() != 0) return
        listOf("Geography", "Biology", "History", "Polity").forEach { addItem(PlanItem(kind = STUDY, name = it)) }
        addItem(PlanItem(kind = SSB, name = "Screening", steps = "OIR reasoning\nPPDT story\nNarration & discussion"))
        addItem(PlanItem(kind = SSB, name = "Psychology", steps = "TAT\nWAT\nSRT\nSelf-description"))
        addItem(PlanItem(kind = SSB, name = "GTO", steps = "Group planning\nLecturette\nGroup discussion"))
        addItem(PlanItem(kind = SSB, name = "Interview", steps = "Personal questions\nMock interview"))
    }

    protected suspend fun sync(value: Selection) {
        storeSelection(value)
        if (!value.selected) return
        val routine = linked(value.day, value.kind)?.takeIf { it.due(value.day) } ?: return
        record(Mark(value.day, routine.id, value.complete, value.checked))
    }

    @Transaction
    open suspend fun savePlan(value: PlanItem, day: Long): Long {
        val clean = value.copy(name = value.name.trim(), steps = value.steps.items().joinToString("\n"))
        require(clean.name.isNotBlank() && (clean.kind != SSB || clean.steps.isNotEmpty()))
        if (clean.id == 0L) return addItem(clean)
        updateItem(clean)
        val old = snapshot(day, clean.id) ?: return clean.id
        if (clean.archived) {
            storeSelection(old.copy(selected = false))
            if (old.selected) linked(day, clean.kind)?.let { record(Mark(day, it.id, false)) }
        } else {
            val steps = if (clean.kind == SSB) clean.steps else old.steps
            val retained = steps.items().filter { it in old.checked.items() }
            sync(old.copy(name = clean.name, steps = steps, checked = retained.joinToString("\n"),
                complete = if (steps.isEmpty()) old.complete else retained.size == steps.items().size))
        }
        return clean.id
    }

    @Transaction
    open suspend fun choose(day: Long, id: Long) {
        val item = item(id)?.takeUnless { it.archived } ?: return
        val current = active(day, item.kind)
        if (current?.item == id) return
        val routine = linked(day, item.kind)
        val prior = if (current == null && routine != null) mark(day, routine.id) else null
        val steps = if (item.kind == SSB) item.steps else routine?.steps.orEmpty()
        val matches = steps.items().filter { it in prior?.checked.orEmpty().items() }
        val saved = snapshot(day, id)
        deselect(day, item.kind)
        sync(saved?.copy(selected = true) ?: Selection(day, id, item.kind, item.name, steps,
            complete = if (steps.isEmpty()) prior?.complete == true else matches.size == steps.items().size,
            checked = matches.joinToString("\n")))
    }

    @Transaction
    open suspend fun togglePlan(day: Long, id: Long, step: String?) {
        val old = snapshot(day, id) ?: return
        val all = old.steps.items()
        if (step == null) {
            sync(old.copy(complete = !old.complete, checked = if (old.complete) "" else old.steps))
        } else if (step in all) {
            val selected = old.checked.items().toMutableSet()
            if (!selected.add(step)) selected.remove(step)
            sync(old.copy(complete = selected.size == all.size, checked = selected.joinToString("\n")))
        }
    }

    @Transaction
    open suspend fun revise(day: Long, id: Long): Long? {
        val subject = item(id) ?: return null
        if (subject.archived || subject.kind != STUDY) return null
        log(Revision(subject = id, day = day))
        val routine = linked(day, REVIEW)?.takeIf { it.due(day) } ?: return null
        record(Mark(day, routine.id, true, routine.steps))
        return routine.id
    }
}
