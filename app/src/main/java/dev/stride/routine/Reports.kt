package dev.stride.routine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun ReportsScreen(today: LocalDate) {
    val db = (LocalContext.current.applicationContext as Stride).db
    var monthly by rememberSaveable { mutableStateOf(false) }
    var anchor by rememberSaveable { mutableLongStateOf(Long.MAX_VALUE) }
    val date = LocalDate.ofEpochDay(minOf(today.toEpochDay(), anchor))
    val period = remember(date, monthly) { ReportPeriod(date, monthly) }
    val current = today <= period.end
    val colors = MaterialTheme.colorScheme
    Options(listOf("Weekly", "Monthly"), if (monthly) 1 else 0) {
        if (monthly != (it == 1)) {
            if (current) anchor = Long.MAX_VALUE
            monthly = it == 1
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { anchor = period.shift(-1).toEpochDay() }) {
            Icon(Icons.Outlined.ChevronLeft, "Previous period")
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Heading(period.title) }
        IconButton(enabled = !current, onClick = {
            val next = period.shift(1)
            anchor = if (ReportPeriod(next, monthly).end >= today) Long.MAX_VALUE else next.toEpochDay()
        }) { Icon(Icons.Outlined.ChevronRight, "Next period") }
    }
    if (!current) TextButton(onClick = { anchor = Long.MAX_VALUE }) { Text("Back to current period") }
    val report = key(period, today) {
        remember(period, today) { db.overview(period, today) }.collectAsState(null).value
    } ?: run { LinearProgressIndicator(Modifier.fillMaxWidth()); return }
    val score = report.score
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Dial(score.rate) {
                Text(if (score.total > 0) "${score.percent}%" else "—", fontSize = 21.sp,
                    fontWeight = FontWeight.Bold)
                Caption("Done")
            }
            Column(Modifier.weight(1f)) {
                Text(score.rating, fontWeight = FontWeight.Bold, fontSize = 19.sp,
                    color = if (score.percent >= 75) colors.secondary else colors.primary)
                if (score.total > 0) Caption("${score.done} of ${score.total} tasks completed")
                if (current) Caption("So far · through ${today.label("d MMM")}")
            }
        }
        HorizontalDivider()
        Row {
            Column(Modifier.weight(1f)) { Heading(durationText(report.millis)); Caption("Study time") }
            Column(Modifier.weight(1f)) { Heading("${report.revisions}"); Caption("Revisions") }
            Column(Modifier.weight(1f)) {
                Heading("${report.days.count { it.score.total > 0 && it.score.done == it.score.total }}")
                Caption("Perfect days")
            }
        }
    }
    Heatmap(db, period, today, report.days)
    Heading("Task completion")
    Panel {
        val worst = report.tasks.firstOrNull()
        when {
            worst == null -> Caption("No routines scheduled in this period through today.")
            worst.missed > 0 -> Text("Most missed · ${worst.name} (${worst.missed})", color = colors.primary,
                fontWeight = FontWeight.SemiBold)
            else -> Caption("No missed tasks on completed days.")
        }
        if (current && report.tasks.isNotEmpty()) Caption("Unfinished tasks today are still pending.")
        report.tasks.forEach { task ->
            val result = task.score
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(task.name, fontSize = 14.sp)
                    if (task.missed > 0) Caption("Missed · ${task.missed}")
                }
                Caption("${result.done}/${result.total} · ${result.percent}%")
            }
            LinearProgressIndicator(progress = { result.rate }, modifier = Modifier.fillMaxWidth().height(7.dp),
                color = if (result.percent < 75) colors.primary else colors.secondary,
                trackColor = colors.surfaceVariant)
        }
    }
    Heading("Study by subject")
    Panel {
        val sessions = report.days.flatMap { it.study }
        val activeDays = report.days.count { it.study.isNotEmpty() }
        if (sessions.isNotEmpty()) Caption("${sessions.size} sessions · $activeDays study days · ${durationText(report.millis / sessions.size)} average session")
        if (report.subjects.isEmpty()) Caption("No saved sessions or revisions during this period.")
        report.subjects.forEach { subject ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(subject.name, fontWeight = FontWeight.Medium)
                    Caption("Revisions · ${subject.revisions}")
                }
                Text(durationText(subject.millis), color = colors.secondary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    Heading("Streaks & badges")
    Panel {
        Caption("All activity through ${minOf(today, period.end).label("d MMM yyyy")}")
        Row {
            Column(Modifier.weight(1f)) {
                Heading("${report.streak} days")
                Caption(if (current) "Current streak" else "Streak at period end")
            }
            Column(Modifier.weight(1f)) { Heading("${report.best} days"); Caption("Longest streak") }
        }
        Caption("Finish every scheduled task to extend your streak. Rest days are skipped.")
        HorizontalDivider()
        report.badges.forEach { badge ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(if (badge.earned) Icons.Outlined.EmojiEvents else Icons.Outlined.Lock,
                    if (badge.earned) "Earned" else "Locked",
                    tint = if (badge.earned) colors.primary else colors.onSurfaceVariant)
                Column {
                    Text(badge.name, fontWeight = FontWeight.Medium)
                    Caption(badge.hint)
                }
            }
        }
    }
}

