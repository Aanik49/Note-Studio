package com.notestudio.app.data

import com.notestudio.app.data.db.AttachmentEntity
import com.notestudio.app.data.db.ChecklistItemEntity
import com.notestudio.app.data.db.DrawingEntity
import com.notestudio.app.data.db.FolderEntity
import com.notestudio.app.data.db.NoteDao
import com.notestudio.app.data.db.NoteEntity
import com.notestudio.app.data.db.NoteTag
import com.notestudio.app.data.db.NoteWithTags
import com.notestudio.app.data.db.RecordingEntity
import com.notestudio.app.data.db.ReminderEntity
import com.notestudio.app.data.db.TagEntity
import com.notestudio.app.domain.Attachment
import com.notestudio.app.domain.AttachmentKind
import com.notestudio.app.domain.ChecklistItem
import com.notestudio.app.domain.ChecklistSort
import com.notestudio.app.domain.Folder
import com.notestudio.app.domain.LOCKED_TITLE
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.NoteType
import com.notestudio.app.domain.Tag
import com.notestudio.app.domain.checklistPreview
import com.notestudio.app.domain.checklistShareText
import com.notestudio.app.domain.shareText
import com.notestudio.app.security.Crypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.util.Collections
import java.util.UUID

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

/**
 * The only reader and writer of notes. Private notes are encrypted here: their title, text, formatting,
 * checklist items and attachment files. Lists get them masked; [find] and [items] decrypt for the editor.
 */
