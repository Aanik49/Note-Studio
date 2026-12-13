package com.notestudio.app.ui.editor

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notestudio.app.NoteStudioApp
import com.notestudio.app.R
import com.notestudio.app.reminders.Reminders
import com.notestudio.app.ui.components.FolderPicker
import com.notestudio.app.ui.components.ReminderDialog
import com.notestudio.app.ui.components.RoundButton
import com.notestudio.app.ui.components.TagsDialog
import com.notestudio.app.ui.theme.LocalAppColors
import com.notestudio.app.ui.theme.NoteColor

@Composable
fun EditorTopBar(viewModel: NoteViewModel, onShare: () -> Unit, onClose: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RoundButton("Back", onClose) { Text("←", color = colors.accent, fontSize = 20.sp) }
        Spacer(Modifier.weight(1f))
        RoundButton(if (viewModel.isPinned) "Unpin" else "Pin", { viewModel.togglePin() }) {
            Icon(
                painterResource(R.drawable.ic_pin), null, Modifier.size(20.dp),
                tint = if (viewModel.isPinned) colors.accent else colors.muted,
            )
        }
        // Autosave covers this; the button is the manual "save and close".
        Button(
            onClick = {
                viewModel.flush()
                onClose()
            },
            colors = ButtonDefaults.buttonColors(containerColor = colors.fab, contentColor = Color.White),
        ) { Text("Save") }
        NoteMenu(viewModel, onShare, onClose, button = { open ->
            RoundButton("More", open) { Text("⋮", color = colors.accent, fontSize = 20.sp) }
        })
    }
}

/**
 * The note's actions behind [button]. [extra] adds a screen's own entries and gets the function that
 * closes the menu.
 */
@Composable
fun NoteMenu(
    viewModel: NoteViewModel,
    onShare: () -> Unit,
    onClose: () -> Unit,
    button: @Composable (open: () -> Unit) -> Unit,
    extra: @Composable (dismiss: () -> Unit) -> Unit = {},
) {
    var menu by rememberSaveable { mutableStateOf(false) }
    var colors by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val note by viewModel.saved.collectAsStateWithLifecycle(initialValue = null)
    val folders by viewModel.folders.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by viewModel.tags.collectAsStateWithLifecycle(initialValue = emptyList())
    fun say(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    fun organize(which: String) = viewModel.organize(
        onBlank = { say("Write something first") },
        open = { dialog = which },
    )
    val appLock = (context.applicationContext as NoteStudioApp).appLock
    fun toggleLock() {
        when {
            appLock.settings.value?.hasPin != true -> say("Set a PIN in Settings first")
            viewModel.isLocked && folders.any { it.id == note?.folderId && it.isLocked } ->
                say("Move it out of the private folder first")
            else -> viewModel.organize(
                onBlank = { say("Write something first") },
                open = { viewModel.setLocked(!viewModel.isLocked) },
            )
        }
    }

    Box {
        button { menu = true }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            @Composable
            fun item(label: String, action: () -> Unit) = DropdownMenuItem(
                text = { Text(label) },
                onClick = {
                    menu = false
                    action()
                },
            )
            extra { menu = false }
            item(if (viewModel.isPinned) "Unpin" else "Pin") { viewModel.togglePin() }
            item(if (viewModel.isFavorite) "Remove favorite" else "Favorite") { viewModel.toggleFavorite() }
            item("Color") { colors = true }
            item("Add photos") { viewModel.tool = Tool.PHOTO }
            item("Record voice") { viewModel.tool = Tool.VOICE }
            item("Add drawing") { viewModel.tool = Tool.DRAW }
            item("Move to folder") { organize("folder") }
            item("Tags") { organize("tags") }
            item("Reminder") { organize("reminder") }
            item(if (viewModel.isLocked) "Unlock note" else "Lock note", ::toggleLock)
            item("Duplicate") {
                viewModel.duplicate()
                onClose()
            }
            item("Share", onShare)
            item("Save and close") {
                viewModel.flush()
                onClose()
            }
            item("Delete") {
                viewModel.delete()
                onClose()
            }
        }
        DropdownMenu(expanded = colors, onDismissRequest = { colors = false }) {
            NoteColor.entries.forEach {
                DropdownMenuItem(
                    text = { Text(if (it.key == viewModel.colorKey) "✓ ${it.label}" else it.label) },
                    onClick = {
                        colors = false
                        viewModel.recolor(it.key)
                    },
                )
            }
        }
    }

    val close = { dialog = "" }
    when (dialog) {
        "folder" -> FolderPicker(folders, note?.folderId, onPick = { viewModel.moveToFolder(it) }, onDismiss = close)
        "tags" -> TagsDialog(
            all = tags,
            selected = note?.tags.orEmpty(),
            onAdd = { viewModel.addTag(it) },
            onRemove = { viewModel.removeTag(it.id) },
            onDelete = { viewModel.deleteTag(it.id) },
            onDismiss = close,
        )
        "reminder" -> ReminderDialog(
            current = note?.reminderAt,
            onSet = { at ->
                viewModel.setReminder(at)
                if (at == null) Reminders.cancel(context.applicationContext, viewModel.id)
                else Reminders.schedule(context.applicationContext, viewModel.id, at)
            },
            onDismiss = close,
        )
    }
}

/** Fields that look like text on the page. */
@Composable
fun plainFieldColors(): TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
)
