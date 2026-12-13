package com.notestudio.app.data

import com.notestudio.app.data.db.AttachmentEntity
import com.notestudio.app.data.db.ChecklistItemEntity
import com.notestudio.app.data.db.FolderEntity
import com.notestudio.app.data.db.NoteEntity

/** Everything a backup holds, with private notes already decrypted. */
data class Snapshot(val folders: List<FolderEntity>, val notes: List<SavedNote>)

data class SavedNote(
    val note: NoteEntity,
    val items: List<ChecklistItemEntity>,
    val tags: List<String>,
    val reminderAt: Long?,
    val reminderDone: Boolean,
    val attachments: List<SavedAttachment>,
)

class SavedAttachment(
    val entity: AttachmentEntity,
    val durationMs: Long?,
    val drawing: SavedDrawing?,
    /** Read only when needed, so a large library is never held in memory at once. */
    val bytes: suspend () -> ByteArray,
)

data class SavedDrawing(val strokes: String, val width: Int, val height: Int)

data class RestoreSummary(
    val added: Int,
    /** Same note, different content: kept beside the existing one. */
    val copied: Int,
    val skipped: Int,
    /** Note id to time of reminders that need an alarm. */
    val reminders: Map<String, Long>,
)
