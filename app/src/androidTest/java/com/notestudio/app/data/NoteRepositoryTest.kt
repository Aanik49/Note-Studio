package com.notestudio.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.notestudio.app.data.db.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on a device against an in-memory database, so real notes are never touched. */
@RunWith(AndroidJUnit4::class)
class NoteRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java,
    ).build()
    private var now = 1_000L
    private val repository = NoteRepository(database.notes(), AttachmentStore(File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "test-files"), testCrypto), testCrypto) { now }

    @After
    fun close() = database.close()

    private suspend fun notes() = repository.notes.first()
    private suspend fun trash() = repository.trash.first()

    @Test
    fun savingCreatesThenUpdatesAndSkipsBlankOrUnchanged() = runBlocking {
        repository.save("a", " ", "")
        assertEquals(0, notes().size)

        repository.save("a", "Title", "Body")
        now = 2_000
        repository.save("a", "Title", "Body")
        assertEquals(1_000L, notes().single().updatedAt)

        repository.save("a", "Title", "Body 2")
        val note = notes().single()
        assertEquals("Body 2", note.content)
        assertEquals(1_000L, note.createdAt)
        assertEquals(2_000L, note.updatedAt)
    }

    @Test
    fun lateSaveKeepsPinAndDelete() = runBlocking {
        repository.save("a", "Title", "")
        repository.setPinned("a", true)
        repository.delete("a")
        repository.save("a", "Edited", "")

        assertEquals(0, notes().size)
        val deleted = trash().single()
        assertEquals("Edited", deleted.title)
        assertEquals(true, deleted.isPinned)
    }

    @Test
    fun trashRestoresPurgesAndExpires() = runBlocking {
        repository.save("a", "A", "")
        repository.save("b", "B", "")
        repository.purge("a")
        assertEquals("purge must ignore notes that are not deleted", 2, notes().size)

        repository.delete("a")
        repository.restore("a")
        assertNull(repository.find("a")!!.deletedAt)

        repository.delete("a")
        now += 29 * 86_400_000L
        repository.delete("b")
        now += 2 * 86_400_000L
        repository.purgeExpired(30)
        assertEquals(listOf("b"), trash().map { it.id })

        repository.emptyTrash()
        assertEquals(0, trash().size)
    }
}
