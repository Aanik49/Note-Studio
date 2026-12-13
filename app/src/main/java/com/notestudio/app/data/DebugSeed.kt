package com.notestudio.app.data

import com.notestudio.app.data.db.ChecklistItemEntity
import com.notestudio.app.data.db.NoteDao
import com.notestudio.app.data.db.NoteEntity
import com.notestudio.app.data.db.NoteTag
import com.notestudio.app.data.db.TagEntity
import com.notestudio.app.domain.NoteType
import java.time.LocalDate
import java.util.UUID

/** The mock's notes, written once into a new database of debug builds only. */
suspend fun seedSampleNotes(dao: NoteDao) {
    suspend fun add(minutesAgo: Int, title: String, content: String, tag: String?, pinned: Boolean = false) {
        val id = UUID.randomUUID().toString()
        val time = System.currentTimeMillis() - minutesAgo * 60_000L
        val type = if (tag == "List") NoteType.CHECKLIST else NoteType.TEXT
        dao.insert(
            NoteEntity(
                id, title, content, type, "default", pinned, false, false,
                LocalDate.now().toEpochDay(), time, time, null,
            ),
        )
        if (type == NoteType.CHECKLIST) {
            val names = listOf("Milk", "Bread", "Eggs", "Fruits")
            dao.insertItems(names.mapIndexed { i, name -> ChecklistItemEntity("$id-$i", id, name, false, false, null, i) })
        }
        if (tag != null) {
            val tagId = "sample-$tag"
            dao.insertTag(TagEntity(tagId, tag))
            dao.insertNoteTag(NoteTag(id, tagId))
        }
    }
    add(20, "Project Ideas", "Build something amazing...", null, pinned = true)
    add(5, "Shopping List", "Milk, Bread, Eggs, Fruits", "List")
    add(60 * 24, "Trip to Mountains", "Plan itinerary and book hotel...", "Travel")
    add(60 * 26, "Self Care", "Drink water, read a book...", "Personal")
}
