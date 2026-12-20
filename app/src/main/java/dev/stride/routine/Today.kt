package dev.stride.routine

import android.app.NotificationManager
import android.content.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun currentDate(): LocalDate {
    val context = LocalContext.current
    var date by remember { mutableStateOf(LocalDate.now()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { date = LocalDate.now() }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_SCREEN_ON)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return date
}

@Composable
fun TodayScreen(date: LocalDate, openToday: Int) {
    val app = LocalContext.current.applicationContext as Stride
    val now = date.toEpochDay()
    var previous by rememberSaveable(now, openToday) { mutableLongStateOf(-1) }
    val day = if (previous < 0) now else previous.coerceAtMost(now)
    val live = day == now
    var showAll by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable(day) { mutableLongStateOf(-1) }
    var editing by rememberSaveable(now, openToday) { mutableLongStateOf(-1) }
    val first by produceState(now, now) { value = app.db.firstDay() ?: now }
    val rows = key(day) {
        remember(day) { app.db.rows(day) }.collectAsState(initial = null).value
    } ?: run { LinearProgressIndicator(Modifier.fillMaxWidth()); return }
    val plans by remember(day) { app.db.selections(day) }.collectAsState(emptyList())
    val due = rows.filter { it.routine.due(day) }
    val studied by remember(day) { app.db.studied(day) }.collectAsState(0L)
    val done = due.count { it.complete }
    val remaining = due.filterNot { it.complete }.sumOf { it.routine.minutes }
    val colors = MaterialTheme.colorScheme
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Dial(if (due.isEmpty()) 0f else done.toFloat() / due.size) {
                Text("$done / ${due.size}", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Caption("Done")
            }
            Column(Modifier.weight(1f)) {
                Text(when {
                    due.isEmpty() -> "Rest day"
                    done == due.size -> "All done"
                    due.size - done == 1 -> "1 task left"
                    else -> "${due.size - done} tasks left"
                }, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                Caption(if (live) "$remaining min remaining" else "$remaining min unfinished")
                Caption("${due.sumOf { it.routine.minutes }} min planned")
                if (studied > 0) Text("${durationText(studied)} studied", color = colors.secondary)
            }
        }
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { previous = day - 1 }, enabled = day > first) {
                Icon(Icons.Outlined.ChevronLeft, "Previous day")
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (live) Text("Today", fontWeight = FontWeight.Medium)
                else TextButton(onClick = { previous = -1 }) {
                    Text(LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)) + " · Today ↩")
                }
            }
            IconButton(onClick = { previous = day + 1 }, enabled = !live) {
                Icon(Icons.Outlined.ChevronRight, "Next day")
            }
        }
    }
    if (live) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { showAll = !showAll }) {
                Text(if (showAll) "Show due only" else "All tasks (${rows.size})")
            }
            Button(onClick = { editing = 0 }) { Text("+ Add task") }
        }
    } else Caption("Saved history · Read only")
    val visible = if (live && showAll) rows else due
    if (visible.isEmpty()) Caption("No tasks scheduled for this day.")
    slots.forEachIndexed { index, slot ->
        val group = visible.filter { it.routine.slot == index }
        if (group.isNotEmpty()) {
            Heading(slot)
            Panel {
                group.forEachIndexed { position, row ->
                    val choice = plans.firstOrNull { it.selected && it.kind == row.routine.role }
                    val t = when (choice?.kind) {
                        SSB -> row.routine.copy(title = "SSB · ${choice.name}", steps = choice.steps)
                        STUDY -> row.routine.copy(title = "${choice.name} · ${row.routine.title}")
                        else -> row.routine
                    }
                    if (position > 0) HorizontalDivider()
                    val active = live && t.due(day)
                    val steps = t.steps.items()
                    val marked = row.checked.items()
                    fun toggle(step: String?) {
                        app.scope.launch {
                            app.db.toggle(t.id, day, step)
                            if (app.db.mark(day, t.id)?.complete == true)
                                app.getSystemService(NotificationManager::class.java).cancel(t.id.toInt())
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(row.complete, onCheckedChange = { toggle(null) }, enabled = active,
                            modifier = Modifier.semantics { contentDescription = "Complete ${t.title}" },
                            colors = CheckboxDefaults.colors(checkedColor = colors.secondary, checkmarkColor = colors.onSecondary))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, fontWeight = FontWeight.Medium)
                            val info = listOfNotNull(
                                if (!t.due(day)) "Not due today" else null,
                                if (t.minutes > 0) "${t.minutes} min" else null,
                                if (steps.isNotEmpty()) "${marked.size}/${steps.size} steps" else null,
                                if (t.reminder.isNotBlank()) "Reminder ${t.reminder}" else null
                            )
                            if (info.isNotEmpty()) Caption(info.joinToString(" · "))
                        }
                        if (steps.isNotEmpty()) IconButton(onClick = {
                            expanded = if (expanded == t.id) -1 else t.id
                        }) {
                            Icon(if (expanded == t.id) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                (if (expanded == t.id) "Collapse " else "Expand ") + t.title)
                        }
                        if (live) IconButton(onClick = { editing = t.id }) {
                            Icon(Icons.Outlined.Edit, "Edit ${t.title}", Modifier.size(19.dp), tint = colors.onSurfaceVariant)
                        }
                    }
                    if (expanded == t.id) steps.forEach { step ->
                        Row(Modifier.padding(start = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(step in marked, onCheckedChange = { toggle(step) }, enabled = active,
                                modifier = Modifier.semantics { contentDescription = "Complete $step" })
                            Text(step, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
    if (live && editing >= 0) {
        val old = rows.firstOrNull { it.routine.id == editing }?.routine
        val taken = rows.filter { it.routine.id != editing }.map { it.routine.role }
        if (editing == 0L || old != null) TaskEditor(old, day, taken, close = { editing = -1 }) { value ->
            editing = -1
            if (value != null && !value.due(day)) showAll = true
            app.scope.launch {
                if (value == null) app.db.archive(requireNotNull(old), day)
                else {
                    val id = app.db.save(value, day)
                    app.schedule(value.copy(id = id))
                }
                if (old != null) app.cancelReminder(old.id)
            }
        }
    }
}
