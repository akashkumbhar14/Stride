package dev.stride.routine

import android.app.NotificationManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PlanScreen(day: Long) {
    val app = LocalContext.current.applicationContext as Stride
    val db = app.db
    val plans by remember { db.plans() }.collectAsState(emptyList())
    val picks by remember(day) { db.selections(day) }.collectAsState(emptyList())
    val history by remember { db.revisions() }.collectAsState(emptyList())
    val routines by remember(day) { db.rows(day) }.collectAsState(emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableLongStateOf(-1) }
    var log by rememberSaveable { mutableLongStateOf(-1) }
    val kind = if (tab == 0) STUDY else SSB
    val visible = plans.filter { it.kind == kind && !it.archived }
    val today = picks.find { it.selected && it.kind == kind }
    val linked = routines.find { it.routine.role == kind }?.routine
    val colors = MaterialTheme.colorScheme
    fun dismissDone(role: String) {
        app.scope.launch {
            val task = db.linked(day, role) ?: return@launch
            if (db.mark(day, task.id)?.complete == true)
                app.getSystemService(NotificationManager::class.java).cancel(task.id.toInt())
        }
    }
    Options(listOf("Subjects", "SSB groups"), tab) { tab = it }
    Panel {
        Caption(if (kind == STUDY) "Today’s subject" else "Today’s SSB group")
        Heading(today?.name ?: if (kind == STUDY) "Choose a subject" else "Choose a group")
        Caption(when {
            linked == null -> "Link a task in Today using Edit → Plan link."
            !linked.due(day) -> "Your linked task is off today."
            else -> "${slots[linked.slot]} · ${linked.minutes} min"
        })
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (kind == STUDY) "Subjects to study" else "SSB preparation",
            Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        TextButton(onClick = { editing = 0 }) {
            Text(if (kind == STUDY) "+ Add subject" else "+ Add group")
        }
    }
    if (visible.isEmpty()) Caption(if (kind == STUDY) "Add your first subject." else "Add your first group and its tasks.")
    visible.sortedByDescending { it.id == today?.item }.forEach { item ->
        key(item.id) {
            val selected = item.id == today?.item
            val snapshot = picks.find { it.item == item.id }
            val completed = snapshot?.checked.orEmpty().items()
            val count = history.count { it.subject == item.id }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected, onClick = {
                        app.scope.launch { db.choose(day, item.id); dismissDone(kind) }
                    }, modifier = Modifier.semantics { contentDescription = "Use ${item.name} today" })
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.SemiBold,
                            color = if (selected) colors.primary else colors.onSurface)
                        Caption(if (kind == STUDY) "Revisions · $count"
                            else "${completed.size}/${item.steps.items().size} tasks today")
                    }
                    IconButton(onClick = { editing = item.id }) {
                        Icon(Icons.Outlined.Edit, "Edit ${item.name}", Modifier.size(19.dp))
                    }
                }
                if (kind == STUDY) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = {
                            app.scope.launch { db.revise(day, item.id); dismissDone(REVIEW) }
                        }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.AddTask, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Complete revision")
                        }
                        IconButton(onClick = { log = item.id }) {
                            Icon(Icons.Outlined.History, "History for ${item.name}")
                        }
                    }
                } else if (selected) {
                    HorizontalDivider()
                    item.steps.items().forEach { task ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(task in completed, onCheckedChange = {
                                app.scope.launch { db.togglePlan(day, item.id, task); dismissDone(SSB) }
                            }, modifier = Modifier.semantics { contentDescription = "Complete $task" })
                            Text(task)
                        }
                    }
                    TextButton(onClick = { editing = item.id }) { Text("+ Add or edit tasks") }
                } else Caption(item.steps.items().joinToString(" · "))
            }
        }
    }
    if (kind == STUDY) {
        TextButton(onClick = { log = 0 }) { Text("All revision history (${history.size})") }
        Caption("Every tap records a revision. Your scheduled Revision task counts once per day.")
    }
    Heading("Workday schedule")
    Panel {
        slots.forEachIndexed { i, title ->
            val tasks = routines.filter { it.routine.slot == i && it.routine.due(day) }
            Row {
                Text(title, Modifier.weight(1f))
                Caption("${tasks.count { it.complete }}/${tasks.size} · ${tasks.sumOf { it.routine.minutes }} min")
            }
        }
    }
    if (editing >= 0) {
        val item = plans.find { it.id == editing } ?: PlanItem(kind = kind, name = "")
        PlanEditor(item, visible, { editing = -1 }) { value ->
            editing = -1
            app.scope.launch { db.savePlan(value, day); dismissDone(value.kind) }
        }
    }
    if (log >= 0) {
        val records = history.filter { log == 0L || it.subject == log }
        val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
        val clock = DateTimeFormatter.ofPattern("HH:mm:ss")
        AlertDialog(onDismissRequest = { log = -1 }, title = { Text("Revision history") },
            containerColor = colors.surface, confirmButton = {
                TextButton(onClick = { log = -1 }) { Text("Close") }
            }, text = {
                if (records.isEmpty()) Text("No revisions yet.")
                else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(records, key = { it.id }) { event ->
                        val subject = plans.find { it.id == event.subject }
                        Column {
                            Text(subject?.name.orEmpty() + if (subject?.archived == true) " (removed)" else "",
                                fontWeight = FontWeight.SemiBold)
                            val timestamp = Instant.ofEpochMilli(event.time).atZone(ZoneId.systemDefault())
                            Caption(LocalDate.ofEpochDay(event.day).format(dateFormat) + " · " + timestamp.format(clock))
                        }
                    }
                }
            })
    }
}

@Composable
private fun PlanEditor(item: PlanItem, existing: List<PlanItem>, close: () -> Unit, save: (PlanItem) -> Unit) {
    var name by rememberSaveable { mutableStateOf(item.name) }
    var steps by rememberSaveable { mutableStateOf(item.steps) }
    var remove by rememberSaveable { mutableStateOf(false) }
    val group = item.kind == SSB
    val type = if (group) "group" else "subject"
    val duplicate = existing.any { it.id != item.id && it.name.equals(name.trim(), ignoreCase = true) }
    if (remove) {
        AlertDialog(onDismissRequest = { remove = false }, title = { Text("Remove ${item.name}?") },
            text = { Text("This removes the $type from Plan and clears its selection today. Earlier records are kept.") },
            confirmButton = { TextButton(onClick = { save(item.copy(archived = true)) }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { remove = false }) { Text("Cancel") } })
        return
    }
    AlertDialog(onDismissRequest = close, containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(if (item.id == 0L) "Add $type" else "Edit $type") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(80) }, singleLine = true,
                    label = { Text(if (group) "Group name" else "Subject name") }, isError = duplicate)
                if (duplicate) Text("That name is already in use.", color = MaterialTheme.colorScheme.error)
                if (group) {
                    OutlinedTextField(steps, { steps = it.take(2000) }, minLines = 4, maxLines = 8,
                        label = { Text("Tasks") })
                    Caption("One task per line. Matching names keep their checkmarks. Duplicate lines are merged.")
                }
                if (item.id != 0L) TextButton(onClick = { remove = true }) {
                    Text("Remove $type", color = MaterialTheme.colorScheme.error)
                }
            }
        }, dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        confirmButton = {
            Button(enabled = !duplicate && name.isNotBlank() && (!group || steps.isNotBlank()),
                onClick = { save(item.copy(name = name, steps = steps)) }) { Text("Save") }
        })
}
