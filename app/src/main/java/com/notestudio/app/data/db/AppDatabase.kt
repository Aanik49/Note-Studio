package com.notestudio.app.data.db

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Junction
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.notestudio.app.domain.AttachmentKind
import com.notestudio.app.domain.ChecklistSort
import com.notestudio.app.domain.NoteType
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "notes", indices = [Index("updatedAt"), Index("noteDate"), Index("deletedAt")])
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val type: NoteType,
    val colorKey: String,
    val isPinned: Boolean,
    val isFavorite: Boolean,
    val isArchived: Boolean,
    val noteDate: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    @ColumnInfo(defaultValue = "") val contentSpans: String = "",
    @ColumnInfo(defaultValue = "MANUAL") val checklistSort: ChecklistSort = ChecklistSort.MANUAL,
    // No foreign key: deleting a folder moves its notes first, see NoteDao.deleteFolder.
    val folderId: String? = null,
    /** Private: title, text, items and files are encrypted. */
    @ColumnInfo(defaultValue = "0") val isLocked: Boolean = false,
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorKey: String,
    val icon: String,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val isLocked: Boolean = false,
)

/** At most one reminder per note. */
@Entity(
    tableName = "reminders",
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
)
data class ReminderEntity(@PrimaryKey val noteId: String, val triggerAt: Long, val isDone: Boolean)

@Entity(
    tableName = "checklist_items",
    indices = [Index("noteId", "position")],
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
)
data class ChecklistItemEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val text: String,
    val isSection: Boolean,
    val isChecked: Boolean,
    val checkedAt: Long?,
    val position: Int,
)

@Entity(tableName = "tags", indices = [Index("name", unique = true)])
data class TagEntity(@PrimaryKey val id: String, val name: String)

