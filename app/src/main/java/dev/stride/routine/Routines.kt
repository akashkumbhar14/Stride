package dev.stride.routine

import android.app.Application
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

val slots = listOf("Before work", "Lunch break", "After work")
fun String.items() = lines().map { it.trim() }.filter { it.isNotBlank() }.distinct()

@Entity
data class Routine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val minutes: Int,
    val slot: Int,
    val steps: String = "",
    val days: String = "1234567",
    val reminder: String = "",
    val since: Long = LocalDate.now().toEpochDay(),
    val until: Long = Long.MAX_VALUE,
    @ColumnInfo(defaultValue = "''") val role: String = ""
) {
    fun due(day: Long) = day in since..until &&
        LocalDate.ofEpochDay(day).dayOfWeek.value.toString() in days
}

@Entity(primaryKeys = ["day", "task"])
data class Mark(val day: Long, val task: Long, val complete: Boolean, val checked: String = "")

data class DayRow(@Embedded val routine: Routine, val complete: Boolean, val checked: String)

@Dao
abstract class Journal : PlanQueries() {
    @Query("SELECT * FROM PlannerRecord ORDER BY day DESC, id DESC")
    abstract fun plannerRecords(): Flow<List<PlannerRecord>>
    @Upsert abstract suspend fun savePlanner(record: PlannerRecord)
    @Delete abstract suspend fun removePlanner(record: PlannerRecord)
    @Query("SELECT * FROM PlannerRecord WHERE id = :id")
    abstract suspend fun plannerRecord(id: Long): PlannerRecord?

    @Transaction
    open suspend fun completeScheduledReview(id: Long, expected: Int, day: Long) {
        val record = plannerRecord(id) ?: return
        if (record.category != "review" || record.amount != expected) return
        val offset = listOf(1, 3, 7, 14).getOrNull(expected) ?: return
        if (day < record.day + offset) return
        record.details.toLongOrNull()?.let { revise(day, it) }
        savePlanner(record.copy(amount = expected + 1))
    }
    @Query("SELECT * FROM Routine WHERE since <= until AND since <= :end ORDER BY since, id")
    abstract fun reportRoutines(end: Long): Flow<List<Routine>>
    @Query("SELECT day, task FROM Mark WHERE complete = 1 AND day <= :end")
    abstract fun completions(end: Long): Flow<List<Completion>>
    @Query("SELECT day, subject, name, topic, elapsed FROM Session WHERE finished = 1 AND day <= :end ORDER BY id DESC")
    abstract fun finishedStudy(end: Long): Flow<List<StudyTime>>
    @Query("SELECT * FROM Session WHERE finished = 0 LIMIT 1")
    abstract suspend fun currentSession(): Session?
    @Query("SELECT * FROM Session WHERE finished = 0 LIMIT 1")
    abstract fun timer(): Flow<Session?>
    @Query("SELECT * FROM Session WHERE finished = 1 ORDER BY id DESC")
    abstract fun history(): Flow<List<Session>>
    @Query("SELECT COALESCE(SUM(elapsed), 0) FROM Session WHERE finished = 1 AND day = :day")
    abstract fun studied(day: Long): Flow<Long>
    @Insert abstract suspend fun begin(session: Session): Long
    @Update abstract suspend fun change(session: Session)
    @Delete abstract suspend fun discard(session: Session)
    @Query("""SELECT Routine.*, COALESCE(Mark.complete,0) AS complete, COALESCE(Mark.checked,'') AS checked
        FROM Routine LEFT JOIN Mark ON task = id AND day = :day
        WHERE since <= :day AND until >= :day ORDER BY slot, id""")
    abstract fun rows(day: Long): Flow<List<DayRow>>

    @Query("SELECT * FROM Routine WHERE id = :id")
    abstract suspend fun task(id: Long): Routine?
    @Query("SELECT * FROM Routine WHERE until >= :day AND reminder != ''")
    abstract suspend fun reminders(day: Long): List<Routine>
    @Query("SELECT MIN(since) FROM Routine")
    abstract suspend fun firstDay(): Long?
    @Insert protected abstract suspend fun insert(routine: Routine): Long
    @Update protected abstract suspend fun update(routine: Routine)
    @Query("DELETE FROM Mark WHERE task = :id AND day = :day")
    protected abstract suspend fun clear(id: Long, day: Long)

