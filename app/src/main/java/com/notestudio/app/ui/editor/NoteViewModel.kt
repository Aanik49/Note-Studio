package com.notestudio.app.ui.editor

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.notestudio.app.data.NoteRepository
import com.notestudio.app.domain.Attachment
import com.notestudio.app.domain.DrawingHistory
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.NoteType
import com.notestudio.app.domain.decodeStrokes
import com.notestudio.app.domain.encodeStrokes
import com.notestudio.app.media.DRAWING_HEIGHT
import com.notestudio.app.media.DRAWING_WIDTH
import com.notestudio.app.media.VoiceRecorder
import com.notestudio.app.media.writeDrawing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream

private const val AUTOSAVE_DELAY_MILLIS = 500L

/** A tool the editor should open: chosen from the menu, or when the note was created for it. */
enum class Tool { PHOTO, VOICE, DRAW }

/** A drawing being made or changed; [attachmentId] is null for a new one. */
data class DrawingDraft(val attachmentId: String?, val history: DrawingHistory)

/** Title, pin, color, favorite, attachments and autosave, shared by the text and checklist editors. */
abstract class NoteViewModel(
    val id: String,
    protected val repository: NoteRepository,
    private val appScope: CoroutineScope,
    private val type: NoteType,
    /** The calendar day a new note is made for; null means today. */
    protected val date: Long?,
) : ViewModel() {
    var tool by mutableStateOf<Tool?>(null)
    var draft by mutableStateOf<DrawingDraft?>(null)
        private set
    val recorder = VoiceRecorder()

    var title by mutableStateOf("")
        private set
    var isPinned by mutableStateOf(false)
        private set
    var isFavorite by mutableStateOf(false)
        private set
    var colorKey by mutableStateOf("default")
        private set
    var isLocked by mutableStateOf(false)
        private set

    /** Nothing is saved before this, or a blank editor could overwrite the note still being read. */
    var isLoaded by mutableStateOf(false)
        private set

    private val saving = Mutex()
    private var debounce: Job? = null

    /** The stored note, for what the editor does not hold itself: folder, tags, reminder. */
    val saved: Flow<Note?> = repository.notes.map { notes -> notes.firstOrNull { it.id == id } }
    val folders = repository.folders
    val tags = repository.tags

    /** Those hang off a stored note, and a blank one is not stored. */
    fun organize(onBlank: () -> Unit, open: () -> Unit) {
        viewModelScope.launch {
            flush().join()
            if (repository.find(id) == null) onBlank() else open()
        }
    }

    fun moveToFolder(folderId: String?) = afterSave { repository.moveToFolder(id, folderId) }

    fun addTag(name: String) = afterSave { repository.addTag(id, name) }

    fun removeTag(tagId: String) = afterSave { repository.removeTag(id, tagId) }

    fun deleteTag(tagId: String) = afterSave { repository.deleteTag(tagId) }

    fun setReminder(triggerAt: Long?) = afterSave { repository.setReminder(id, triggerAt) }

    /** Reads the editor's own content; [note] is null for a new note. */
    protected abstract suspend fun load(note: Note?)

    /** Writes what is on screen. */
    protected abstract suspend fun persist()

    /** Must be called from the subclass's init, after its own properties exist. */
    protected fun start() {
        viewModelScope.launch {
            val note = repository.find(id)
            note?.let {
                isLocked = it.isLocked
                title = it.title
                isPinned = it.isPinned
                isFavorite = it.isFavorite
                colorKey = it.colorKey
            }
            load(note)
            isLoaded = true
        }
    }

    fun rename(newTitle: String) {
        title = newTitle
        changed()
    }

    protected fun changed() {
        debounce?.cancel()
        debounce = viewModelScope.launch {
            delay(AUTOSAVE_DELAY_MILLIS)
            flush()
        }
    }

    /** Saves now. Runs in the app scope, so closing the editor cannot cancel it. */
    fun flush(): Job = appScope.launch {
        if (isLoaded) saving.withLock { persist() }
    }

    private fun afterSave(action: suspend () -> Unit) {
        val saved = flush()
        appScope.launch {
            saved.join()
            action()
        }
    }

    fun togglePin() {
        isPinned = !isPinned
        val pinned = isPinned
        afterSave { repository.setPinned(id, pinned) }
    }

    fun toggleFavorite() {
        isFavorite = !isFavorite
        val favorite = isFavorite
        afterSave { repository.setFavorite(id, favorite) }
    }

    fun recolor(key: String) {
        colorKey = key
        afterSave { repository.setColor(id, key) }
    }

    fun duplicate() = afterSave { repository.duplicate(id) }

    fun delete() = afterSave { repository.delete(id) }

    /** Under the save lock, so creating the row for an attachment cannot race the autosave. */
    private fun attach(action: suspend () -> Unit): Job = appScope.launch {
        if (isLoaded) {
            saving.withLock {
                persist()
                action()
            }
        }
    }

    fun setLocked(locked: Boolean) = attach {
        repository.setLocked(id, locked)
        isLocked = locked
    }

    /** An attachment's content, decrypted. Null when it is gone. */
    suspend fun bytes(name: String): ByteArray? = withContext(Dispatchers.IO) { repository.files.bytes(name) }

    fun addPhotos(sources: List<() -> InputStream?>, onFailed: (Int) -> Unit) {
        if (sources.isEmpty()) return
        attach {
            val failed = sources.count { !repository.addImage(id, type, date, it) }
            if (failed > 0) onFailed(failed)
        }
    }

    fun startRecording(context: Context) = recorder.start(context, repository.files.newFile("m4a"))

    fun finishRecording() {
        val (file, length) = recorder.stop() ?: return
        attach { repository.addRecording(id, type, date, file, length) }
    }

    fun renameAttachment(attachmentId: String, name: String) = attach { repository.renameAttachment(attachmentId, name) }

    fun removeAttachment(attachmentId: String) = attach { repository.removeAttachment(id, attachmentId) }

    fun move(attachmentId: String, by: Int) = attach { repository.moveAttachment(id, attachmentId, by) }

    fun newDrawing() {
        draft = DrawingDraft(null, DrawingHistory())
    }

    fun editDrawing(attachment: Attachment) {
        viewModelScope.launch {
            val stored = bytes(attachment.strokesFile ?: return@launch) ?: return@launch
            val strokes = decodeStrokes(String(stored))
            draft = DrawingDraft(attachment.id, DrawingHistory(strokes))
        }
    }

    fun draw(history: DrawingHistory) {
        draft = draft?.copy(history = history)
    }

    fun closeDrawing() {
        draft = null
    }

    fun saveDrawing() {
        val (attachmentId, history) = draft ?: return
        closeDrawing()
        attach {
            val picture = repository.files.newFile("png")
            writeDrawing(picture, history.strokes)
            repository.saveDrawing(
                id, type, date, attachmentId, picture, encodeStrokes(history.strokes), DRAWING_WIDTH, DRAWING_HEIGHT,
            )
        }
    }

    override fun onCleared() {
        finishRecording()
        flush()
    }
}
