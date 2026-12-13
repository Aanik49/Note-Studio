package com.notestudio.app.ui.editor

import com.notestudio.app.data.NoteRepository
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.NoteType
import com.notestudio.app.domain.TextSpan
import com.notestudio.app.domain.decodeSpans
import com.notestudio.app.domain.encodeSpans
import kotlinx.coroutines.CoroutineScope

class TextNoteViewModel(
    id: String,
    repository: NoteRepository,
    appScope: CoroutineScope,
    date: Long? = null,
    openTool: Tool? = null,
) : NoteViewModel(id, repository, appScope, NoteType.TEXT, date) {
    // Plain fields: the EditText draws itself, these only mirror it for saving.
    var content = ""
        private set
    var spans: List<TextSpan> = emptyList()
        private set

    init {
        start()
        tool = openTool
    }

    override suspend fun load(note: Note?) {
        content = note?.content.orEmpty()
        spans = decodeSpans(note?.contentSpans.orEmpty())
    }

    override suspend fun persist() = repository.save(id, title, content, encodeSpans(spans), date)

    fun edit(text: String, newSpans: List<TextSpan>) {
        content = text
        spans = newSpans
        changed()
    }
}
