package com.notestudio.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.notestudio.app.data.db.AppDatabase
import com.notestudio.app.domain.NoteType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AttachmentRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val dir = File(context.cacheDir, "attachment-test").apply { deleteRecursively() }
    private val store = AttachmentStore(dir, testCrypto)
    private val repository = NoteRepository(database.notes(), store, testCrypto)

    @After
    fun close() {
        database.close()
        dir.deleteRecursively()
    }

    private suspend fun attachments(noteId: String) = repository.notes.first().first { it.id == noteId }.attachments

    private fun recording() = store.newFile("m4a").apply { writeText("sound") }

    @Test
    fun aBlankNoteIsStoredWithItsFirstAttachment() = runBlocking {
        assertTrue(repository.addImage("a", NoteType.TEXT, null) { "bytes".byteInputStream() })
        assertFalse(repository.addImage("a", NoteType.TEXT, null) { null })
        repository.addRecording("a", NoteType.TEXT, null, recording(), 1234)

        val saved = attachments("a")
        assertEquals(listOf("Photo 1", "Recording 1"), saved.map { it.displayName })
        assertEquals(1234, saved[1].durationMs)
        assertEquals("bytes", store.file(saved[0].fileName).readText())
    }

    @Test
    fun picturesReorderAndFilesLeaveWithThem() = runBlocking {
        repository.addImage("a", NoteType.TEXT, null) { "1".byteInputStream() }
        repository.saveDrawing("a", NoteType.TEXT, null, null, recording(), "strokes", 3, 4)
        val (photo, drawing) = attachments("a")

        repository.moveAttachment("a", drawing.id, -1)
        assertEquals(listOf(drawing.id, photo.id), attachments("a").map { it.id })

        repository.removeAttachment("a", drawing.id)
        assertFalse(store.file(drawing.fileName).exists())
        assertFalse(store.file(drawing.strokesFile!!).exists())
        assertTrue(store.file(photo.fileName).exists())
    }

    @Test
    fun duplicateOwnsItsFilesAndPurgeRemovesThem() = runBlocking {
        repository.addImage("a", NoteType.TEXT, null) { "1".byteInputStream() }
        repository.duplicate("a", "b")
        val original = attachments("a").single().fileName
        val copy = attachments("b").single().fileName

        repository.delete("a")
        repository.emptyTrash()
        assertFalse(store.file(original).exists())
        assertTrue(store.file(copy).exists())

        repository.delete("b")
        repository.purge("b")
        assertFalse(store.file(copy).exists())
    }
}
