package com.notestudio.app.ui.folders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notestudio.app.domain.Folder
import com.notestudio.app.domain.Note
import com.notestudio.app.ui.components.EmptyState
import com.notestudio.app.ui.components.FolderPicker
import com.notestudio.app.ui.components.card
import com.notestudio.app.ui.theme.LocalAppColors
import com.notestudio.app.ui.theme.LocalDarkTheme
import com.notestudio.app.ui.theme.NoteColor
import com.notestudio.app.ui.theme.mdp
import java.util.UUID

private val ICONS = listOf("📁", "💼", "🏠", "✈️", "💡", "❤️", "📚", "🛒")

@Composable
fun FoldersScreen(
    insets: PaddingValues,
    folders: List<Folder>,
    notes: List<Note>,
    onOpen: (Folder) -> Unit,
    onSave: (Folder) -> Unit,
    onDelete: (id: String, moveTo: String?) -> Unit,
    onPrivacy: (Folder) -> Unit,
) {
    // Ids, so dialogs survive rotation. "" edits a new folder.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val colors = LocalAppColors.current
    val dark = LocalDarkTheme.current

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = insets.calculateBottomPadding())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Folders", Modifier.weight(1f), color = colors.heading, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { editing = "" }) { Text("+ New folder") }
        }
        if (folders.isEmpty()) {
            EmptyState("No folders yet", "Create a folder") { editing = "" }
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(folders, key = { it.id }) { folder ->
                    var menu by rememberSaveable { mutableStateOf(false) }
                    val count = notes.count { it.folderId == folder.id }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .card(32, NoteColor.of(folder.colorKey).color(dark), colors.cardBorder)
                            .clickable { onOpen(folder) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(folder.icon, fontSize = 24.sp)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text((if (folder.isLocked) "🔒 " else "") + folder.name, color = colors.heading, fontWeight = FontWeight.Bold)
                            Text(if (count == 1) "1 note" else "$count notes", color = colors.muted, fontSize = 13.sp)
                        }
                        Box {
                            TextButton(
                                onClick = { menu = true },
                                modifier = Modifier.semantics { contentDescription = "Folder options" },
                            ) { Text("⋮") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Edit") },
                                    onClick = {
                                        menu = false
                                        editing = folder.id
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (folder.isLocked) "Make public" else "Make private") },
                                    onClick = {
                                        menu = false
                                        onPrivacy(folder)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    onClick = {
                                        menu = false
                                        deleting = folder.id
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { id ->
        FolderDialog(folders.firstOrNull { it.id == id }, onSave, onDismiss = { editing = null })
    }
    folders.firstOrNull { it.id == deleting }?.let { folder ->
        FolderPicker(
            folders = folders.filter { it.id != folder.id },
            current = "",
            onPick = { onDelete(folder.id, it) },
            onDismiss = { deleting = null },
            title = "Delete \"${folder.name}\"? Tap where its notes go.",
            hintWhenEmpty = false,
        )
    }
}

@Composable
private fun FolderDialog(folder: Folder?, onSave: (Folder) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(folder?.name.orEmpty()) }
    var colorKey by rememberSaveable { mutableStateOf(folder?.colorKey ?: NoteColor.DEFAULT.key) }
    var icon by rememberSaveable { mutableStateOf(folder?.icon ?: ICONS.first()) }
    val dark = LocalDarkTheme.current
    val colors = LocalAppColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (folder == null) "New folder" else "Edit folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(name, { name = it }, placeholder = { Text("Name") }, singleLine = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ICONS.forEach {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (it == icon) colors.navSelected else Color.Transparent)
                                .selectable(it == icon) { icon = it },
                            contentAlignment = Alignment.Center,
                        ) { Text(it) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    NoteColor.entries.forEach {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(it.color(dark))
                                .border(
                                    if (it.key == colorKey) 3.dp else 1.dp,
                                    if (it.key == colorKey) colors.accent else colors.muted,
                                    CircleShape,
                                )
                                .selectable(it.key == colorKey) { colorKey = it.key }
                                .semantics { contentDescription = it.label },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(Folder(folder?.id ?: UUID.randomUUID().toString(), name, colorKey, icon))
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
