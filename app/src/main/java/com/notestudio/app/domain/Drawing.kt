package com.notestudio.app.domain

/** Paper is 3:4. Points and width are fractions of the paper width, so any screen draws the same picture. */
const val PAPER_HEIGHT = 4f / 3f

data class Point(val x: Float, val y: Float)

/** The eraser is a stroke in the paper's color. */
data class Stroke(val color: Int, val width: Float, val points: List<Point>)

/** Every change, Clear included, can be undone. */
data class DrawingHistory(
    val strokes: List<Stroke> = emptyList(),
    private val past: List<List<Stroke>> = emptyList(),
    private val future: List<List<Stroke>> = emptyList(),
) {
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun add(stroke: Stroke) = change(strokes + stroke)

    fun clear() = if (strokes.isEmpty()) this else change(emptyList())

    fun undo() = if (!canUndo) this else DrawingHistory(past.last(), past.dropLast(1), future + listOf(strokes))

    fun redo() = if (!canRedo) this else DrawingHistory(future.last(), past + listOf(strokes), future.dropLast(1))

    private fun change(next: List<Stroke>) = DrawingHistory(next, past + listOf(strokes))
}

/** One stroke per line: `color;width;x,y x,y`. */
fun encodeStrokes(strokes: List<Stroke>): String =
    strokes.joinToString("\n") { stroke ->
        "${stroke.color};${stroke.width};" + stroke.points.joinToString(" ") { "${it.x},${it.y}" }
    }

/** A damaged line is skipped rather than losing the whole drawing. */
fun decodeStrokes(text: String): List<Stroke> = text.lineSequence().mapNotNull { line ->
    runCatching {
        val (color, width, points) = line.split(';')
        Stroke(
            color.toInt(),
            width.toFloat(),
            points.split(' ').map { pair ->
                val (x, y) = pair.split(',')
                Point(x.toFloat(), y.toFloat())
            },
        )
    }.getOrNull()
}.toList()
