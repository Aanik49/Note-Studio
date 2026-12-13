package com.notestudio.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.notestudio.app.data.db.AppDatabase
import com.notestudio.app.domain.Folder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrganizeRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java,
    ).build()
    private val repository = NoteRepository(database.notes(), AttachmentStore(File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "test-files"), testCrypto), testCrypto)

    @After
    fun close() = database.close()

    private suspend fun note() = repository.notes.first().single()

    @Test
    fun deletingAFolderKeepsItsNotes() = runBlocking {
        repository.save("a", "A", "")
        repository.saveFolder(Folder("f", "Work", "sky", "💼"))
        repository.saveFolder(Folder("g", "Home", "mint", "🏠"))
        repository.moveToFolder("a", "f")

        repository.deleteFolder("f", "g")
        assertEquals("g", note().folderId)
        repository.deleteFolder("g", null)
        assertNull(note().folderId)
        assertEquals(0, repository.folders.first().size)
    }

    @Test
    fun tagsAreSharedByNameAndRemovable() = runBlocking {
        repository.save("a", "A", "")
        repository.addTag("a", "Travel")
        repository.addTag("a", " travel ")
        assertEquals(listOf("Travel"), note().tags)
        repository.deleteTag(repository.tags.first().single().id)
        assertEquals(emptyList<String>(), note().tags)
    }

    @Test
    fun reminderFiresOnceAndNotForDeletedNotes() = runBlocking {
        repository.save("a", "A", "")
        repository.setReminder("a", 5_000)
        assertEquals(mapOf("a" to 5_000L), repository.pendingReminders())
        assertEquals(5_000L, note().reminderAt)

        assertEquals("a", repository.fireReminder("a")?.id)
        assertNull(repository.fireReminder("a"))
        assertNull(note().reminderAt)

        repository.setReminder("a", 9_000)
        repository.delete("a")
        assertNull(repository.fireReminder("a"))
    }
}
