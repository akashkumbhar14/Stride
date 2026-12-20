package dev.stride.routine

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun FocusScreen(day: Long) {
    val context = LocalContext.current
    val app = context.applicationContext as Stride
    val db = app.db
    val manager = context.getSystemService(NotificationManager::class.java)
    val plans = remember { db.plans() }.collectAsState(null).value
    val choices = remember(day) { db.selections(day) }.collectAsState(null).value
    if (plans == null || choices == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    val subjects = plans.filter { it.kind == STUDY && !it.archived }
    val planned = choices.firstOrNull { it.kind == STUDY && it.selected }?.item
    val running by remember { db.timer() }.collectAsState(null)
    val history by remember { db.history() }.collectAsState(emptyList())
    val status by FocusRule.status.collectAsState()
    val active = running
    var lastPlan by rememberSaveable { mutableStateOf("$day/$planned") }
    var subjectId by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(day, planned) {
        if (lastPlan != "$day/$planned") {
            subjectId = 0L
            lastPlan = "$day/$planned"
        }
    }
    val subject = subjects.find { it.id == subjectId } ?: subjects.find { it.id == planned }
    var topicSubject by rememberSaveable { mutableLongStateOf(0L) }
    var draft by rememberSaveable { mutableStateOf("") }
    val topic = if (subject?.id == topicSubject) draft else ""
    var menu by remember { mutableStateOf(false) }
    var duration by rememberSaveable { mutableStateOf("30") }
    var custom by rememberSaveable { mutableStateOf(false) }
    val minutes = duration.toIntOrNull() ?: 0
    val durations = listOf(15, 25, 30, 45)
    var quiet by rememberSaveable { mutableStateOf(false) }
    var confirmQuiet by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var warning by rememberSaveable { mutableStateOf("") }
    val notificationRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) warning = "Notifications are off. Use the Focus tab to control your timer."
    }
    val accessRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        quiet = manager.isNotificationPolicyAccessGranted
        if (!quiet) warning = "Access was not granted. You can still study without calls-only mode."
    }
    if (active == null) {
        if (subjects.isEmpty()) Caption("Add a subject in Plan to start a session.")
        else Box(Modifier.fillMaxWidth()) {
            Surface(onClick = { menu = true }, modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Caption("Study subject")
                        Text(subject?.name ?: "Choose a subject")
                    }
                    Icon(Icons.Outlined.ExpandMore, null)
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                subjects.forEach { option ->
                    DropdownMenuItem(text = { Text(option.name) }, onClick = {
                        if (subject?.id != option.id) draft = ""
                        subjectId = option.id
                        menu = false
                    })
                }
            }
        }
        OutlinedTextField(value = topic, onValueChange = {
            topicSubject = subject?.id ?: 0L
            draft = it.take(120)
        }, enabled = subject != null,
            label = { Text("Topic to study") }, placeholder = { Text("Enter one topic") },
            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, singleLine = true)
    } else Panel {
        Caption(active.name)
        Heading(active.topic)
    }
    TimerFace(active, minutes)
    if (active == null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Options(durations.map { "$it min" }, durations.indexOf(minutes)) { duration = durations[it].toString() }
            }
            IconButton(onClick = { custom = true }) {
                Icon(Icons.Outlined.Edit, "Custom minutes", tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (custom) {
            var input by rememberSaveable { mutableStateOf(duration) }
            val valid = (input.toIntOrNull() ?: 0) in 1..240
            AlertDialog(onDismissRequest = { custom = false }, title = { Text("Custom duration") },
                text = {
                    OutlinedTextField(input, { input = it.filter { ch -> ch in '0'..'9' }.take(3) },
                        label = { Text("Minutes (1–240)") }, singleLine = true, isError = !valid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }, confirmButton = {
                    Button(enabled = valid, onClick = { duration = input; custom = false }) { Text("Set time") }
                }, dismissButton = { TextButton(onClick = { custom = false }) { Text("Cancel") } })
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.NotificationsOff, null)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Do Not Disturb")
                    Caption("Calls only · Silences alarms")
                }
                Switch(checked = quiet, onCheckedChange = {
                    if (it) confirmQuiet = true else quiet = false
                })
            }
        }
        Button(onClick = {
            warning = ""
            if (Build.VERSION.SDK_INT >= 33 && !manager.areNotificationsEnabled())
                notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
            context.timerCommand(Action.START, subject!!.id, topic.trim(), minutes, quiet)
        }, enabled = subject != null && topic.isNotBlank() && minutes in 1..240,
            modifier = Modifier.fillMaxWidth()) { Text("Start focus") }
    } else {
        if (active.quiet && active.paused) Caption("Calls-only mode is off during the break.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = {
                context.timerCommand(if (active.paused) Action.RESUME else Action.PAUSE, active.id)
            }, modifier = Modifier.weight(1f)) { Text(if (active.paused) "Resume" else "Pause") }
            Button(onClick = { context.timerCommand(Action.SAVE, active.id) },
                modifier = Modifier.weight(1f)) { Text("Finish & save") }
        }
        TextButton(onClick = { discard = true }) { Text("Discard session") }
    }
    if (warning.isNotBlank()) Caption(warning)
    if (status.isNotBlank()) Caption(status)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Caption("Saved study time today")
                Heading(durationText(history.filter { it.day == day }.sumOf { it.elapsed }))
            }
            TextButton(onClick = { showHistory = true }) { Text("History (${history.size})") }
        }
        history.firstOrNull()?.let { last ->
            HorizontalDivider()
            Caption("Latest · ${last.name} · ${durationText(last.elapsed)}")
            Text(last.topic)
        }
    }
    if (showHistory) AlertDialog(onDismissRequest = { showHistory = false },
        title = { Text("Study history") }, containerColor = MaterialTheme.colorScheme.surface,
        confirmButton = { TextButton(onClick = { showHistory = false }) { Text("Close") } },
        text = {
            if (history.isEmpty()) Text("Finish a session to see it here.")
            else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(history, key = { it.id }) { entry ->
                    Column {
                        Caption(LocalDate.ofEpochDay(entry.day).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)))
                        Text(entry.name, fontWeight = FontWeight.SemiBold)
                        Text(entry.topic)
                        Caption("${durationText(entry.elapsed)} studied · ${durationText(entry.target)} planned")
                        HorizontalDivider(Modifier.padding(top = 8.dp))
                    }
                }
            }
        })
    LaunchedEffect(active?.id) { if (active == null) discard = false }
    if (discard && active != null) AlertDialog(onDismissRequest = { discard = false },
        title = { Text("Discard session?") }, text = { Text("This session will not be added to history.") },
        confirmButton = { TextButton(onClick = {
            discard = false
            context.timerCommand(Action.DISCARD, active.id)
        }) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("Keep studying") } })
    if (confirmQuiet) AlertDialog(onDismissRequest = { confirmQuiet = false },
        title = { Text("Allow calls only?") },
        text = { Text("Stride will request a Do Not Disturb rule during study. It can silence alarms, messages and media. Other Android modes may still block calls. Stride releases its rule on pause or finish.") },
        confirmButton = { TextButton(onClick = {
            confirmQuiet = false
            if (manager.isNotificationPolicyAccessGranted) quiet = true
            else runCatching {
                accessRequest.launch(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }.onFailure { warning = "Open Do Not Disturb access in Android settings." }
        }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { confirmQuiet = false }) { Text("Cancel") } })
}

@Composable
private fun TimerFace(session: Session?, minutes: Int) {
    var now by remember(session) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(session) {
        if (session != null && !session.paused) while (true) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    val target = session?.target ?: minutes.coerceIn(0, 240) * 60000L
    val used = session?.spent(now) ?: 0L
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Dial(if (target == 0L) 0f else (target - used).toFloat() / target, large = true) {
            Caption(when { session == null -> "Ready"; session.paused -> "Paused"; else -> "Focusing" })
            Text(clockText(target - used + 999), fontSize = if (target >= 3600000) 32.sp else 42.sp,
                fontWeight = FontWeight.Bold)
            Caption(if (session != null) "${durationText(used)} studied" else "${target / 60000} min session")
        }
    }
}
