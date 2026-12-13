package com.notestudio.app.ui.attach

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.notestudio.app.domain.PAPER_HEIGHT
import com.notestudio.app.domain.Point
import com.notestudio.app.domain.Stroke
import com.notestudio.app.media.renderStrokes
import com.notestudio.app.ui.editor.NoteViewModel

private val PEN_COLORS = listOf(
    "Black" to Color(0xFF1B1830),
    "Purple" to Color(0xFF6A3BE1),
    "Red" to Color(0xFFE53950),
    "Green" to Color(0xFF12995F),
    "Blue" to Color(0xFF2176D9),
    "Orange" to Color(0xFFE06C00),
)

/** Stroke width as a fraction of the paper width. */
private val PEN_SIZES = listOf("Fine" to 0.005f, "Medium" to 0.012f, "Thick" to 0.03f, "Huge" to 0.07f)

/** Full screen paper, shown while the note has a drawing in progress. */
@Composable
fun DrawingDialog(viewModel: NoteViewModel) {
    val draft = viewModel.draft ?: return
    var discarding by rememberSaveable { mutableStateOf(false) }
    var color by rememberSaveable { mutableStateOf(0) }
    var size by rememberSaveable { mutableStateOf(1) }
    var erasing by rememberSaveable { mutableStateOf(false) }
    val history = draft.history
    // Unsaved work is not thrown away by a stray Back.
    val leave = { if (history.canUndo) discarding = true else viewModel.closeDrawing() }

    Dialog(onDismissRequest = leave, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = leave) { Text("Cancel") }
                    TextButton(onClick = { viewModel.draw(history.undo()) }, enabled = history.canUndo) { Text("Undo") }
                    TextButton(onClick = { viewModel.draw(history.redo()) }, enabled = history.canRedo) { Text("Redo") }
                    TextButton(onClick = { viewModel.draw(history.clear()) }, enabled = history.strokes.isNotEmpty()) {
                        Text("Clear")
                    }
                    TextButton(onClick = { viewModel.saveDrawing() }, enabled = history.strokes.isNotEmpty()) {
                        Text("Save")
                    }
                }
                Box(
                    Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Paper(
                        history.strokes,
                        color = (if (erasing) Color.White else PEN_COLORS[color].second).toArgb(),
                        width = PEN_SIZES[size].second * (if (erasing) 2 else 1),
                        onStroke = { viewModel.draw(viewModel.draft?.history?.add(it) ?: return@Paper) },
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PEN_COLORS.forEachIndexed { index, (name, value) ->
                        val selected = !erasing && index == color
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(value)
                                .border(if (selected) 4.dp else 0.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .selectable(selected) {
                                    color = index
                                    erasing = false
                                }
                                .semantics { contentDescription = name },
                        )
                    }
                    FilterChip(selected = erasing, onClick = { erasing = !erasing }, label = { Text("Eraser") })
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    PEN_SIZES.forEachIndexed { index, (name, _) ->
                        FilterChip(selected = index == size, onClick = { size = index }, label = { Text(name) })
                    }
                }
            }
        }
    }

    if (discarding) {
        AlertDialog(
            onDismissRequest = { discarding = false },
            title = { Text("Discard your changes to this drawing?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        discarding = false
                        viewModel.closeDrawing()
                    },
                ) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { discarding = false }) { Text("Keep drawing") } },
        )
    }
}

@Composable
private fun Paper(strokes: List<Stroke>, color: Int, width: Float, onStroke: (Stroke) -> Unit) {
    // The stroke under the finger, before it joins the history.
    val live = remember { mutableStateListOf<Point>() }
    val pen by rememberUpdatedState(color to width)
    val finish by rememberUpdatedState(onStroke)
    Canvas(
        Modifier
            .aspectRatio(1f / PAPER_HEIGHT)
            .background(Color.White)
            .clipToBounds()
            .semantics { contentDescription = "Drawing paper" }
            .pointerInput(Unit) {
                fun at(x: Float, y: Float) = Point(x / size.width, y / size.width)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    live.clear()
                    live.add(at(down.position.x, down.position.y))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.positionChanged()) live.add(at(change.position.x, change.position.y))
                        change.consume()
                        if (!change.pressed) break
                    }
                    finish(Stroke(pen.first, pen.second, live.toList()))
                    live.clear()
                }
            },
    ) {
        val current = if (live.isEmpty()) emptyList() else listOf(Stroke(pen.first, pen.second, live.toList()))
        drawIntoCanvas { renderStrokes(it.nativeCanvas, strokes + current, size.width) }
    }
}
