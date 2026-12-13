package com.notestudio.app.domain

import java.time.LocalDate
import java.time.YearMonth

data class Folder(
    val id: String,
    val name: String,
    val colorKey: String,
    val icon: String,
    val isLocked: Boolean = false,
)

data class Tag(val id: String, val name: String)

/**
 * Every word must be found in the title, text, checklist items, a tag or the folder name. Private
 * notes are never found by words.
 */
// shortcut: filters the loaded notes in memory; move to SQL full-text search if libraries grow large.
fun search(notes: List<Note>, folders: List<Folder>, query: String): List<Note> {
    val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return notes
    val names = folders.associate { it.id to it.name }
    return notes.filter { !it.isLocked }.filter { note ->
        val fields = listOf(note.title, note.content, names[note.folderId].orEmpty()) + note.tags
        words.all { word -> fields.any { it.contains(word, ignoreCase = true) } }
    }
}

/** The month as whole weeks, starting on [firstDayOfWeek] (1 = Monday). Null cells are blank. */
fun monthGrid(month: YearMonth, firstDayOfWeek: Int): List<LocalDate?> {
    val lead = (month.atDay(1).dayOfWeek.value - firstDayOfWeek + 7) % 7
    val days = List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map(month::atDay)
    return days + List((7 - days.size % 7) % 7) { null }
}
