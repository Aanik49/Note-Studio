package com.notestudio.app.ui.editor

import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.notestudio.app.data.prefs.NoteFont
import com.notestudio.app.domain.TextSpan
import com.notestudio.app.domain.shareText
import com.notestudio.app.ui.attach.Attachments
import com.notestudio.app.ui.components.card
import com.notestudio.app.ui.components.pageBackground
import com.notestudio.app.ui.theme.LocalAppColors
import com.notestudio.app.ui.theme.LocalAppearance

/** Readable on every note color in both themes. */
private val textColors = listOf(
    "Default" to 0,
    "Purple" to 0xFF7C4DFF.toInt(),
    "Red" to 0xFFE53950.toInt(),
    "Green" to 0xFF12995F.toInt(),
    "Blue" to 0xFF2176D9.toInt(),
    "Orange" to 0xFFE06C00.toInt(),
)

/** Percent of the body size; 0 is normal. */
private val textSizes = listOf("Small" to 85, "Normal" to 0, "Large" to 130, "Huge" to 170)

@Composable
fun EditorScreen(viewModel: TextNoteViewModel, onShare: (String) -> Unit, onClose: () -> Unit) {
    // Leaving the app must not wait for the autosave delay.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.flush() }

    val colors = LocalAppColors.current
    var editor by remember { mutableStateOf<RichEditText?>(null) }
    val bodyPx = with(LocalDensity.current) { 17.sp.toPx() }
    val typeface = when (LocalAppearance.current.font) {
        NoteFont.DEFAULT -> Typeface.DEFAULT
        NoteFont.SERIF -> Typeface.SERIF
        NoteFont.MONO -> Typeface.MONOSPACE
    }

    Column(
        Modifier
            .fillMaxSize()
            .pageBackground(viewModel.colorKey)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        EditorTopBar(viewModel, onShare = { onShare(shareText(viewModel.title, viewModel.content)) }, onClose)
        TextField(
            value = viewModel.title,
            onValueChange = viewModel::rename,
            modifier = Modifier.fillMaxWidth(),
            enabled = viewModel.isLoaded,
            placeholder = { Text("Title", fontSize = 28.sp, color = colors.muted) },
            textStyle = LocalTextStyle.current.merge(TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, color = colors.heading)),
            colors = plainFieldColors(),
        )
        Attachments(viewModel)
        // The writing sheet.
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .card(40, colors.card, colors.cardBorder)
                .padding(12.dp),
        ) {
            if (viewModel.isLoaded) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        RichEditText(context).also {
                            it.show(viewModel.content, viewModel.spans)
                            it.onEdited = viewModel::edit
                            editor = it
                        }
                    },
                    update = { it.look(colors.heading.toArgb(), colors.muted.toArgb(), bodyPx, typeface) },
                )
            }
        }
        FormatBar { editor }
    }
}

@Composable
private fun FormatBar(editor: () -> RichEditText?) {
    val context = LocalContext.current
    val apply: (TextSpan.Style, Int) -> Unit = { style, value ->
        if (editor()?.toggle(style, value) == false) {
            Toast.makeText(context, "Select some text first", Toast.LENGTH_SHORT).show()
        }
    }
    val colors = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .card(46, colors.card, colors.cardBorder)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
    ) {
        TextButton(onClick = { apply(TextSpan.Style.BOLD, 0) }) { Text("B", fontWeight = FontWeight.ExtraBold) }
        TextButton(onClick = { apply(TextSpan.Style.ITALIC, 0) }) { Text("I", fontStyle = FontStyle.Italic) }
        TextButton(onClick = { apply(TextSpan.Style.UNDERLINE, 0) }) {
            Text("U", textDecoration = TextDecoration.Underline)
        }
        TextButton(onClick = { apply(TextSpan.Style.STRIKE, 0) }) {
            Text("S", textDecoration = TextDecoration.LineThrough)
        }
        TextButton(onClick = { editor()?.toggleList(numbered = false) }) { Text("• List") }
        TextButton(onClick = { editor()?.toggleList(numbered = true) }) { Text("1. List") }
        Choice("Color", textColors, { if (it == 0) null else Color(it) }) { apply(TextSpan.Style.COLOR, it) }
        Choice("Size", textSizes, { null }) { apply(TextSpan.Style.SIZE, it) }
    }
}

@Composable
private fun Choice(label: String, options: List<Pair<String, Int>>, tint: (Int) -> Color?, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text(label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (name, value) ->
                DropdownMenuItem(
                    text = { Text(name, color = tint(value) ?: Color.Unspecified) },
                    onClick = {
                        open = false
                        onPick(value)
                    },
                )
            }
        }
    }
}
