package com.notestudio.app.domain

import com.notestudio.app.domain.TextSpan.Style.BOLD
import com.notestudio.app.domain.TextSpan.Style.COLOR
import org.junit.Assert.assertEquals
import org.junit.Test

class EditingTest {
    private fun apply(text: String, edits: List<TextEdit>) =
        edits.fold(text) { result, it -> result.replaceRange(it.start, it.start + it.length, it.text) }

    @Test
    fun `spans survive storage and bad entries are dropped`() {
        val spans = listOf(TextSpan(BOLD, 0, 4), TextSpan(COLOR, 2, 6, -65536))
        assertEquals(spans, decodeSpans(encodeSpans(spans)))
        assertEquals(emptyList<TextSpan>(), decodeSpans("x,0,1,0;b,3,1,0;b,a,2,0;junk;"))
    }

    @Test
    fun `toggle adds, removes and splits`() {
        val bold = toggleSpan(emptyList(), BOLD, 0, 10)
        assertEquals(listOf(TextSpan(BOLD, 0, 10)), bold)
        assertEquals(listOf(TextSpan(BOLD, 0, 3), TextSpan(BOLD, 6, 10)), toggleSpan(bold, BOLD, 3, 6))
        // A partly bold range becomes fully bold.
        assertEquals(listOf(TextSpan(BOLD, 0, 2), TextSpan(BOLD, 2, 8)), toggleSpan(listOf(TextSpan(BOLD, 0, 5)), BOLD, 2, 8))
    }

    @Test
    fun `another color replaces and zero resets`() {
        val red = listOf(TextSpan(COLOR, 0, 4, 1))
        assertEquals(listOf(TextSpan(COLOR, 0, 4, 2)), toggleSpan(red, COLOR, 0, 4, 2))
        assertEquals(emptyList<TextSpan>(), toggleSpan(red, COLOR, 0, 4, 0))
    }

    @Test
    fun `lists toggle on every selected line`() {
        val text = "milk\neggs\ntea"
        val bullets = apply(text, toggleList(text, 0, 7, numbered = false))
        assertEquals("• milk\n• eggs\ntea", bullets)
        assertEquals("1. milk\n2. eggs\ntea", apply(bullets, toggleList(bullets, 0, 9, numbered = true)))
        assertEquals(text, apply(bullets, toggleList(bullets, 0, 9, numbered = false)))
        assertEquals("• ", apply("", toggleList("", 0, 0, numbered = false)))
    }

    @Test
    fun `enter continues a list and ends it on an empty item`() {
        assertEquals("2. a\n3. ", apply("2. a\n", listOfNotNull(continueList("2. a\n", 4))))
        assertEquals("• a\n", apply("• a\n• \n", listOfNotNull(continueList("• a\n• \n", 6))))
        assertEquals(null, continueList("plain\n", 5))
        assertEquals(null, continueList("\n", 0))
    }

    private fun item(id: String, checkedAt: Long? = null, section: Boolean = false) =
        ChecklistItem(id, id, section, checkedAt != null, checkedAt)

    private fun ids(items: List<ChecklistItem>) = items.joinToString("") { it.id }

    @Test
    fun `sort modes keep sections and unchecking restores the place`() {
        val items = listOf(item("a", 1), item("b"), item("c", 2), item("S", section = true), item("d", 3), item("e"))
        assertEquals("abcSde", ids(arrange(items, ChecklistSort.MANUAL)))
        assertEquals("bcaSed", ids(arrange(items, ChecklistSort.COMPLETED_BOTTOM)))
        assertEquals("bacSed", ids(arrange(items, ChecklistSort.UNCHECKED_TOP)))
        val unchecked = items.map { if (it.id == "a") it.copy(isChecked = false, checkedAt = null) else it }
        assertEquals("abcSed", ids(arrange(unchecked, ChecklistSort.UNCHECKED_TOP)))
    }

    @Test
    fun `move and progress`() {
        val items = listOf(item("a", 1), item("b"), item("c"), item("S", section = true))
        assertEquals("bcaS", ids(items.move("a", "c")))
        assertEquals("cabS", ids(items.move("c", "a")))
        assertEquals(1 to 3, progress(items))
    }
}
