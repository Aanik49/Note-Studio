package com.notestudio.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.notestudio.app.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val NAME = "migration-test.db"

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun version1NotesSurviveTheUpgrade() {
        helper.createDatabase(NAME, 1).apply {
            execSQL(
                "INSERT INTO notes (id, title, content, type, colorKey, isPinned, isFavorite, isArchived, " +
                    "noteDate, createdAt, updatedAt, deletedAt) " +
                    "VALUES ('a', 'Kept', 'Body', 'TEXT', 'default', 1, 0, 0, 0, 1, 2, NULL)",
            )
            close()
        }
        helper.runMigrationsAndValidate(NAME, 5, true).query(
            "SELECT title, content, isPinned, contentSpans, checklistSort FROM notes",
        ).use {
            it.moveToFirst()
            assertEquals(
                listOf("Kept", "Body", "1", "", "MANUAL"),
                (0 until it.columnCount).map(it::getString),
            )
        }
    }
}
