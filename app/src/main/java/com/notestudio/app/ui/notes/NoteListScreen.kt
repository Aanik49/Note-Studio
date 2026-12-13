package com.notestudio.app.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notestudio.app.NoteStudioApp
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.NoteSort
import com.notestudio.app.domain.NoteType
import com.notestudio.app.domain.sortedBy
import com.notestudio.app.ui.components.EmptyState
import com.notestudio.app.ui.components.GridCard
import com.notestudio.app.ui.components.NoteActions
import com.notestudio.app.ui.components.NoteCard
import com.notestudio.app.ui.components.pageBackground
import com.notestudio.app.ui.theme.LocalAppColors
import com.notestudio.app.ui.theme.LocalAppearance
import kotlinx.coroutines.launch

private val TYPES = listOf(null to "All", NoteType.TEXT to "Notes", NoteType.CHECKLIST to "Checklists")

@Composable
fun NoteListScreen(title: String, notes: List<Note>, actions: NoteActions, onBack: () -> Unit, onTrash: (() -> Unit)? = null) {
    var sort by rememberSaveable { mutableStateOf(NoteSort.MODIFIED) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    // Null shows both kinds.
    var type by rememberSaveable { mutableStateOf<NoteType?>(null) }
    val grid = LocalAppearance.current.grid
    val app = LocalContext.current.applicationContext as NoteStudioApp
    Column(Modifier.fillMaxSize().pageBackground().statusBarsPadding().navigationBarsPadding()) {
        TopBar(title, onBack) {
            Box {
                TextButton(onClick = { choosing = true }) { Text("Sort") }
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    NoteSort.entries.forEach {
                        DropdownMenuItem(
                            text = { Text(if (it == sort) "✓ ${it.label}" else it.label) },
                            onClick = {
                                sort = it
                                choosing = false
                            },
                        )
                    }
                }
            }
            TextButton(
                onClick = { app.scope.launch { app.appearance.change { it.copy(grid = !grid) } } },
                modifier = Modifier.semantics { contentDescription = if (grid) "Show as list" else "Show as grid" },
            ) { Text(if (grid) "☰" else "▦") }
            if (onTrash != null) TextButton(onClick = onTrash) { Text("Trash") }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TYPES.forEach { (value, label) ->
                FilterChip(selected = type == value, onClick = { type = value }, label = { Text(label) })
            }
        }
        val shown = notes.filter { type == null || it.type == type }.sortedBy(sort)
        when {
            shown.isEmpty() -> EmptyState(if (type == NoteType.CHECKLIST) "No checklists here" else "No notes here")
            grid -> NoteGrid(shown, actions)
            else -> NoteList(shown) { NoteCard(it, actions) }
        }
    }
}

@Composable
fun TrashScreen(
    notes: List<Note>,
    retentionDays: Int,
    onRestore: (Note) -> Unit,
    onPurge: (Note) -> Unit,
    onEmpty: () -> Unit,
    onBack: () -> Unit,
) {
    var purging by rememberSaveable { mutableStateOf<String?>(null) }
    var emptying by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().pageBackground().statusBarsPadding().navigationBarsPadding()) {
        TopBar("Recently deleted", onBack) {
            if (notes.isNotEmpty()) TextButton(onClick = { emptying = true }) { Text("Empty") }
        }
        Text(
            "Notes are removed for good after $retentionDays days.",
            Modifier.padding(horizontal = 16.dp),
            color = LocalAppColors.current.muted,
        )
        // A deleted note cannot be opened; restore it first.
        val inert = NoteActions(open = {}, togglePin = {}, share = {}, delete = {})
        if (notes.isEmpty()) {
            EmptyState("Trash is empty")
        } else {
            NoteList(notes) { note ->
                NoteCard(
                    note, inert,
                    menu = listOf("Restore" to { onRestore(note) }, "Delete forever" to { purging = note.id }),
                )
            }
        }
    }
    notes.firstOrNull { it.id == purging }?.let { note ->
        Confirm("Delete \"${note.displayTitle}\" forever?", onDismiss = { purging = null }) { onPurge(note) }
    }
    if (emptying) {
        Confirm("Delete all ${notes.size} notes in the trash forever?", onDismiss = { emptying = false }, onEmpty)
    }
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("←") }
        // The title gives way first, so a long one cannot push the buttons off the screen.
        Text(
            title, Modifier.weight(1f), color = LocalAppColors.current.heading, fontSize = 20.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
private fun NoteList(notes: List<Note>, card: @Composable (Note) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(notes, key = { it.id }) { card(it) }
    }
}

@Composable
private fun NoteGrid(notes: List<Note>, actions: NoteActions) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        gridItems(notes, key = { it.id }) { GridCard(it, actions) }
    }
}

@Composable
private fun Confirm(question: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(question) },
        text = { Text("This cannot be undone.") },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
            ) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
