package com.notestudio.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

class NoteTest {
    private fun note(id: String, title: String, created: Long, updated: Long) =
        Note(id, title, "", NoteType.TEXT, false, created, updated, null, emptyList())

    @Test
    fun `every sort mode orders notes`() {
        val notes = listOf(note("a", "beta", 1, 30), note("b", "Alpha", 2, 20), note("c", "gamma", 3, 10))
        fun order(sort: NoteSort) = notes.sortedBy(sort).joinToString("") { it.id }
        assertEquals("abc", order(NoteSort.MODIFIED))
        assertEquals("cba", order(NoteSort.CREATED))
        assertEquals("bac", order(NoteSort.TITLE))
        assertEquals("abc", order(NoteSort.OLDEST))
    }

    @Test
    fun `time label names today and yesterday`() {
        fun millis(day: Int, hour: Int, year: Int = 2026) =
            LocalDateTime.of(year, 12, day, hour, 15).toInstant(ZoneOffset.UTC).toEpochMilli()
        fun label(time: Long) = timeLabel(time, millis(13, 23), ZoneOffset.UTC, Locale.US)
        assertEquals("Today, 9:15 AM", label(millis(13, 9)))
        assertEquals("Yesterday, 6:15 PM", label(millis(12, 18)))
        assertEquals("1 Dec, 8:15 AM", label(millis(1, 8)))
        assertEquals("1 Dec 2025, 8:15 AM", label(millis(1, 8, 2025)))
    }

    @Test
    fun `untitled note is named after its first line`() {
        val note = note("a", "", 0, 0)
        assertEquals("Milk", note.copy(content = "\nMilk\nBread").displayTitle)
        assertEquals("Untitled", note.displayTitle)
    }
}
