package com.notestudio.app.domain

/** A style over [start, end) of a note's plain text. [value] is the color (ARGB) or size (percent). */
data class TextSpan(val style: Style, val start: Int, val end: Int, val value: Int = 0) {
    enum class Style(val code: Char) {
        BOLD('b'), ITALIC('i'), UNDERLINE('u'), STRIKE('s'), COLOR('c'), SIZE('z')
    }
}

/** Stored as "b,0,4,0;c,2,6,-65536". Entries that cannot be read are dropped, never the note text. */
fun encodeSpans(spans: List<TextSpan>): String =
    spans.joinToString(";") { "${it.style.code},${it.start},${it.end},${it.value}" }

fun decodeSpans(encoded: String): List<TextSpan> = encoded.split(';').mapNotNull { entry ->
    val parts = entry.split(',')
    if (parts.size != 4) return@mapNotNull null
    val style = TextSpan.Style.entries.firstOrNull { it.code.toString() == parts[0] } ?: return@mapNotNull null
    val start = parts[1].toIntOrNull() ?: return@mapNotNull null
    val end = parts[2].toIntOrNull() ?: return@mapNotNull null
    val value = parts[3].toIntOrNull() ?: return@mapNotNull null
    if (start in 0 until end) TextSpan(style, start, end, value) else null
}

/**
 * Applies [style] to [start, end). If the whole range already has it with the same [value] it is removed.
 * A color or size of 0 means "back to normal".
 */
fun toggleSpan(spans: List<TextSpan>, style: TextSpan.Style, start: Int, end: Int, value: Int = 0): List<TextSpan> {
    if (start >= end) return spans
    val (same, others) = spans.partition { it.style == style }
    var reached = start
    same.filter { it.value == value }.sortedBy { it.start }.forEach { if (it.start <= reached) reached = maxOf(reached, it.end) }
    val covered = reached >= end

    // Cut the range out of every span of this style, then add it back if it is being switched on.
    val cut = same.flatMap {
        listOf(it.copy(end = minOf(it.end, start)), it.copy(start = maxOf(it.start, end))).filter { s -> s.start < s.end }
    }
    val resets = value == 0 && (style == TextSpan.Style.COLOR || style == TextSpan.Style.SIZE)
    val added = if (covered || resets) emptyList() else listOf(TextSpan(style, start, end, value))
    return others + cut + added
}

/** Replace [length] characters at [start] with [text]. */
data class TextEdit(val start: Int, val length: Int, val text: String)

private const val BULLET = "• "
private val NUMBER = Regex("""^(\d{1,4})\. """)

private fun prefixOf(line: String): String =
    if (line.startsWith(BULLET)) BULLET else NUMBER.find(line)?.value.orEmpty()

/**
 * Turns the lines touched by the selection into a bullet or numbered list, or back to plain lines.
 * Edits come last line first, so applying them in order keeps the earlier positions valid.
 */
fun toggleList(text: String, selectionStart: Int, selectionEnd: Int, numbered: Boolean): List<TextEdit> {
    var lineStart = text.lastIndexOf('\n', selectionStart - 1).let { if (selectionStart == 0) 0 else it + 1 }
    val lines = mutableListOf<Pair<Int, String>>()
    while (true) {
        val end = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        lines += lineStart to prefixOf(text.substring(lineStart, end))
        if (end >= selectionEnd || end == text.length) break
        lineStart = end + 1
    }
    fun matches(prefix: String) = if (numbered) NUMBER.matches(prefix) else prefix == BULLET
    val remove = lines.all { matches(it.second) }
    return lines.mapIndexed { index, (start, old) ->
        val new = when {
            remove -> ""
            numbered -> "${index + 1}. "
            else -> BULLET
        }
        TextEdit(start, old.length, new)
    }.reversed()
}

/**
 * What to do after Enter was typed at [newline]: continue the list, or end it when the item was empty.
 */
// shortcut: later items are not renumbered after inserting in the middle of a numbered list.
fun continueList(text: String, newline: Int): TextEdit? {
    val lineStart = if (newline == 0) 0 else text.lastIndexOf('\n', newline - 1) + 1
    val line = text.substring(lineStart, newline)
    val prefix = prefixOf(line)
    if (prefix.isEmpty()) return null
    if (line == prefix) return TextEdit(lineStart, prefix.length + 1, "")
    val next = NUMBER.find(line)?.let { "${it.groupValues[1].toInt() + 1}. " } ?: BULLET
    return TextEdit(newline + 1, 0, next)
}