    // Keep a closed version for earlier dates. A zero-length version also records
    // that initial setup ran, even when the user removes every starter task.
    @Transaction
    open suspend fun save(value: Routine, day: Long): Long {
        require(value.title.isNotBlank() && value.days.isNotEmpty())
        val old = if (value.id == 0L) null else requireNotNull(task(value.id))
        val previous = old?.let { mark(day, it.id) }
        if (old != null) archive(old, day)
        val next = value.copy(id = 0, since = day, steps = value.steps.items().joinToString("\n"))
        val id = insert(next)
        val chosen = active(day, next.role)
        if (chosen != null) {
            if (next.role == STUDY && next.steps != chosen.steps) {
                val keep = next.steps.items().filter { it in chosen.checked.items() }
                sync(chosen.copy(steps = next.steps, checked = keep.joinToString("\n"),
                    complete = if (next.steps.isBlank()) chosen.complete else keep.size == next.steps.items().size))
            } else sync(chosen)
            return id
        }
        if (previous != null && next.due(day)) {
            val steps = next.steps.items()
            val retained = steps.filter { it in previous.checked.items() }
            val done = if (steps.isEmpty()) previous.complete else retained.size == steps.size
            record(Mark(day, id, done, retained.joinToString("\n")))
        }
        return id
    }

    @Transaction
    open suspend fun archive(old: Routine, day: Long) {
        require(old.since <= day && old.until >= day)
        update(old.copy(until = day - 1))
        clear(old.id, day)
    }

    @Transaction
    open suspend fun toggle(id: Long, day: Long, step: String? = null) {
        val t = task(id)?.takeIf { it.due(day) } ?: return
        val selected = active(day, t.role)
        if (selected != null) return togglePlan(day, selected.item, step)
        val before = mark(day, id)
        val all = t.steps.items()
        if (step == null) {
            val done = before?.complete != true
            record(Mark(day, id, done, if (done) t.steps else ""))
        } else if (step in all) {
            val selected = before?.checked.orEmpty().items().toMutableSet()
            if (!selected.add(step)) selected.remove(step)
            record(Mark(day, id, selected.size == all.size, selected.joinToString("\n")))
        }
    }

    @Transaction
    open suspend fun seed(day: Long) {
        if (firstDay() != null) return
        fun starter(name: String, minutes: Int, slot: Int, steps: String = "") =
            Routine(title = name, minutes = minutes, slot = slot, steps = steps, since = day)
        insert(starter("Wake up", 0, 0))
        insert(starter("Exercise", 30, 0, "Run\nPush-ups\nPlank\nSquats\nPike push-ups"))
        insert(starter("Current affairs", 15, 0))
        insert(starter("English", 20, 1, "Read aloud\nSpeaking practice"))
        insert(starter("Study one topic", 45, 2).copy(role = STUDY))
        insert(starter("SSB screening", 30, 2, "OIR reasoning\nPPDT story\nNarration & discussion").copy(role = SSB))
        insert(starter("Revision", 15, 2).copy(role = REVIEW))
    }
}

@Database(entities = [Routine::class, Mark::class, PlanItem::class, Revision::class, Selection::class, Session::class, PlannerRecord::class], version = 4)
abstract class Store : RoomDatabase() {
    abstract fun journal(): Journal
}

class Stride : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val store by lazy { Room.databaseBuilder(this, Store::class.java, "stride.db")
        .addMigrations(upgradePlan, upgradeFocus, upgradePlanner).build() }
    val db by lazy { store.journal() }
    override fun onCreate() {
        super.onCreate()
        scope.launch {
            val day = LocalDate.now().toEpochDay()
            db.seed(day)
            db.seedPlan()
            db.reminders(day).forEach { schedule(it) }
        }
    }
}
