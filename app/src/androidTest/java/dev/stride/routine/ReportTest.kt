package dev.stride.routine

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.Assume
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportTest {
    private val app = ApplicationProvider.getApplicationContext<Stride>()
    private val monday = LocalDate.of(2024, 2, 26)
    private val first = monday.toEpochDay()
    private val base = Routine(1, "English", 10, 0, since = first)

    @Test fun calendarBoundaries() {
        val week = ReportPeriod(LocalDate.of(2025, 1, 1), false)
        assertEquals(LocalDate.of(2024, 12, 30), week.start)
        assertEquals(LocalDate.of(2025, 1, 5), week.end)
        assertEquals(week.end.plusDays(1), week.shift(1))
        val month = ReportPeriod(monday, true)
        assertEquals(29, month.end.dayOfMonth)
        assertEquals(3, month.offset)
        assertEquals(LocalDate.of(2024, 3, 1), month.shift(1))
        assertEquals(28, ReportPeriod(monday.plusYears(1), true).end.dayOfMonth)
        assertEquals(31, ReportPeriod(month.shift(-1), true).end.dayOfMonth)
        assertEquals(30, ReportPeriod(monday.plusMonths(2), true).end.dayOfMonth)
    }

    @Test fun thresholdsAndEmptyPeriods() {
        assertEquals("Excellent", Score(9, 10).rating)
        assertEquals("Good", Score(3, 4).rating)
        assertEquals("Average", Score(3, 5).rating)
        assertEquals("Needs improvement", Score(2, 5).rating)
        assertEquals("Poor", Score(1, 3).rating)
        assertEquals("No scheduled tasks", Score(0, 0).rating)
        assertEquals(89, Score(899, 1000).percent)
        val empty = computeReport(ReportPeriod(monday, true), monday, emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList())
        assertEquals(29, empty.days.size)
        assertTrue(empty.badges.none { it.earned })
    }

    @Test fun skipRestAndFutureAndProtectToday() {
        val current = monday.plusDays(7)
        val weekday = base.copy(days = "12345")
        val done = (0L..4L).map { Completion(first + it, 1) }
        fun report(date: LocalDate) = computeReport(ReportPeriod(current, false), date,
            listOf(weekday), done, emptyList(), emptyList(), emptyList())
        val live = report(current)
        assertEquals(Score(0, 1), live.score)
        assertEquals(0, live.tasks.single().missed)
        assertEquals(5, live.streak)
        assertEquals(5, live.best)
        val next = report(current.plusDays(1))
        assertEquals(0, next.streak)
        assertEquals(1, next.tasks.single().missed)
        assertEquals(5, next.best)
    }

    @Test fun periodFiltersAndBadges() {
        val end = monday.plusDays(6)
        val marks = (0L..6L).map { Completion(first + it, 1) }
        val study = listOf(StudyTime(first, 2, "Bio", "Cells", 36000000),
            StudyTime(first + 4, 2, "Bio", "DNA", 5000))
        val reviews = List(20) { Revision(subject = 2, day = first + 4) }
        val subjects = listOf(PlanItem(2, STUDY, "Biology", archived = true))
        val weekly = computeReport(ReportPeriod(end, false), end, listOf(base), marks, study, reviews, subjects)
        assertEquals(Score(7, 7), weekly.score)
        assertEquals(36005000L, weekly.millis)
        assertEquals(20, weekly.revisions)
        assertTrue(weekly.badges.all { it.earned })
        assertEquals("Biology (removed)", weekly.subjects.single().name)
        val feb = computeReport(ReportPeriod(monday, true), end, listOf(base), marks, study, reviews, subjects)
        assertEquals(Score(4, 4), feb.score)
        assertEquals(36000000L, feb.millis)
        assertEquals(0, feb.revisions)
        assertEquals(4, feb.best)
    }

    @Test fun roomEditsAndPartialSteps() = runBlocking {
        val store = Room.inMemoryDatabaseBuilder(app, Store::class.java).build()
        try {
            val db = store.journal()
            val id = db.save(base.copy(id = 0, steps = "Run\nJump"), first)
            db.toggle(id, first, "Run")
            val next = db.save(db.task(id)!!.copy(minutes = 20), first + 1)
            db.toggle(next, first + 1)
            db.archive(db.task(next)!!, first + 2)
            val subject = db.savePlan(PlanItem(kind = STUDY, name = "Polity"), first)
            repeat(3) { db.revise(first, subject) }
            val sample = Session(subject = subject, name = "Polity", topic = "Rights", target = 60000,
                day = first, elapsed = 10000, boot = 0)
            db.begin(sample)
            db.begin(sample.copy(finished = true))
            val result = db.overview(ReportPeriod(monday, false), monday.plusDays(4)).first()
            assertEquals(Score(1, 2), result.score)
            assertEquals(1, result.tasks.single().missed)
            assertEquals(3, result.revisions)
            assertEquals(10000L, result.millis)
            assertEquals(Score(0, 1), result.days.first().score)
            assertEquals(Score(0, 0), result.days.last().score)
        } finally { store.close() }
    }

    // Optional UI fixture, restricted to a separate application ID.
    @Test fun isolatedCalendarFixture() = runBlocking {
        Assume.assumeTrue(app.packageName.endsWith(".plancheck") &&
            InstrumentationRegistry.getArguments().getString("showReports") == "yes")
        val db = app.db
        val now = LocalDate.now()
        val day = now.toEpochDay()
        db.seed(day)
        db.seedPlan()
        val names = listOf("Wake up", "Exercise", "Current affairs", "English", "Study one topic", "SSB screening", "Revision")
        val subjects = db.plans().first().filter { it.kind == STUDY }
        val tasks = names.map { name -> db.save(Routine(title = name, minutes = 10,
            slot = 0, until = day - 1), day - 35) }
        for (i in 1L..35L) {
            tasks.forEachIndexed { j, task ->
                if (i % 4L == 0L || (i + j * 3) % 9 > j / 2) db.toggle(task, day - i)
            }
            val subject = subjects[(i % subjects.size).toInt()]
            db.begin(Session(subject = subject.id, name = subject.name, topic = "Practice $i",
                target = 3600000, elapsed = (20 + i) * 60000, day = day - i, boot = 0, finished = true))
            if (i % 3 != 0L) db.revise(day - i, subject.id)
        }
        val report = db.overview(ReportPeriod(now, true), now).first()
        assertEquals(now.dayOfMonth * 7, report.score.total)
    }
}
