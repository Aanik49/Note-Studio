package com.notestudio.app.ui.attach

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notestudio.app.domain.Attachment
import com.notestudio.app.domain.AttachmentKind
import com.notestudio.app.media.loadBitmap
import com.notestudio.app.ui.editor.NoteViewModel
import com.notestudio.app.ui.editor.Tool

/** A note's pictures and recordings, and the tools that add them. Shared by both editors. */
@Composable
fun Attachments(viewModel: NoteViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val note by viewModel.saved.collectAsStateWithLifecycle(initialValue = null)
    val all = note?.attachments.orEmpty()
    val pictures = all.filter { it.kind != AttachmentKind.AUDIO }
    val recordings = all.filter { it.kind == AttachmentKind.AUDIO }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }

    // The photo picker needs no permission and shows only what the user picks.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        val resolver = context.applicationContext.contentResolver
        val app = context.applicationContext
        viewModel.addPhotos(uris.map { uri -> { resolver.openInputStream(uri) } }) { failed ->
            Toast.makeText(app, "Could not add $failed photo(s)", Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(viewModel.tool, viewModel.isLoaded) {
        if (!viewModel.isLoaded) return@LaunchedEffect
        when (viewModel.tool) {
            Tool.PHOTO -> {
                viewModel.tool = null
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            Tool.DRAW -> {
                viewModel.tool = null
                viewModel.newDrawing()
            }
            Tool.VOICE, null -> Unit
        }
    }

    Column(modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
        if (pictures.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pictures, key = { it.id }) {
                    Picture(
                        viewModel,
                        it.fileName,
                        maxPx = 256,
                        description = it.displayName,
                        modifier = Modifier.size(88.dp).clip(RoundedCornerShape(12.dp)).clickable { viewing = it.id },
                        scale = ContentScale.Crop,
                    )
                }
            }
        }
        VoiceSection(viewModel, recordings)
    }

    pictures.firstOrNull { it.id == viewing }?.let { current ->
        Viewer(viewModel, pictures, current, onShow = { viewing = it })
    }
    DrawingDialog(viewModel)
}

@Composable
private fun Viewer(viewModel: NoteViewModel, pictures: List<Attachment>, current: Attachment, onShow: (String?) -> Unit) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    val index = pictures.indexOfFirst { it.id == current.id }
    Dialog(onDismissRequest = { onShow(null) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onShow(null) }) { Text("Close") }
                    Spacer(Modifier.weight(1f))
                    Text("${index + 1} of ${pictures.size}")
                    Spacer(Modifier.weight(1f))
                    if (current.kind == AttachmentKind.DRAWING) {
                        TextButton(
                            onClick = {
                                onShow(null)
                                viewModel.editDrawing(current)
                            },
                        ) { Text("Edit") }
                    }
                    TextButton(onClick = { deleting = true }) { Text("Delete") }
                }
                Picture(
                    viewModel,
                    current.fileName,
                    maxPx = 2048,
                    description = current.displayName,
                    modifier = Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant),
                    scale = ContentScale.Fit,
                )
                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onShow(pictures[index - 1].id) }, enabled = index > 0) { Text("‹ Previous") }
                    TextButton(onClick = { viewModel.move(current.id, -1) }, enabled = index > 0) { Text("Move left") }
                    TextButton(onClick = { viewModel.move(current.id, 1) }, enabled = index < pictures.lastIndex) {
                        Text("Move right")
                    }
                    TextButton(onClick = { onShow(pictures[index + 1].id) }, enabled = index < pictures.lastIndex) {
                        Text("Next ›")
                    }
                }
            }
        }
    }
    if (deleting) {
        ConfirmDelete(current.displayName, onDismiss = { deleting = false }) {
            onShow((pictures.getOrNull(index + 1) ?: pictures.getOrNull(index - 1))?.id)
            viewModel.removeAttachment(current.id)
        }
    }
}

@Composable
fun ConfirmDelete(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete \"$name\"?") },
        text = { Text("This cannot be undone.") },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
            ) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Picture(viewModel: NoteViewModel, name: String, maxPx: Int, description: String, modifier: Modifier, scale: ContentScale) {
    // Loading, then the picture, or a note that it cannot be shown.
    val loaded by produceState<Result<android.graphics.Bitmap?>?>(null, name, maxPx) {
        value = Result.success(viewModel.bytes(name)?.let { loadBitmap(it, maxPx) })
    }
    Box(modifier.semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        val bitmap = loaded?.getOrNull()
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), contentScale = scale)
        } else if (loaded != null) {
            Text("Cannot show")
        }
    }
}
