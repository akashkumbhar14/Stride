package dev.stride.routine

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private const val LIMIT = 32 * 1024 * 1024

@Composable
fun BackupDialog(close: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as Stride
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            message = try {
                withContext(Dispatchers.IO) {
                    val json = Backup(app.store).export()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("Cannot open destination")
                }
                "Backup saved."
            } catch (e: Exception) { "Backup failed: ${e.message}" }
            busy = false
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                pending = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= LIMIT) { "Backup too large" }
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    } ?: error("Cannot open file")
                    bytes.toString(Charsets.UTF_8)
                }
                message = ""
            } catch (e: Exception) { message = "Cannot read backup: ${e.message}" }
            busy = false
        }
    }
    if (pending != null) {
        AlertDialog(onDismissRequest = { if (!busy) pending = null },
            title = { Text("Replace local data?") },
            text = { Text("Restoring replaces your routines, plans, history and study sessions. Export a backup of current data first if you need it.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val json = pending ?: return@TextButton
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                val old = app.db.reminders(LocalDate.now().toEpochDay())
                                Backup(app.store).restore(json)
                                old.forEach { app.cancelReminder(it.id) }
                            }
                            app.db.reminders(LocalDate.now().toEpochDay()).forEach { app.schedule(it) }
                            message = "Backup restored."
                            (context as? android.app.Activity)?.recreate()
                        } catch (e: Exception) { message = "Restore failed: ${e.message}" }
                        finally { pending = null; busy = false }
                    }
                }) { Text("Replace and restore") }
            }, dismissButton = { TextButton(enabled = !busy, onClick = { pending = null }) { Text("Cancel") } })
    } else AlertDialog(onDismissRequest = { if (!busy) close() },
        title = { Text("Backup and restore") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Save your routines, plans and history to a file. Active focus sessions and theme settings are excluded.")
                Text("Backup files contain your study topics and routine history. Store them privately.")
                if (message.isNotEmpty()) Text(message)
                TextButton(enabled = !busy, onClick = { create.launch("Stride-${LocalDate.now()}.json") }) { Text("Export backup") }
                TextButton(enabled = !busy, onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Import backup") }
            }
        }, confirmButton = { TextButton(enabled = !busy, onClick = close) { Text("Close") } })
}