@Entity(
    tableName = "note_tags",
    primaryKeys = ["noteId", "tagId"],
    indices = [Index("tagId")],
    foreignKeys = [
        ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TagEntity::class, ["id"], ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class NoteTag(val noteId: String, val tagId: String)

@Entity(
    tableName = "attachments",
    indices = [Index("noteId", "position")],
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val kind: AttachmentKind,
    val fileName: String,
    val displayName: String,
    val position: Int,
    val createdAt: Long,
)

@Entity(
    tableName = "recording_data",
    foreignKeys = [ForeignKey(AttachmentEntity::class, ["id"], ["attachmentId"], onDelete = ForeignKey.CASCADE)],
)
data class RecordingEntity(@PrimaryKey val attachmentId: String, val durationMs: Long)

@Entity(
    tableName = "drawing_data",
    foreignKeys = [ForeignKey(AttachmentEntity::class, ["id"], ["attachmentId"], onDelete = ForeignKey.CASCADE)],
)
data class DrawingEntity(@PrimaryKey val attachmentId: String, val strokesFile: String, val width: Int, val height: Int)

data class AttachmentWithData(
    @Embedded val attachment: AttachmentEntity,
    @Relation(parentColumn = "id", entityColumn = "attachmentId")
    val recording: RecordingEntity?,
    @Relation(parentColumn = "id", entityColumn = "attachmentId")
    val drawing: DrawingEntity?,
)

data class NoteWithTags(
    @Embedded val note: NoteEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(NoteTag::class, parentColumn = "noteId", entityColumn = "tagId"),
    )
    val tags: List<TagEntity>,
    @Relation(parentColumn = "id", entityColumn = "noteId")
    val reminder: ReminderEntity?,
    @Relation(entity = AttachmentEntity::class, parentColumn = "id", entityColumn = "noteId")
    val attachments: List<AttachmentWithData>,
)

@Dao
interface NoteDao {
    @Transaction
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeActive(): Flow<List<NoteWithTags>>

    @Transaction
    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<NoteWithTags>>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun find(id: String): NoteEntity?

    @Insert
    suspend fun insert(note: NoteEntity)

    /** Touches only the edited columns, so a late save can never undo a pin or a delete. */
    @Query(
        "UPDATE notes SET title = :title, content = :content, contentSpans = :spans, " +
            "checklistSort = :sort, updatedAt = :now WHERE id = :id",
    )
    suspend fun updateText(id: String, title: String, content: String, spans: String, sort: ChecklistSort, now: Long)

    @Query("SELECT * FROM checklist_items WHERE noteId = :noteId ORDER BY position")
    suspend fun items(noteId: String): List<ChecklistItemEntity>

    @Query("DELETE FROM checklist_items WHERE noteId = :noteId")
    suspend fun deleteItems(noteId: String)

    @Insert
    suspend fun insertItems(items: List<ChecklistItemEntity>)

    /** Note and items change together or not at all. */
    @Transaction
    suspend fun saveChecklist(note: NoteEntity, isNew: Boolean, items: List<ChecklistItemEntity>) {
        if (isNew) {
            insert(note)
        } else {
            updateText(note.id, note.title, note.content, note.contentSpans, note.checklistSort, note.updatedAt)
        }
        deleteItems(note.id)
        insertItems(items)
    }

    @Query("UPDATE notes SET colorKey = :colorKey WHERE id = :id")
    suspend fun setColor(id: String, colorKey: String)

    @Query("UPDATE notes SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("SELECT tagId FROM note_tags WHERE noteId = :noteId")
    suspend fun tagIds(noteId: String): List<String>

    @Transaction
    suspend fun insertCopy(note: NoteEntity, items: List<ChecklistItemEntity>, tagIds: List<String>) {
        insert(note)
        insertItems(items)
        tagIds.forEach { insertNoteTag(NoteTag(note.id, it)) }
    }

    @Transaction
    @Query("SELECT * FROM attachments WHERE noteId = :noteId ORDER BY position")
    suspend fun attachments(noteId: String): List<AttachmentWithData>

    @Insert
    suspend fun insertAttachment(attachment: AttachmentEntity)

    @Upsert
    suspend fun upsertRecording(recording: RecordingEntity)

    @Upsert
    suspend fun upsertDrawing(drawing: DrawingEntity)

    @Query("UPDATE attachments SET fileName = :fileName WHERE id = :id")
    suspend fun setAttachmentFile(id: String, fileName: String)

    @Query("UPDATE attachments SET displayName = :name WHERE id = :id")
    suspend fun renameAttachment(id: String, name: String)

    @Query("UPDATE attachments SET position = :position WHERE id = :id")
    suspend fun setAttachmentPosition(id: String, position: Int)

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun deleteAttachment(id: String)

    /** Puts [ids] in this order. */
    @Transaction
    suspend fun reorderAttachments(ids: List<String>) = ids.forEachIndexed { position, id -> setAttachmentPosition(id, position) }

    @Query("UPDATE notes SET updatedAt = :now WHERE id = :id")
    suspend fun touch(id: String, now: Long)

    @Query("SELECT id FROM notes WHERE deletedAt IS NOT NULL AND deletedAt <= :cutoff")
    suspend fun deletedUpTo(cutoff: Long): List<String>

    @Update
    suspend fun update(note: NoteEntity)

    @Update
    suspend fun updateAttachments(attachments: List<AttachmentEntity>)

    /** The encrypted (or decrypted) note, items and file names replace the old ones together. */
    @Transaction
    suspend fun relock(
        note: NoteEntity,
        items: List<ChecklistItemEntity>,
        attachments: List<AttachmentEntity>,
        drawings: List<DrawingEntity>,
    ) {
        update(note)
        deleteItems(note.id)
        insertItems(items)
        updateAttachments(attachments)
        drawings.forEach { upsertDrawing(it) }
    }

    @Transaction
    suspend fun insertRestored(
        note: NoteEntity,
        items: List<ChecklistItemEntity>,
        attachments: List<AttachmentEntity>,
        recordings: List<RecordingEntity>,
        drawings: List<DrawingEntity>,
    ) {
        insert(note)
        insertItems(items)
        attachments.forEach { insertAttachment(it) }
        recordings.forEach { upsertRecording(it) }
        drawings.forEach { upsertDrawing(it) }
    }

    @Query("SELECT id FROM notes WHERE folderId = :folderId")
    suspend fun noteIds(folderId: String): List<String>

    @Query("SELECT (SELECT COUNT(*) FROM notes WHERE isLocked = 1) + (SELECT COUNT(*) FROM folders WHERE isLocked = 1)")
    suspend fun privateCount(): Int

    @Query("UPDATE notes SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE notes SET deletedAt = :deletedAt WHERE id = :id")
    suspend fun setDeletedAt(id: String, deletedAt: Long?)

    @Query("DELETE FROM notes WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun purge(id: String)

    @Query("DELETE FROM notes WHERE deletedAt IS NOT NULL AND deletedAt <= :cutoff")
    suspend fun purgeDeletedUpTo(cutoff: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNoteTag(noteTag: NoteTag)

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Upsert
    suspend fun upsertFolder(folder: FolderEntity)

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun folder(id: String): FolderEntity?

    @Query("UPDATE notes SET folderId = :folderId WHERE id = :noteId")
    suspend fun setFolder(noteId: String, folderId: String?)

    @Query("UPDATE notes SET folderId = :target WHERE folderId = :folderId")
    suspend fun moveNotes(folderId: String, target: String?)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun removeFolder(id: String)

    /** The notes survive: they move to [target], or become uncategorized. */
    @Transaction
    suspend fun deleteFolder(id: String, target: String?) {
        moveNotes(id, target)
        removeFolder(id)
    }

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags WHERE name = :name COLLATE NOCASE")
    suspend fun tagNamed(name: String): TagEntity?

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTag(id: String)

    @Query("DELETE FROM note_tags WHERE noteId = :noteId AND tagId = :tagId")
    suspend fun removeNoteTag(noteId: String, tagId: String)

    @Upsert
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Query("SELECT * FROM reminders WHERE noteId = :noteId")
    suspend fun reminder(noteId: String): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE isDone = 0")
    suspend fun pendingReminders(): List<ReminderEntity>

    @Query("DELETE FROM reminders WHERE noteId = :noteId")
    suspend fun deleteReminder(noteId: String)
}

@Database(
    entities = [
        NoteEntity::class, TagEntity::class, NoteTag::class, ChecklistItemEntity::class,
        FolderEntity::class, ReminderEntity::class, AttachmentEntity::class, RecordingEntity::class,
        DrawingEntity::class,
    ],
    version = 5,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
}
