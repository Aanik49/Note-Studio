package com.notestudio.app.ui.attach

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.notestudio.app.domain.Attachment
import com.notestudio.app.domain.durationLabel
import com.notestudio.app.media.AudioPlayer
import com.notestudio.app.media.VoiceRecorder
import com.notestudio.app.ui.editor.NoteViewModel
import com.notestudio.app.ui.editor.Tool
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TICK_MILLIS = 200L

@Composable
fun VoiceSection(viewModel: NoteViewModel, recordings: List<Attachment>) {
    val context = LocalContext.current
    val player = remember { AudioPlayer() }
    DisposableEffect(Unit) { onDispose { player.release() } }
    val scope = rememberCoroutineScope()
    // Android mutes a background app's microphone, so leaving saves what was recorded. Rotating does not.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        player.pause()
        if ((context as? Activity)?.isChangingConfigurations != true) viewModel.finishRecording()
    }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }

    if (viewModel.tool == Tool.VOICE || viewModel.recorder.state != VoiceRecorder.State.IDLE) RecorderPanel(viewModel)

    recordings.forEach { recording ->
        val loaded = player.current == recording.id
        var position by remember { mutableIntStateOf(0) }
        LaunchedEffect(loaded, player.playing) {
            position = if (loaded) player.positionMs else 0
            while (loaded && player.playing) {
                position = player.positionMs
                delay(TICK_MILLIS)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    scope.launch {
                        val bytes = if (player.current == recording.id) null else viewModel.bytes(recording.fileName)
                        if (!player.toggle(recording.id, bytes)) {
                            Toast.makeText(context, "Cannot play this recording", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.semantics {
                    contentDescription = if (loaded && player.playing) "Pause" else "Play"
                },
            ) { Text(if (loaded && player.playing) "❚❚" else "▶") }
            Column(Modifier.weight(1f).clickable(onClickLabel = "Rename") { renaming = recording.id }) {
                Text(recording.displayName)
                LinearProgressIndicator(
                    progress = { (position.toFloat() / recording.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
                Text("${durationLabel(position.toLong())} / ${durationLabel(recording.durationMs)}")
            }
            TextButton(onClick = { deleting = recording.id }) { Text("Delete") }
        }
    }

    recordings.firstOrNull { it.id == renaming }?.let { recording ->
        var name by rememberSaveable(recording.id) { mutableStateOf(recording.displayName) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename recording") },
            text = { TextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.renameAttachment(recording.id, name)
                        renaming = null
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    recordings.firstOrNull { it.id == deleting }?.let { recording ->
        ConfirmDelete(recording.displayName, onDismiss = { deleting = null }) {
            if (player.current == recording.id) player.release()
            viewModel.removeAttachment(recording.id)
        }
    }
}

@Composable
private fun RecorderPanel(viewModel: NoteViewModel) {
    val context = LocalContext.current
    val recorder = viewModel.recorder
    var denied by rememberSaveable { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0) }
    LaunchedEffect(recorder.state) {
        do {
            elapsed = recorder.elapsedMs
            delay(TICK_MILLIS)
        } while (recorder.state == VoiceRecorder.State.RECORDING)
    }
    fun start() {
        if (!viewModel.startRecording(context.applicationContext)) {
            Toast.makeText(context, "The microphone is not available", Toast.LENGTH_SHORT).show()
        }
    }
    // Asked only when Record is tapped.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) start()
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (recorder.state == VoiceRecorder.State.IDLE) {
                TextButton(
                    onClick = {
                        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            denied = false
                            start()
                        } else {
                            permission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                ) { Text("● Record") }
                TextButton(onClick = { viewModel.tool = null }) { Text("Close") }
            } else {
                val paused = recorder.state == VoiceRecorder.State.PAUSED
                Text((if (paused) "Paused " else "Recording ") + durationLabel(elapsed))
                TextButton(onClick = { if (paused) recorder.resume() else recorder.pause() }) {
                    Text(if (paused) "Resume" else "Pause")
                }
                TextButton(
                    onClick = {
                        viewModel.finishRecording()
                        viewModel.tool = null
                    },
                ) { Text("Save") }
                TextButton(onClick = { recorder.discard() }) { Text("Discard") }
            }
        }
        if (denied) {
            Text("Microphone access is off, so nothing can be recorded.")
            TextButton(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    )
                },
            ) { Text("Open app settings") }
        }
    }
}
