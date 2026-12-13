package com.notestudio.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.notestudio.app.data.db.AppDatabase
import com.notestudio.app.domain.ChecklistItem
import com.notestudio.app.domain.ChecklistSort
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChecklistRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java,
    ).build()
    private var now = 1_000L
    private val repository = NoteRepository(database.notes(), AttachmentStore(File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "test-files"), testCrypto), testCrypto) { now }
    private val items = listOf(
        ChecklistItem("1", "Milk", isChecked = true, checkedAt = 5),
        ChecklistItem("2", "Bread"),
    )

    @After
    fun close() = database.close()

    private suspend fun notes() = repository.notes.first()

    @Test
    fun itemsKeepOrderAndPreviewFollows() = runBlocking {
        repository.saveChecklist("a", "", listOf(ChecklistItem("x", " ")), ChecklistSort.MANUAL)
        assertEquals(0, notes().size)

        repository.saveChecklist("a", "Shop", items, ChecklistSort.MANUAL)
        now = 2_000
        repository.saveChecklist("a", "Shop", items, ChecklistSort.MANUAL)
        assertEquals(1_000L, notes().single().updatedAt)

        repository.saveChecklist("a", "Shop", items.reversed(), ChecklistSort.UNCHECKED_TOP)
        assertEquals(items.reversed(), repository.items("a"))
        assertEquals("Bread, Milk", notes().single().content)
        assertEquals(ChecklistSort.UNCHECKED_TOP, notes().single().checklistSort)
    }

    @Test
    fun duplicateCopiesItemsAndColor() = runBlocking {
        repository.saveChecklist("a", "Shop", items, ChecklistSort.MANUAL)
        repository.setColor("a", "mint")
        repository.setPinned("a", true)
        repository.duplicate("a", "b")

        val copy = notes().single { it.id == "b" }
        assertEquals("Shop (copy)", copy.title)
        assertEquals("mint", copy.colorKey)
        assertEquals(false, copy.isPinned)
        assertEquals(listOf("Milk", "Bread"), repository.items("b").map { it.text })
        assertEquals("Shop\n\n[x] Milk\n[ ] Bread", repository.shareText(notes().single { it.id == "a" }))
    }
}
