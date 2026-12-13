package com.notestudio.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class OrganizeTest {
    private fun note(id: String, title: String, content: String = "", tags: List<String> = emptyList(), folder: String? = null) =
        Note(id, title, content, NoteType.TEXT, false, 0, 0, null, tags, folderId = folder)

    @Test
    fun `search covers title, text, tags and folder name`() {
        val folders = listOf(Folder("f", "Home stuff", "default", "📁"))
        val notes = listOf(
            note("a", "Shopping", "Milk, Bread"),
            note("b", "Trip", tags = listOf("Travel")),
            note("c", "Chores", folder = "f"),
        )
        fun ids(query: String) = search(notes, folders, query).joinToString("") { it.id }
        assertEquals("a", ids("bread"))
        assertEquals("b", ids("trav"))
        assertEquals("c", ids("home"))
        assertEquals("a", ids(" shop  milk "))
        assertEquals("", ids("shop travel"))
        assertEquals("abc", ids("  "))
    }

    @Test
    fun `month grid pads to whole weeks`() {
        // December 2026 starts on a Tuesday.
        val monday = monthGrid(YearMonth.of(2026, 12), 1)
        assertEquals(35, monday.size)
        assertEquals(listOf(null, LocalDate.of(2026, 12, 1)), monday.take(2))
        val sunday = monthGrid(YearMonth.of(2026, 12), 7)
        assertEquals(LocalDate.of(2026, 12, 1), sunday[2])
    }
}
