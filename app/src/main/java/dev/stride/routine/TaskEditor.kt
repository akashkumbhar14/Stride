package dev.stride.routine

import android.Manifest
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditor(old: Routine?, day: Long, taken: List<String>, close: () -> Unit, submit: (Routine?) -> Unit) {
    var role by rememberSaveable { mutableStateOf(old?.role.orEmpty()) }
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf(old?.title.orEmpty()) }
    var minutes by rememberSaveable { mutableStateOf(old?.minutes?.toString() ?: "15") }
    var slot by rememberSaveable { mutableIntStateOf(old?.slot ?: 2) }
    var steps by rememberSaveable { mutableStateOf(old?.steps.orEmpty()) }
    var days by rememberSaveable { mutableStateOf(old?.days ?: "1234567") }
    var once by rememberSaveable { mutableStateOf(old?.until == day) }
    var time by rememberSaveable { mutableStateOf(old?.reminder.orEmpty()) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val manager = context.getSystemService(NotificationManager::class.java)
    var denied by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        denied = !it
    }
    fun pickTime() {
        val start = if (time.isBlank()) LocalTime.now().plusMinutes(15) else LocalTime.parse(time)
        TimePickerDialog(context, { _, h, m ->
            time = String.format(Locale.ROOT, "%02d:%02d", h, m)
            if (!manager.areNotificationsEnabled()) {
                if (Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
                else denied = true
            }
        }, start.hour, start.minute, true).show()
    }
    if (confirm) {
        AlertDialog(onDismissRequest = { confirm = false },
            title = { Text("Delete task?") },
            text = { Text("Remove ${old?.title} from today and future days? Earlier history stays saved.") },
            confirmButton = { TextButton(onClick = { submit(null) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
        return
    }
    val duration = minutes.toIntOrNull()
    val valid = title.isNotBlank() && duration != null && duration in 0..1440 && (once || days.isNotEmpty())
    AlertDialog(
        onDismissRequest = close, containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(if (old == null) "Add task" else "Edit task") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(80) }, singleLine = true,
                    label = { Text("Task name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(minutes, { minutes = it.filter { c -> c in '0'..'9' }.take(4) },
                    singleLine = true, label = { Text("Minutes (0–1440)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = duration == null || duration !in 0..1440, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(steps, { steps = it.take(2000) }, minLines = 2, maxLines = 5,
                    label = { Text("Subtasks") }, placeholder = { Text("One per line") },
                    modifier = Modifier.fillMaxWidth())
                Caption("One subtask per line. Duplicate names are merged.")
                Heading("Time of day")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    slots.forEachIndexed { i, text -> FilterChip(slot == i, { slot = i }, { Text(text) }) }
                }
                Heading("Repeat")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(!once && days == "1234567", { once = false; days = "1234567" }, { Text("Daily") })
                    FilterChip(!once && days == "12345", { once = false; days = "12345" }, { Text("Weekdays") })
                    FilterChip(once, { once = true }, { Text("Today only") })
                }
                if (!once) {
                    Caption("Tap days to customize")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun").forEachIndexed { index, label ->
                            val key = (index + 1).toString()
                            FilterChip(key in days, {
                                days = if (key in days) days.replace(key, "")
                                    else (days + key).toList().sorted().joinToString("")
                            }, { Text(label) })
                        }
                    }
                    if (days.isEmpty()) Text("Choose at least one day.", color = MaterialTheme.colorScheme.error)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { pickTime() }) {
                        Text(if (time.isEmpty()) "+ Reminder" else "Reminder $time")
                    }
                    if (time.isNotEmpty()) TextButton(onClick = { time = "" }) { Text("Clear") }
                }
                if (time.isNotEmpty()) {
                    Caption("Android may delay reminders. Past times are skipped.")
                    if (denied || !manager.areNotificationsEnabled()) {
                        TextButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")))
                        }) { Text("Enable notifications in settings") }
                    }
                }
                val available = mapOf(STUDY to "Study", SSB to "SSB", REVIEW to "Revision").filterKeys { it !in taken }
                if (available.isNotEmpty()) {
                    Heading("Plan link")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(role == "", { role = "" }, { Text("None") })
                        available.forEach { (key, label) ->
                            FilterChip(role == key, { role = key }, { Text(label) })
                        }
                    }
                    if (role == SSB) Caption("A group selected in Plan replaces these steps for that day.")
                }
                if (old != null) TextButton(onClick = { confirm = true }) {
                    Text("Delete task", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        confirmButton = {
            Button(enabled = valid, onClick = {
                submit(Routine(old?.id ?: 0, title.trim(), requireNotNull(duration), slot, steps,
                    if (once) "1234567" else days, time, day, if (once) day else Long.MAX_VALUE, role))
            }) { Text("Save") }
        }
    )
}
