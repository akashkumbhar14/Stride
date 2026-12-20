package dev.stride.routine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Completion(val day: Long, val task: Long)
data class StudyTime(val day: Long, val subject: Long, val name: String, val topic: String, val elapsed: Long)
data class Score(val done: Int, val total: Int) {
    val rate get() = if (total == 0) 0f else done.toFloat() / total
    val percent get() = if (total == 0) 0 else (done * 100L / total).toInt()
    val rating get() = when {
        total == 0 -> "No scheduled tasks"
        percent >= 90 -> "Excellent"
        percent >= 75 -> "Good"
        percent >= 60 -> "Average"
        percent >= 40 -> "Needs improvement"
        else -> "Poor"
    }
}

fun LocalDate.label(pattern: String): String = format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))

data class ReportPeriod(val anchor: LocalDate, val monthly: Boolean) {
    val start: LocalDate = if (monthly) anchor.withDayOfMonth(1) else anchor.minusDays(anchor.dayOfWeek.value - 1L)
    val end: LocalDate = if (monthly) start.plusMonths(1).minusDays(1) else start.plusDays(6)
    val offset = start.dayOfWeek.value - 1
    val title = when {
        monthly -> start.label("MMMM yyyy")
        start.year != end.year -> start.label("d MMM yy") + " – " + end.label("d MMM yy")
        start.month != end.month -> start.label("d MMM") + " – " + end.label("d MMM yyyy")
        else -> start.label("d") + "–" + end.label("d MMM yyyy")
    }
    fun shift(amount: Long): LocalDate =
        if (monthly) start.plusMonths(amount) else start.plusWeeks(amount)
}

data class TaskResult(val name: String, val score: Score, val missed: Int)
data class SubjectResult(val name: String, val millis: Long, val revisions: Int)
data class DayResult(val date: LocalDate, val score: Score, val study: List<StudyTime>, val revisions: List<String>)
data class Badge(val name: String, val hint: String, val earned: Boolean)
data class Overview(
    val days: List<DayResult>, val score: Score, val tasks: List<TaskResult>,
    val subjects: List<SubjectResult>, val streak: Int, val best: Int, val badges: List<Badge>
) {
    val millis = subjects.sumOf { it.millis }
    val revisions = subjects.sumOf { it.revisions }
}

private class Tally(var done: Int = 0, var total: Int = 0, var missed: Int = 0) {
    fun count(complete: Boolean, closed: Boolean) {
        total++
        if (complete) done++ else if (closed) missed++
    }
    fun score() = Score(done, total)
}

// Count only scheduled parent tasks. Each stored routine version owns its own date interval.
fun computeReport(period: ReportPeriod, today: LocalDate, routines: List<Routine>,
                  completed: List<Completion>, study: List<StudyTime>, reviews: List<Revision>,
                  plans: List<PlanItem>): Overview {
    val first = period.start.toEpochDay()
    val now = today.toEpochDay()
    val cutoff = minOf(now, period.end.toEpochDay())
    val marks = completed.toHashSet()
    val calendar = sortedMapOf<Long, Tally>()
    val totals = Tally()
    val tasks = mutableMapOf<String, Tally>()
    for (routine in routines) {
        for (day in routine.since..minOf(cutoff, routine.until)) {
            if (!routine.due(day)) continue
            val done = Completion(day, routine.id) in marks
            calendar.getOrPut(day) { Tally() }.count(done, day < now)
            if (day >= first) {
                totals.count(done, day < now)
                tasks.getOrPut(routine.title) { Tally() }.count(done, day < now)
            }
        }
    }
    var streak = 0
    var best = 0
    for ((day, tally) in calendar) {
        if (tally.done == tally.total) {
            streak++
            best = maxOf(best, streak)
        } else if (day != now) streak = 0
    }
    val names = plans.associate { it.id to it.name + if (it.archived) " (removed)" else "" }
    val sessions = study.filter { it.day in first..cutoff }
    val revisions = reviews.filter { it.day in first..cutoff }
    val byDay = sessions.groupBy { it.day }
    val reviewDays = revisions.groupBy { it.day }
    val days = (first..period.end.toEpochDay()).map { day ->
        DayResult(LocalDate.ofEpochDay(day), calendar[day]?.score() ?: Score(0, 0),
            byDay[day].orEmpty(), reviewDays[day].orEmpty().map { names[it.subject] ?: "Subject" })
    }
    val bySubject = sessions.groupBy { it.subject }
    val counts = revisions.groupingBy { it.subject }.eachCount()
    val subjects = (bySubject.keys + counts.keys).map { id ->
        val entries = bySubject[id].orEmpty()
        SubjectResult(names[id] ?: entries.firstOrNull()?.name ?: "Subject",
            entries.sumOf { it.elapsed }, counts[id] ?: 0)
    }.sortedWith(compareByDescending<SubjectResult> { it.millis }.thenByDescending { it.revisions })
    val breakdown = tasks.map { (name, n) -> TaskResult(name, n.score(), n.missed) }
        .sortedWith(compareByDescending<TaskResult> { it.missed }.thenBy { it.score.rate }.thenBy { it.name })
    val badges = listOf(
        Badge("First step", "Finish a task", calendar.values.any { it.done > 0 }),
        Badge("Perfect day", "Finish every task in a day", best >= 1),
        Badge("Seven strong", "7 perfect scheduled days in a row", best >= 7),
        Badge("Deep focus", "Save 10 hours of study", study.filter { it.day <= cutoff }.sumOf { it.elapsed } >= 36000000L),
        Badge("Recall", "Log 20 revisions", reviews.count { it.day <= cutoff } >= 20)
    )
    return Overview(days, totals.score(), breakdown, subjects, streak, best, badges)
}

fun Journal.overview(period: ReportPeriod, today: LocalDate): Flow<Overview> {
    val end = minOf(today, period.end).toEpochDay()
    return combine(reportRoutines(end), completions(end), finishedStudy(end).distinctUntilChanged(),
        revisions(), plans()) { tasks, marks, sessions, events, options ->
        computeReport(period, today, tasks, marks, sessions, events, options)
    }.flowOn(Dispatchers.Default)
}
