package dev.stride.routine

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

@Entity
data class PlannerRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val day: Long,
    val label: String,
    val details: String,
    val amount: Int = 0
)

val upgradePlanner = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE PlannerRecord (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            category TEXT NOT NULL, day INTEGER NOT NULL, label TEXT NOT NULL, details TEXT NOT NULL,
            amount INTEGER NOT NULL)""")
    }
}

@Composable
fun PlannerTools(date: LocalDate) {
    val app = LocalContext.current.applicationContext as Stride
    val records by remember { app.db.plannerRecords() }.collectAsState(emptyList())
    val planItems by remember { app.db.plans() }.collectAsState(emptyList())
    val subjects = planItems.filter { it.kind == STUDY && !it.archived }
    var tab by rememberSaveable { mutableStateOf("") }
    val day = date.toEpochDay()
    val categories = mapOf("shift" to "Work schedule", "review" to "Revision planner",
        "practice" to "SSB practice log", "sleep" to "Sleep log")
    Panel {
        Row {
            TextButton(onClick = { tab = "shift" }, modifier = Modifier.weight(1f)) { Text("Work schedule") }
            TextButton(onClick = { tab = "review" }, modifier = Modifier.weight(1f)) { Text("Revision planner") }
        }
        Row {
            TextButton(onClick = { tab = "practice" }, modifier = Modifier.weight(1f)) { Text("SSB practice log") }
            TextButton(onClick = { tab = "sleep" }, modifier = Modifier.weight(1f)) { Text("Sleep log") }
        }
    }
    if (tab.isEmpty()) return
    key(tab) {
        val items = records.filter { it.category == tab }
        var editing by rememberSaveable { mutableLongStateOf(-1) }
        val scope = rememberCoroutineScope()
        AlertDialog(onDismissRequest = { tab = "" }, title = { Text(categories.getValue(tab)) },
            confirmButton = { TextButton(onClick = { editing = 0 }) { Text("Add entry") } },
            dismissButton = { TextButton(onClick = { tab = "" }) { Text("Close") } },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (tab == "shift") ShiftSuggestions(date, items, app.db)
                    if (tab == "review") Caption("Reviews are due 1, 3, 7 and 14 days after the study date.")
                    if (tab == "sleep") {
                        val recent = items.filter { it.day in day - 6..day }
                        if (recent.isNotEmpty()) Caption("7-day average · ${durationText(recent.map { it.amount }.average().toLong() * 60000)}")
                    }
                    if (items.isEmpty()) Caption("No entries yet.")
                    val ordered = if (tab == "review") items.sortedBy {
                        it.day + (listOf(1, 3, 7, 14).getOrNull(it.amount) ?: 99)
                    } else items
                    ordered.forEach { record ->
                        HorizontalDivider()
                        Text(record.label)
                        val whenLogged = LocalDate.ofEpochDay(record.day).label("d MMM yyyy")
                        when (tab) {
                            "review" -> {
                                val offset = listOf(1, 3, 7, 14).getOrNull(record.amount)
                                if (offset == null) Caption("All four reviews complete")
                                else {
                                    val due = record.day + offset
                                    Caption((if (due <= day) "Due · " else "Upcoming · ") + LocalDate.ofEpochDay(due).label("d MMM"))
                                    TextButton(enabled = due <= day, onClick = {
                                        scope.launch { app.db.completeScheduledReview(record.id, record.amount, day) }
                                    }) { Text("Complete scheduled review") }
                                }
                            }
                            "sleep" -> Caption("$whenLogged · ${record.details} · ${durationText(record.amount * 60000L)}")
                            else -> Caption("$whenLogged · ${record.details}" +
                                if (tab == "practice" && record.amount > 0) " · ${record.amount} min" else "")
                        }
                        TextButton(onClick = { editing = record.id }) { Text("Edit") }
                    }
                }
            })
        if (editing >= 0) {
            val old = items.find { it.id == editing }
            PlannerEditor(tab, old, date, subjects, { editing = -1 },
                save = { updated -> editing = -1; scope.launch { app.db.savePlanner(updated) } },
                remove = { editing = -1; if (old != null) scope.launch { app.db.removePlanner(old) } })
        }
    }
}

private fun times(text: String): Pair<LocalTime, LocalTime>? {
    val parts = text.split('-').map { it.trim() }
    return if (parts.size == 2) runCatching { LocalTime.parse(parts[0]) to LocalTime.parse(parts[1]) }.getOrNull() else null
}

private fun minute(time: LocalTime) = time.hour * 60 + time.minute

@Composable
private fun PlannerEditor(category: String, old: PlannerRecord?, date: LocalDate, subjects: List<PlanItem>,
                          close: () -> Unit, save: (PlannerRecord) -> Unit, remove: () -> Unit) {
    var label by rememberSaveable { mutableStateOf(old?.label ?: when (category) {
        "shift" -> "Work"; "sleep" -> "Sleep"; else -> ""
    }) }
    var details by rememberSaveable { mutableStateOf(old?.details.orEmpty()) }
    var stamp by rememberSaveable { mutableStateOf(old?.let { LocalDate.ofEpochDay(it.day) }?.toString() ?: date.toString()) }
    var minutes by rememberSaveable { mutableStateOf(old?.amount?.toString() ?: "0") }
    var subjectMenu by remember { mutableStateOf(false) }
    val parsed = runCatching { LocalDate.parse(stamp) }.getOrNull()
    val pair = times(details)
    val span = pair?.let { (minute(it.second) - minute(it.first) + 1440) % 1440 } ?: 0
    val valid = parsed != null && parsed.year in 1900..2200 && label.isNotBlank() && when (category) {
        "shift" -> span > 0 || details.equals("Off", true)
        "sleep" -> span > 0 && parsed <= date
        "practice" -> minutes.toIntOrNull() in 0..1440 && parsed <= date
        else -> parsed <= date
    }
    AlertDialog(onDismissRequest = close, title = { Text(if (old == null) "Add entry" else "Edit entry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(label, { label = it.take(100) }, label = { Text(when (category) {
                    "review" -> "Study topic"; "practice" -> "Group or exercise"; else -> "Name"
                }) }, singleLine = true)
                OutlinedTextField(stamp, { stamp = it.take(10) }, label = {
                    Text(if (category == "sleep") "Wake date (YYYY-MM-DD)" else "Date (YYYY-MM-DD)")
                }, singleLine = true)
                if (category == "review") Box {
                    TextButton(onClick = { subjectMenu = true }) {
                        Text(subjects.find { it.id.toString() == details }?.name ?: "Link a subject (optional)")
                    }
                    DropdownMenu(expanded = subjectMenu, onDismissRequest = { subjectMenu = false }) {
                        DropdownMenuItem(text = { Text("No subject link") }, onClick = {
                            details = ""
                            subjectMenu = false
                        })
                        subjects.forEach { subject ->
                            DropdownMenuItem(text = { Text(subject.name) }, onClick = {
                                details = subject.id.toString()
                                subjectMenu = false
                            })
                        }
                    }
                }
                if (category != "review") OutlinedTextField(details, { details = it.take(2000) }, label = { Text(when (category) {
                    "shift" -> "HH:mm-HH:mm or Off"; "sleep" -> "Bedtime-wake time (HH:mm-HH:mm)"
                    else -> "Score, feedback or notes"
                }) })
                if (category == "practice") OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(4) },
                    label = { Text("Minutes practiced") }, singleLine = true)
                if (old != null) TextButton(onClick = remove) { Text("Remove entry") }
            }
        }, confirmButton = {
            Button(enabled = valid, onClick = {
                val amount = when (category) {
                    "sleep" -> span; "practice" -> minutes.toInt(); else -> old?.amount ?: 0
                }
                save(PlannerRecord(old?.id ?: 0, category, requireNotNull(parsed).toEpochDay(),
                    label.trim(), details.trim(), amount))
            }) { Text("Save") }
        }, dismissButton = { TextButton(onClick = close) { Text("Cancel") } })
}

@Composable
private fun ShiftSuggestions(date: LocalDate, shifts: List<PlannerRecord>, db: Journal) {
    val day = date.toEpochDay()
    val shift = shifts.firstOrNull { it.day == day }
    val previous = shifts.firstOrNull { it.day == day - 1 }
    val work = shift?.let { times(it.details) }
    val overnight = previous?.let { times(it.details) }?.takeIf { it.second < it.first }
    val rows by remember(day) { db.rows(day) }.collectAsState(emptyList())
    if (shift == null && overnight == null) {
        Caption("Add today's work hours or enter Off for a day away from work.")
        return
    }
    val workStart = work?.let { minute(it.first) } ?: 1440
    val workEnd = work?.let { if (it.second < it.first) 1440 else minute(it.second) }
        ?: overnight?.let { minute(it.second) } ?: 0
    var before = maxOf(6 * 60, overnight?.let { minute(it.second) } ?: 0)
    var after = maxOf(before, workEnd)
    val noWork = work == null && overnight == null
    Caption("${date.label("EEE, d MMM")} · ${shift?.details ?: "Overnight shift"}")
    Caption("Suggested start times for unfinished tasks")
    rows.filter { it.routine.due(day) && !it.complete }.forEach { row ->
        val task = row.routine
        val length = maxOf(task.minutes, 1)
        val start = if (noWork || task.slot == 0) {
            if (before + length <= workStart) before.also { before += length } else -1
        } else -1
        val suggested = if (start >= 0) start else {
            after = maxOf(after, before)
            if (after + length <= 1440) after.also { after += length } else -1
        }
        Caption(task.title + " · " + if (suggested < 0) "No time available"
            else LocalTime.of(suggested / 60, suggested % 60).toString())
    }
}

@Composable
fun WeeklyTargets(date: LocalDate) {
    val app = LocalContext.current.applicationContext as Stride
    val period = remember(date) { ReportPeriod(date, false) }
    val report by remember(period, date) { app.db.overview(period, date) }.collectAsState(null)
    val records by remember { app.db.plannerRecords() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf(false) }
    var focus by rememberSaveable { mutableStateOf("") }
    var tasks by rememberSaveable { mutableStateOf("") }
    var ssb by rememberSaveable { mutableStateOf("") }
    val start = period.start.toEpochDay()
    val goal = records.firstOrNull { it.category == "goal" }
    val targets = goal?.details.orEmpty().split(",").mapNotNull { it.toIntOrNull() }
    val values = listOf(focus, tasks, ssb)
    Panel {
        Heading("Weekly goals")
        val done = report
        if (targets.size == 3 && done != null) {
            val actual = listOf((done.millis / 60000).toInt(), done.score.done,
                records.filter { it.category == "practice" && it.day in start..date.toEpochDay() }.sumOf { it.amount })
            listOf("Study minutes", "Completed tasks", "SSB minutes").forEachIndexed { index, name ->
                Caption("$name · ${actual[index]} / ${targets[index]}")
                LinearProgressIndicator(progress = { (actual[index].toFloat() / targets[index]).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth())
            }
        } else Caption("Set recurring targets for study, tasks and SSB practice.")
        TextButton(onClick = {
            focus = targets.getOrNull(0)?.toString() ?: "300"
            tasks = targets.getOrNull(1)?.toString() ?: "25"
            ssb = targets.getOrNull(2)?.toString() ?: "90"
            editing = true
        }) { Text("Edit goals") }
    }
    if (editing) AlertDialog(onDismissRequest = { editing = false }, title = { Text("Weekly targets") },
        text = {
            Column {
                val setters = listOf<(String) -> Unit>({ focus = it }, { tasks = it }, { ssb = it })
                listOf("Study minutes", "Completed tasks", "SSB minutes").forEachIndexed { index, name ->
                    OutlinedTextField(values[index], { setters[index](it.filter(Char::isDigit).take(5)) },
                        label = { Text(name) }, singleLine = true)
                }
            }
        }, confirmButton = {
            Button(enabled = values.all { (it.toIntOrNull() ?: 0) > 0 }, onClick = {
                editing = false
                scope.launch { app.db.savePlanner(PlannerRecord(goal?.id ?: 0, "goal", start,
                    "Weekly", values.joinToString(","))) }
            }) { Text("Save") }
        }, dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } })
}
