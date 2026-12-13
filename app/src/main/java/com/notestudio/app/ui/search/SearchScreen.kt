package com.notestudio.app.ui.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.notestudio.app.domain.Folder
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.NoteType
import com.notestudio.app.domain.Tag
import com.notestudio.app.domain.search
import com.notestudio.app.ui.components.EmptyState
import com.notestudio.app.ui.components.NoteActions
import com.notestudio.app.ui.components.NoteCard

/** Text search plus one optional filter: a type, a folder or a tag. */
@Composable
fun SearchScreen(notes: List<Note>, folders: List<Folder>, tags: List<Tag>, actions: NoteActions, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val chips: List<Triple<String, String, (Note) -> Boolean>> =
        listOf<Triple<String, String, (Note) -> Boolean>>(
            Triple("text", "Text notes", { it.type == NoteType.TEXT }),
            Triple("list", "Checklists", { it.type == NoteType.CHECKLIST }),
        ) +
            folders.map { folder ->
                Triple("f:${folder.id}", "${folder.icon} ${folder.name}", { note: Note -> note.folderId == folder.id })
            } +
            tags.map { tag -> Triple("t:${tag.id}", "#${tag.name}", { note: Note -> tag.name in note.tags }) }
    // A filter whose folder or tag is gone falls back to "everything".
    val keep = chips.firstOrNull { it.first == filter }?.third
    val results = search(if (keep == null) notes else notes.filter(keep), folders, query)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("←") }
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).focusRequester(focus),
                placeholder = { Text("Search your notes...") },
                singleLine = true,
            )
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chips.forEach { (key, label, _) ->
                FilterChip(selected = key == filter, onClick = { filter = if (key == filter) "" else key }, label = { Text(label) })
            }
        }
        if (results.isEmpty()) {
            EmptyState("No matching notes")
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(results, key = { it.id }) { NoteCard(it, actions) }
            }
        }
    }
}
