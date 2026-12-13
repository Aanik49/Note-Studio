package com.notestudio.app.ui.components

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.notestudio.app.domain.Folder
import com.notestudio.app.domain.Tag
import com.notestudio.app.reminders.Reminders
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Picks a folder; [onPick] gets null for "No folder". */
@Composable
fun FolderPicker(
    folders: List<Folder>,
    current: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Move to folder",
    hintWhenEmpty: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                (listOf(null) + folders).forEach { folder ->
                    val name = folder?.let { "${it.icon}  ${it.name}" } ?: "No folder"
                    Text(
                        if (folder?.id == current) "✓ $name" else name,
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPick(folder?.id)
                                onDismiss()
                            }
                            .padding(vertical = 12.dp),
                    )
                }
                if (folders.isEmpty() && hintWhenEmpty) Text("Create folders on the Folders tab.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Tick tags on and off, make new ones, or delete a tag everywhere. */
@Composable
fun TagsDialog(
    all: List<Tag>,
    selected: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (Tag) -> Unit,
    onDelete: (Tag) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tags") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                all.forEach { tag ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(tag.name in selected, onCheckedChange = { if (it) onAdd(tag.name) else onRemove(tag) })
                        Text(tag.name, Modifier.weight(1f))
                        TextButton(onClick = { onDelete(tag) }) { Text("Delete") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextField(name, { name = it }, Modifier.weight(1f), placeholder = { Text("New tag") }, singleLine = true)
                    TextButton(
                        enabled = name.isNotBlank(),
                        onClick = {
                            onAdd(name)
                            name = ""
                        },
                    ) { Text("Add") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** Date, then time. [onSet] gets null to remove the reminder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDialog(current: Long?, onSet: (Long?) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val start = remember {
        current?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() }
            ?: LocalDate.now().plusDays(1).atTime(LocalTime.of(9, 0))
    }
    // The date picker works in UTC midnights.
    var day by rememberSaveable { mutableLongStateOf(-1) }
    // Asked here, when a reminder is wanted, not at startup.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(context, "Notifications are off, so reminders will stay silent", Toast.LENGTH_LONG).show()
    }

    if (day < 0) {
        val date = rememberDatePickerState(start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { day = date.selectedDateMillis ?: return@TextButton }) { Text("Next") }
            },
            dismissButton = {
                if (current != null) {
                    TextButton(
                        onClick = {
                            onSet(null)
                            onDismiss()
                        },
                    ) { Text("Remove reminder") }
                }
            },
        ) { DatePicker(date) }
    } else {
        val time = rememberTimePickerState(start.hour, start.minute, DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Remind me at") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TimePicker(time)
                    if (!Reminders.canBeExact(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Text("Android may deliver this late.")
                        TextButton(
                            onClick = {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:${context.packageName}"),
                                    ),
                                )
                            },
                        ) { Text("Allow exact reminders") }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val at = Instant.ofEpochMilli(day).atZone(ZoneOffset.UTC).toLocalDate()
                            .atTime(time.hour, time.minute).atZone(zone).toInstant().toEpochMilli()
                        if (at <= System.currentTimeMillis()) {
                            Toast.makeText(context, "Choose a time in the future", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onSet(at)
                        onDismiss()
                    },
                ) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }
}
