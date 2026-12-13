package com.notestudio.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.notestudio.app.data.db.AppDatabase
import com.notestudio.app.domain.ChecklistItem
import com.notestudio.app.domain.ChecklistSort
import com.notestudio.app.domain.Folder
import com.notestudio.app.domain.LOCKED_TITLE
import com.notestudio.app.domain.NoteType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PrivacyAndBackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "privacy-test").apply { deleteRecursively(); mkdirs() }
    private val databases = mutableListOf<AppDatabase>()
    private val file = File(root, "backup.zip")

    private fun library(name: String): Triple<NoteRepository, AttachmentStore, AppDatabase> {
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build().also(databases::add)
        val store = AttachmentStore(File(root, name), testCrypto)
        return Triple(NoteRepository(database.notes(), store, testCrypto), store, database)
    }

    private val first = library("first")
    private val repository = first.first
    private val store = first.second

    @After
    fun close() {
        databases.forEach { it.close() }
        root.deleteRecursively()
    }

    private suspend fun export(password: String?) =
        file.outputStream().use { Backup.write(repository.snapshot(), it, password, iterations = 1000) }

    private suspend fun expectRefusal(password: String?, target: NoteRepository) {
        try {
            Backup.read(file, password) { target.merge(it) }
            fail("restored")
        } catch (e: BackupException) {
            assertTrue(target.notes.first().isEmpty())
        }
    }

    private suspend fun seed() {
        repository.save("a", "Diary", "secret words")
        repository.addImage("a", NoteType.TEXT, null) { "photo".byteInputStream() }
        repository.addTag("a", "Personal")
        repository.saveChecklist("b", "List", listOf(ChecklistItem("i", "milk")), ChecklistSort.MANUAL)
        repository.saveFolder(Folder("f", "Home", "mint", "🏠"))
        repository.moveToFolder("b", "f")
    }

    @Test
    fun aPrivateNoteIsUnreadableOnDiskAndMaskedInLists() = runBlocking {
        seed()
        repository.setLocked("a", true)
        repository.setLocked("b", true)

        val stored = first.third.notes().find("a")!!
        assertFalse("secret" in stored.content)
        assertFalse(stored.title == "Diary")
        assertFalse(first.third.notes().items("b").single().text == "milk")
        val listed = repository.notes.first().first { it.id == "a" }
        assertEquals(LOCKED_TITLE, listed.title)
        assertEquals("", listed.content)
        val name = listed.attachments.single().fileName
        assertFalse(store.file(name).readBytes().contentEquals("photo".toByteArray()))
        assertEquals("photo", String(store.bytes(name)!!))

        assertEquals("secret words", repository.find("a")!!.content)
        assertEquals("milk", repository.items("b").single().text)
        repository.save("a", "Diary", "more secrets")
        assertEquals("more secrets", repository.find("a")!!.content)
        assertFalse("secrets" in first.third.notes().find("a")!!.content)

        repository.setLocked("a", false)
        assertEquals("more secrets", first.third.notes().find("a")!!.content)
        assertEquals(1, File(root, "first").listFiles()!!.size)
    }

    @Test
    fun aPrivateFolderLocksWhatMovesIn() = runBlocking {
        seed()
        repository.setFolderLocked("f", true)
        repository.moveToFolder("a", "f")
        assertEquals(setOf(true), repository.notes.first().map { it.isLocked }.toSet())
        assertTrue(repository.hasPrivateContent())

        repository.setFolderLocked("f", false)
        assertEquals(setOf(false), repository.notes.first().map { it.isLocked }.toSet())
        assertFalse(repository.hasPrivateContent())
    }

    @Test
    fun aBackupRestoresIntoAnEmptyLibraryAndRepeatsChangeNothing() = runBlocking {
        seed()
        repository.setLocked("a", true)
        export("open sesame")
        assertTrue(Backup.isEncrypted(file))
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("secret"))

        val (target, targetStore, _) = library("second")
        val summary = Backup.read(file, "open sesame") { target.merge(it) }
        assertEquals(2, summary.added)
        val diary = target.find("a")!!
        assertTrue(diary.isLocked)
        assertEquals("secret words", diary.content)
        assertEquals("photo", String(targetStore.bytes(diary.attachments.single().fileName)!!))
        assertEquals("milk", target.items("b").single().text)
        assertEquals("f", target.notes.first().first { it.id == "b" }.folderId)
        assertEquals(listOf("Personal"), target.notes.first().first { it.id == "a" }.tags)

        val again = Backup.read(file, "open sesame") { target.merge(it) }
        assertEquals(2, again.skipped)
        assertEquals(2, target.notes.first().size)
    }

    @Test
    fun aChangedNoteIsKeptAndTheBackupArrivesBesideIt() = runBlocking {
        seed()
        export(null)
        repository.save("a", "Diary", "newer words")

        val summary = Backup.read(file, null) { repository.merge(it) }
        assertEquals(1, summary.copied)
        assertEquals("newer words", repository.find("a")!!.content)
        val copy = repository.notes.first().single { it.title == "Diary (restored)" }
        assertEquals("secret words", copy.content)
    }

    @Test
    fun aWrongPasswordOrADamagedFileChangesNothing() = runBlocking {
        seed()
        export("right")
        val (target) = library("second")
        expectRefusal("wrong", target)
        expectRefusal(null, target)

        val bytes = file.readBytes()
        // Past the 30 byte header and the name of the first entry, the photo, into its content.
        val content = 30 + bytes[26] + 10
        bytes[content] = (bytes[content] + 1).toByte()
        file.writeBytes(bytes)
        expectRefusal("right", target)

        file.writeText("not a zip")
        expectRefusal(null, target)
    }
}
