package com.notestudio.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetTest {
    private val note = Note("a", "Diary", "words", NoteType.TEXT, false, 0, 0, null, emptyList())

    @Test
    fun nothingPrivateReachesTheHomeScreen() {
        assertEquals(WidgetState.Show(note), widgetState("a", listOf(note), false))
        assertEquals(WidgetState.AppLocked, widgetState("a", listOf(note), true))
        assertEquals(WidgetState.Private, widgetState("a", listOf(note.copy(isLocked = true)), false))
        // Not yet known whether the app is locked.
        assertEquals(WidgetState.Loading, widgetState("a", listOf(note), null))
    }

    @Test
    fun aMissingOrUnchosenNoteSaysSo() {
        assertEquals(WidgetState.NotChosen, widgetState(null, listOf(note), false))
        assertEquals(WidgetState.Gone, widgetState("b", listOf(note), false))
    }
}