@Composable
private fun heat(level: Int): Color {
    val colors = MaterialTheme.colorScheme
    return lerp(colors.surfaceVariant, colors.secondary, listOf(0f, .23f, .40f, .76f, 1f)[level])
}

@Composable
private fun Heatmap(db: Journal, period: ReportPeriod, today: LocalDate, days: List<DayResult>) {
    val colors = MaterialTheme.colorScheme
    var detail by rememberSaveable(period.start, period.monthly) { mutableIntStateOf(-1) }
    Panel {
        Heading("Daily completion")
        Caption("Tap a date for tasks, topics and revisions.")
        Row {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Caption(it) }
            }
        }
        repeat((days.size + period.offset + 6) / 7) { week ->
            Row {
                repeat(7) { weekday ->
                    val i = week * 7 + weekday - period.offset
                    Box(Modifier.weight(1f).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                        val day = days.getOrNull(i)
                        if (day != null) {
                            val future = day.date > today
                            val level = when {
                                day.score.total == 0 -> -1
                                day.score.done == 0 -> 0
                                day.score.percent < 50 -> 1
                                day.score.percent < 75 -> 2
                                day.score.percent < 100 -> 3
                                else -> 4
                            }
                            val desc = when {
                                future -> "future"
                                level < 0 -> "no scheduled tasks"
                                else -> "${day.score.done} of ${day.score.total} completed"
                            }
                            val shape = RoundedCornerShape(7.dp)
                            val ring = if (day.date == today) Modifier.border(2.dp, colors.primary, shape) else Modifier
                            Box(Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(shape)
                                .background(if (level >= 0) heat(level) else Color.Transparent)
                                .then(ring).clickable(enabled = !future) { detail = i }
                                .semantics { contentDescription = day.date.label("d MMMM yyyy") + ", " + desc },
                                contentAlignment = Alignment.Center) {
                                Text(day.date.dayOfMonth.toString(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    color = when {
                                        future -> colors.onSurfaceVariant.copy(alpha = .55f)
                                        level < 0 -> colors.onSurfaceVariant
                                        level >= 3 -> colors.onSecondary
                                        else -> colors.onSurface
                                    })
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically) {
            Caption("0%")
            repeat(5) { n ->
                Spacer(Modifier.padding(horizontal = 3.dp).size(13.dp).background(heat(n), RoundedCornerShape(3.dp)))
            }
            Caption("100%")
        }
        Caption("No fill means no tasks due or a future date.")
    }
    days.getOrNull(detail)?.let { DayDialog(db, it, today) { detail = -1 } }
}

@Composable
private fun DayDialog(db: Journal, day: DayResult, today: LocalDate, close: () -> Unit) {
    val key = day.date.toEpochDay()
    val rows by remember(key) { db.rows(key) }.collectAsState(emptyList())
    val plans by remember(key) { db.selections(key) }.collectAsState(emptyList())
    AlertDialog(onDismissRequest = close, containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(day.date.label("EEE, d MMM yyyy")) },
        confirmButton = { TextButton(onClick = close) { Text("Close") } },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Tasks · ${day.score.done}/${day.score.total}")
                if (day.score.total == 0) Caption("No scheduled tasks.")
                rows.filter { it.routine.due(key) }.forEach { row ->
                    val t = row.routine
                    val choice = plans.firstOrNull { it.selected && it.kind == t.role }
                    val name = when (choice?.kind) {
                        SSB -> "SSB · ${choice.name}"
                        STUDY -> "${choice.name} · ${t.title}"
                        else -> t.title
                    }
                    val state = if (row.complete) "Done" else if (day.date == today) "Pending" else "Missed"
                    Row {
                        Text(name, Modifier.weight(1f))
                        Text(state, color = if (row.complete) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.primary)
                    }
                    val steps = (choice?.steps ?: t.steps).items()
                    if (steps.isNotEmpty()) Caption(steps.joinToString(" · ") {
                        (if (it in row.checked.items()) "✓ " else "○ ") + it
                    })
                }
                HorizontalDivider()
                Heading("Study · ${durationText(day.study.sumOf { it.elapsed })}")
                day.study.forEach { Caption("${it.name} · ${it.topic} · ${durationText(it.elapsed)}") }
                Heading("Revisions · ${day.revisions.size}")
                day.revisions.groupingBy { it }.eachCount().forEach { (subject, count) ->
                    Caption("$subject × $count")
                }
            }
        })
}
