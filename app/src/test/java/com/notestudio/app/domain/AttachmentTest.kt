package com.notestudio.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AttachmentTest {
    private val a = Stroke(-16777216, 0.01f, listOf(Point(0f, 0f), Point(0.5f, 1.25f)))
    private val b = Stroke(-1, 0.05f, listOf(Point(0.1f, 0.2f)))

    @Test
    fun `undo and redo cover strokes and clear`() {
        val drawn = DrawingHistory().add(a).add(b)
        assertEquals(listOf(a), drawn.undo().strokes)
        assertEquals(listOf(a, b), drawn.undo().redo().strokes)
        assertEquals(listOf(a, b), drawn.clear().undo().strokes)
        // A new stroke drops what could have been redone.
        assertFalse(drawn.undo().add(a).canRedo)
    }

    @Test
    fun `strokes survive encoding and a damaged line is skipped`() {
        assertEquals(listOf(a, b), decodeStrokes(encodeStrokes(listOf(a, b))))
        assertEquals(listOf(b), decodeStrokes("junk\n" + encodeStrokes(listOf(b))))
        assertEquals(emptyList<Stroke>(), decodeStrokes(""))
    }

    @Test
    fun `summary counts by kind`() {
        fun item(kind: AttachmentKind) = Attachment("", kind, "", "")
        assertEquals("", attachmentSummary(emptyList()))
        assertEquals("📷 2  🎙 1", attachmentSummary(listOf(item(AttachmentKind.AUDIO), item(AttachmentKind.IMAGE), item(AttachmentKind.IMAGE))))
        assertEquals("1:05", durationLabel(65_400))
    }
}
