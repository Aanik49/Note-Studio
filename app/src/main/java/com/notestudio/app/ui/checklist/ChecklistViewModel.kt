package com.notestudio.app.ui.checklist

import kotlinx.coroutines.flow.map
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.notestudio.app.data.NoteRepository
import com.notestudio.app.domain.ChecklistItem
import com.notestudio.app.domain.ChecklistSort
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.NoteType
import com.notestudio.app.domain.move
import com.notestudio.app.ui.editor.NoteViewModel
import kotlinx.coroutines.CoroutineScope
import java.util.UUID

class ChecklistViewModel(id: String, repository: NoteRepository, appScope: CoroutineScope, date: Long? = null) :
    NoteViewModel(id, repository, appScope, NoteType.CHECKLIST, date) {
    var items by mutableStateOf(emptyList<ChecklistItem>())
        private set
    /** Every checklist, oldest first, so the side tabs stay put while one is edited. */
    val lists = repository.notes.map { notes -> notes.filter { it.type == NoteType.CHECKLIST }.sortedBy { it.createdAt } }

    var sort by mutableStateOf(ChecklistSort.MANUAL)
        private set

    init {
        start()
    }

    override suspend fun load(note: Note?) {
        items = repository.items(id)
        sort = note?.checklistSort ?: ChecklistSort.MANUAL
    }

    override suspend fun persist() = repository.saveChecklist(id, title, items, sort, date)

    private fun update(newItems: List<ChecklistItem>) {
        items = newItems
        changed()
    }

    fun add(text: String, isSection: Boolean = false) {
        if (text.isBlank() && !isSection) return
        update(items + ChecklistItem(UUID.randomUUID().toString(), text, isSection))
    }

    fun setText(itemId: String, text: String) =
        update(items.map { if (it.id == itemId) it.copy(text = text) else it })

    fun setChecked(itemId: String, checked: Boolean) = update(
        items.map {
            if (it.id != itemId) it
            else it.copy(isChecked = checked, checkedAt = if (checked) System.currentTimeMillis() else null)
        },
    )

    fun remove(itemId: String) = update(items.filterNot { it.id == itemId })

    fun removeChecked() = update(items.filterNot { it.isChecked })

    fun move(itemId: String, targetId: String) = update(items.move(itemId, targetId))

    fun sortBy(mode: ChecklistSort) {
        sort = mode
        changed()
    }
}