class NoteRepository(
    private val dao: NoteDao,
    val files: AttachmentStore,
    private val crypto: Crypto,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val notes: Flow<List<Note>> = dao.observeActive().map { rows -> rows.map { it.toNote() } }
    val trash: Flow<List<Note>> = dao.observeDeleted().map { rows -> rows.map { it.toNote() } }

    suspend fun find(id: String): Note? {
        val entity = dao.find(id)?.let { plain(it) } ?: return null
        val note = NoteWithTags(entity, emptyList(), dao.reminder(id), dao.attachments(id)).toNote()
        return note.copy(title = entity.title, content = entity.content, contentSpans = entity.contentSpans)
    }

    /** Creates the note on its first non-blank save. An unchanged note keeps its modified time. */
    suspend fun save(id: String, title: String, content: String, spans: String = "", date: Long? = null) {
        val existing = dao.find(id)
        val now = clock()
        if (existing == null) {
            if (title.isBlank() && content.isBlank()) return
            dao.insert(newNote(id, NoteType.TEXT, title, content, now, date).copy(contentSpans = spans))
            return
        }
        val before = plain(existing)
        if (before.title == title && before.content == content && before.contentSpans == spans) return
        val after = sealed(before.copy(title = title, content = content, contentSpans = spans))
        dao.updateText(id, after.title, after.content, after.contentSpans, existing.checklistSort, now)
    }

    suspend fun items(noteId: String): List<ChecklistItem> {
        val locked = dao.find(noteId)?.isLocked == true
        return dao.items(noteId).map {
            val text = if (locked) crypto.open(it.text) else it.text
            ChecklistItem(it.id, text, it.isSection, it.isChecked, it.checkedAt)
        }
    }

    /** The items own the list; the note's content is only their preview. */
    suspend fun saveChecklist(
        id: String,
        title: String,
        items: List<ChecklistItem>,
        sort: ChecklistSort,
        date: Long? = null,
    ) {
        val existing = dao.find(id)
        val now = clock()
        if (existing == null && title.isBlank() && items.all { it.text.isBlank() }) return
        val before = existing?.let { plain(it) }
        if (before != null && before.title == title && before.checklistSort == sort && items(id) == items) return
        val preview = checklistPreview(items)
        val note = before?.copy(title = title, content = preview, checklistSort = sort, updatedAt = now)
            ?: newNote(id, NoteType.CHECKLIST, title, preview, now, date).copy(checklistSort = sort)
        val rows = items.toEntities(id)
        dao.saveChecklist(sealed(note), existing == null, if (note.isLocked) rows.sealedText() else rows)
    }

    suspend fun setColor(id: String, colorKey: String) = dao.setColor(id, colorKey)

    suspend fun setFavorite(id: String, favorite: Boolean) = dao.setFavorite(id, favorite)

    /** Encrypts or decrypts the note and its files. The database changes in one step. */
    suspend fun setLocked(noteId: String, locked: Boolean) = withContext(Dispatchers.IO) {
        val note = dao.find(noteId) ?: return@withContext
        if (note.isLocked == locked) return@withContext
        val items = dao.items(noteId)
        val attachments = dao.attachments(noteId)
        val convert: (String) -> String = if (locked) crypto::seal else crypto::open
        val created = mutableListOf<String>()
        val replaced = mutableListOf<String>()
        suspend fun moved(name: String): String {
            val copy = files.sealedCopy(name, locked)
            if (copy != name) {
                created.add(copy)
                replaced.add(name)
            }
            return copy
        }
        var done = false
        try {
            val newAttachments = attachments.map { it.attachment.copy(fileName = moved(it.attachment.fileName)) }
            val newDrawings = attachments.mapNotNull { it.drawing }.map { it.copy(strokesFile = moved(it.strokesFile)) }
            dao.relock(
                note.copy(
                    title = convert(note.title),
                    content = convert(note.content),
                    contentSpans = convert(note.contentSpans),
                    isLocked = locked,
                ),
                items.map { it.copy(text = convert(it.text)) },
                newAttachments,
                newDrawings,
            )
            done = true
        } finally {
            files.delete(if (done) replaced else created)
        }
    }

    /** Copies text, items, color, tags and attachments; the copy is neither pinned nor favorite. */
    suspend fun duplicate(id: String, newId: String = UUID.randomUUID().toString()) {
        val note = plain(dao.find(id) ?: return)
        val now = clock()
        val copy = note.copy(
            id = newId, title = if (note.title.isBlank()) "" else "${note.title} (copy)",
            isPinned = false, isFavorite = false, createdAt = now, updatedAt = now, deletedAt = null,
        )
        val rows = items(id).map { it.copy(id = UUID.randomUUID().toString()) }.toEntities(newId)
        dao.insertCopy(sealed(copy), if (copy.isLocked) rows.sealedText() else rows, dao.tagIds(id))
        // Own files, so deleting one note's attachment never takes the other's.
        dao.attachments(id).forEach { original ->
            val file = files.copy(original.attachment.fileName) ?: return@forEach
            val attachmentId = UUID.randomUUID().toString()
            dao.insertAttachment(original.attachment.copy(id = attachmentId, noteId = newId, fileName = file))
            original.recording?.let { dao.upsertRecording(it.copy(attachmentId = attachmentId)) }
            original.drawing?.let { drawing ->
                files.copy(drawing.strokesFile)?.let {
                    dao.upsertDrawing(drawing.copy(attachmentId = attachmentId, strokesFile = it))
                }
            }
        }
    }

    suspend fun shareText(note: Note): String {
        val full = find(note.id) ?: return ""
        return if (full.type == NoteType.CHECKLIST) checklistShareText(full.title, items(full.id))
        else shareText(full.title, full.content)
    }

    private fun plain(note: NoteEntity) = if (!note.isLocked) note else note.copy(
        title = crypto.open(note.title),
        content = crypto.open(note.content),
        contentSpans = crypto.open(note.contentSpans),
    )

    private fun sealed(note: NoteEntity) = if (!note.isLocked) note else note.copy(
        title = crypto.seal(note.title),
        content = crypto.seal(note.content),
        contentSpans = crypto.seal(note.contentSpans),
    )

    private fun List<ChecklistItemEntity>.sealedText() = map { it.copy(text = crypto.seal(it.text)) }

    private fun newNote(id: String, type: NoteType, title: String, content: String, now: Long, date: Long?) = NoteEntity(
        id = id, title = title, content = content, type = type, colorKey = "default",
        isPinned = false, isFavorite = false, isArchived = false,
        noteDate = date ?: LocalDate.now().toEpochDay(), createdAt = now, updatedAt = now, deletedAt = null,
    )

    val folders: Flow<List<Folder>> =
        dao.observeFolders().map { rows -> rows.map { Folder(it.id, it.name, it.colorKey, it.icon, it.isLocked) } }

    val tags: Flow<List<Tag>> = dao.observeTags().map { rows -> rows.map { Tag(it.id, it.name) } }

    /** Creates or edits a folder. A blank name is ignored. Privacy is changed only by [setFolderLocked]. */
    suspend fun saveFolder(folder: Folder) {
        if (folder.name.isBlank()) return
        val old = dao.folder(folder.id)
        dao.upsertFolder(
            FolderEntity(
                folder.id, folder.name.trim(), folder.colorKey, folder.icon,
                old?.createdAt ?: clock(), old?.isLocked ?: false,
            ),
        )
    }

    /** A private folder makes every note in it private, and encrypted. */
    suspend fun setFolderLocked(id: String, locked: Boolean) {
        val folder = dao.folder(id) ?: return
        // The flag goes on first and comes off last, so a failure never leaves a note in the open.
        if (locked) dao.upsertFolder(folder.copy(isLocked = true))
        dao.noteIds(id).forEach { setLocked(it, locked) }
        if (!locked) dao.upsertFolder(folder.copy(isLocked = false))
    }

    suspend fun deleteFolder(id: String, moveTo: String?) {
        if (moveTo != null && dao.folder(moveTo)?.isLocked == true) dao.noteIds(id).forEach { setLocked(it, true) }
        dao.deleteFolder(id, moveTo)
    }

    /** Moving into a private folder makes the note private. Moving out leaves it as it is. */
    suspend fun moveToFolder(noteId: String, folderId: String?) {
        if (folderId != null && dao.folder(folderId)?.isLocked == true) setLocked(noteId, true)
        dao.setFolder(noteId, folderId)
    }

    /** Whether removing the PIN would leave private notes or folders without protection. */
    suspend fun hasPrivateContent(): Boolean = dao.privateCount() > 0

    /** Adds the tag to the note, creating it unless one with that name (any case) exists. */
    suspend fun addTag(noteId: String, name: String) {
        if (name.isBlank() || dao.find(noteId) == null) return
        val tag = dao.tagNamed(name.trim()) ?: TagEntity(UUID.randomUUID().toString(), name.trim()).also { dao.insertTag(it) }
        dao.insertNoteTag(NoteTag(noteId, tag.id))
    }

    suspend fun removeTag(noteId: String, tagId: String) = dao.removeNoteTag(noteId, tagId)

    suspend fun deleteTag(tagId: String) = dao.deleteTag(tagId)

    suspend fun setReminder(noteId: String, triggerAt: Long?) {
        if (triggerAt == null) dao.deleteReminder(noteId)
        else if (dao.find(noteId) != null) dao.upsertReminder(ReminderEntity(noteId, triggerAt, false))
    }

    /**
     * The note to announce, or null when it was deleted or the reminder removed meanwhile. A private
     * note comes masked, so its text never reaches a notification.
     */
    suspend fun fireReminder(noteId: String): Note? {
        val reminder = dao.reminder(noteId)?.takeIf { !it.isDone } ?: return null
        val entity = dao.find(noteId)?.takeIf { it.deletedAt == null } ?: return null
        dao.upsertReminder(reminder.copy(isDone = true))
        return NoteWithTags(entity, emptyList(), reminder, emptyList()).toNote()
    }

    /** Note id to time of every reminder still to fire. */
    suspend fun pendingReminders(): Map<String, Long> = dao.pendingReminders().associate { it.noteId to it.triggerAt }

    suspend fun setPinned(id: String, pinned: Boolean) = dao.setPinned(id, pinned)

    suspend fun delete(id: String) = dao.setDeletedAt(id, clock())

    suspend fun restore(id: String) = dao.setDeletedAt(id, null)

    suspend fun purge(id: String) {
        if (dao.find(id)?.deletedAt == null) return
        val names = fileNames(id)
        dao.purge(id)
        files.delete(names)
    }

    suspend fun emptyTrash() = purgeUpTo(Long.MAX_VALUE)

    suspend fun purgeExpired(retentionDays: Int) = purgeUpTo(clock() - retentionDays * DAY_MILLIS)

    private suspend fun purgeUpTo(cutoff: Long) {
        val names = dao.deletedUpTo(cutoff).flatMap { fileNames(it) }
        dao.purgeDeletedUpTo(cutoff)
        files.delete(names)
    }

    private suspend fun fileNames(noteId: String): List<String> =
        dao.attachments(noteId).flatMap { listOfNotNull(it.attachment.fileName, it.drawing?.strokesFile) }

    /** A file just written in the clear, encrypted if the note it goes to is private. */
    private suspend fun protect(noteId: String, file: File): String {
        if (dao.find(noteId)?.isLocked != true) return file.name
        val name = files.sealedCopy(file.name, true)
        files.delete(listOf(file.name))
        return name
    }

    /** An attachment needs its note stored, so a blank note is created here. */
    private suspend fun attach(
        noteId: String,
        type: NoteType,
        date: Long?,
        kind: AttachmentKind,
        file: File,
        label: String,
    ): String {
        val now = clock()
        if (dao.find(noteId) == null) dao.insert(newNote(noteId, type, "", "", now, date))
        val existing = dao.attachments(noteId)
        val id = UUID.randomUUID().toString()
        val number = existing.count { it.attachment.kind == kind } + 1
        val position = (existing.maxOfOrNull { it.attachment.position } ?: -1) + 1
        dao.insertAttachment(AttachmentEntity(id, noteId, kind, protect(noteId, file), "$label $number", position, now))
        dao.touch(noteId, now)
        return id
    }

    /** False when the picked photo cannot be read. */
    suspend fun addImage(noteId: String, type: NoteType, date: Long?, open: () -> InputStream?): Boolean {
        val file = files.import("img", open) ?: return false
        attach(noteId, type, date, AttachmentKind.IMAGE, file, "Photo")
        return true
    }

    /** [file] is a finished recording from [files]. */
    suspend fun addRecording(noteId: String, type: NoteType, date: Long?, file: File, durationMs: Long) {
        val id = attach(noteId, type, date, AttachmentKind.AUDIO, file, "Recording")
        dao.upsertRecording(RecordingEntity(id, durationMs))
    }

    /** Adds a drawing, or replaces the picture and strokes of [attachmentId]. [picture] is from [files]. */
    suspend fun saveDrawing(
        noteId: String,
        type: NoteType,
        date: Long?,
        attachmentId: String?,
        picture: File,
        strokes: String,
        width: Int,
        height: Int,
    ) {
        val strokesFile = files.file(files.put(strokes.toByteArray(), "strokes", sealed = false))
        val old = attachmentId?.let { id -> dao.attachments(noteId).firstOrNull { it.attachment.id == id } }
        val id = if (old == null) {
            attach(noteId, type, date, AttachmentKind.DRAWING, picture, "Drawing")
        } else {
            dao.setAttachmentFile(old.attachment.id, protect(noteId, picture))
            dao.touch(noteId, clock())
            old.attachment.id
        }
        dao.upsertDrawing(DrawingEntity(id, protect(noteId, strokesFile), width, height))
        if (old != null) files.delete(listOfNotNull(old.attachment.fileName, old.drawing?.strokesFile))
    }

    suspend fun renameAttachment(id: String, name: String) {
        if (name.isNotBlank()) dao.renameAttachment(id, name.trim())
    }

    suspend fun removeAttachment(noteId: String, id: String) {
        val gone = dao.attachments(noteId).firstOrNull { it.attachment.id == id } ?: return
        dao.deleteAttachment(id)
        dao.touch(noteId, clock())
        files.delete(listOfNotNull(gone.attachment.fileName, gone.drawing?.strokesFile))
    }

    /** Moves the attachment [by] places among those shown with it (pictures, or recordings). */
    suspend fun moveAttachment(noteId: String, id: String, by: Int) {
        val all = dao.attachments(noteId).map { it.attachment }
        val moved = all.firstOrNull { it.id == id } ?: return
        val group = all.filter { (it.kind == AttachmentKind.AUDIO) == (moved.kind == AttachmentKind.AUDIO) }
        val from = group.indexOf(moved)
        val other = group.getOrNull(from + by) ?: return
        val ids = all.map { it.id }.toMutableList()
        Collections.swap(ids, ids.indexOf(id), ids.indexOf(other.id))
        dao.reorderAttachments(ids)
    }

    /** Every note, including those in the trash, decrypted for a backup. */
    suspend fun snapshot(): Snapshot {
        val rows = dao.observeActive().first() + dao.observeDeleted().first()
        val notes = rows.map { row ->
            val note = plain(row.note)
            SavedNote(
                note = note,
                items = items(note.id).toEntities(note.id),
                tags = row.tags.map { it.name },
                reminderAt = row.reminder?.triggerAt,
                reminderDone = row.reminder?.isDone ?: false,
                attachments = row.attachments.sortedBy { it.attachment.position }.map { data ->
                    val name = data.attachment.fileName
                    SavedAttachment(
                        entity = data.attachment,
                        durationMs = data.recording?.durationMs,
                        drawing = data.drawing?.let { SavedDrawing(String(read(it.strokesFile)), it.width, it.height) },
                        bytes = { read(name) },
                    )
                },
            )
        }
        return Snapshot(dao.observeFolders().first(), notes)
    }

    private suspend fun read(name: String) = files.bytes(name) ?: throw IOException("An attachment file cannot be read")

    /**
     * Adds what is missing. Nothing already here is changed: a note that differs from the backed up one
     * arrives as a second copy.
     */
    suspend fun merge(snapshot: Snapshot): RestoreSummary {
        snapshot.folders.forEach { if (dao.folder(it.id) == null) dao.upsertFolder(it) }
        var added = 0
        var copied = 0
        var skipped = 0
        val reminders = mutableMapOf<String, Long>()
        for (saved in snapshot.notes) {
            val existing = dao.find(saved.note.id)
            if (existing != null && matches(existing, saved)) {
                skipped++
                continue
            }
            val isCopy = existing != null
            val id = if (isCopy) UUID.randomUUID().toString() else saved.note.id
            insert(saved, id, isCopy)
            if (isCopy) copied++ else added++
            val at = saved.reminderAt
            if (at != null) {
                val done = saved.reminderDone || at <= clock()
                dao.upsertReminder(ReminderEntity(id, at, done))
                if (!done && saved.note.deletedAt == null) reminders[id] = at
            }
        }
        return RestoreSummary(added, copied, skipped, reminders)
    }

    private suspend fun matches(existing: NoteEntity, saved: SavedNote): Boolean {
        val mine = plain(existing)
        val theirs = saved.note
        return mine.title == theirs.title && mine.content == theirs.content &&
            mine.contentSpans == theirs.contentSpans && mine.type == theirs.type &&
            items(mine.id).map { Triple(it.text, it.isSection, it.isChecked) } ==
            saved.items.map { Triple(it.text, it.isSection, it.isChecked) } &&
            dao.attachments(mine.id).map { it.attachment.id }.toSet() == saved.attachments.map { it.entity.id }.toSet()
    }

    private suspend fun insert(saved: SavedNote, id: String, isCopy: Boolean) {
        val folderLocked = saved.note.folderId?.let { dao.folder(it)?.isLocked } == true
        val locked = saved.note.isLocked || folderLocked
        val title = if (isCopy) "${saved.note.title} (restored)".trim() else saved.note.title
        val note = saved.note.copy(id = id, title = title, isLocked = locked)
        val items = saved.items.map { it.copy(id = if (isCopy) UUID.randomUUID().toString() else it.id, noteId = id) }
        val written = mutableListOf<String>()
        suspend fun store(bytes: ByteArray, extension: String) = files.put(bytes, extension, locked).also { written.add(it) }
        var done = false
        try {
            val attachments = mutableListOf<AttachmentEntity>()
            val recordings = mutableListOf<RecordingEntity>()
            val drawings = mutableListOf<DrawingEntity>()
            for (attachment in saved.attachments) {
                val attachmentId = if (isCopy) UUID.randomUUID().toString() else attachment.entity.id
                val extension = when (attachment.entity.kind) {
                    AttachmentKind.IMAGE -> "img"
                    AttachmentKind.AUDIO -> "m4a"
                    AttachmentKind.DRAWING -> "png"
                }
                val name = store(attachment.bytes(), extension)
                attachments.add(attachment.entity.copy(id = attachmentId, noteId = id, fileName = name))
                attachment.durationMs?.let { recordings.add(RecordingEntity(attachmentId, it)) }
                attachment.drawing?.let {
                    val strokes = store(it.strokes.toByteArray(), "strokes")
                    drawings.add(DrawingEntity(attachmentId, strokes, it.width, it.height))
                }
            }
            dao.insertRestored(sealed(note), if (locked) items.sealedText() else items, attachments, recordings, drawings)
            done = true
        } finally {
            if (!done) files.delete(written)
        }
        saved.tags.forEach { addTag(id, it) }
    }
}

private fun NoteWithTags.toNote() = Note(
    id = note.id,
    title = if (note.isLocked) LOCKED_TITLE else note.title,
    content = if (note.isLocked) "" else note.content,
    type = note.type,
    isPinned = note.isPinned,
    createdAt = note.createdAt,
    updatedAt = note.updatedAt,
    deletedAt = note.deletedAt,
    tags = tags.map { it.name },
    contentSpans = if (note.isLocked) "" else note.contentSpans,
    checklistSort = note.checklistSort,
    colorKey = note.colorKey,
    isFavorite = note.isFavorite,
    folderId = note.folderId,
    noteDate = note.noteDate,
    reminderAt = reminder?.takeIf { !it.isDone }?.triggerAt,
    attachments = attachments.sortedBy { it.attachment.position }.map {
        val a = it.attachment
        Attachment(a.id, a.kind, a.fileName, a.displayName, it.recording?.durationMs ?: 0, it.drawing?.strokesFile)
    },
    isLocked = note.isLocked,
)

private fun List<ChecklistItem>.toEntities(noteId: String) = mapIndexed { position, it ->
    ChecklistItemEntity(it.id, noteId, it.text, it.isSection, it.isChecked, it.checkedAt, position)
}
