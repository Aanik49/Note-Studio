package com.notestudio.app.domain

/** What a home screen widget that shows one note may draw. */
sealed interface WidgetState {
    data object NotChosen : WidgetState
    data object Loading : WidgetState
    data object AppLocked : WidgetState
    data object Gone : WidgetState
    data object Private : WidgetState
    data class Show(val note: Note) : WidgetState
}

/**
 * The home screen is outside the app's locks, so a locked app or a private note shows nothing.
 * [notes] and [appLock] are null until read.
 */
fun widgetState(noteId: String?, notes: List<Note>?, appLock: Boolean?): WidgetState {
    if (noteId == null) return WidgetState.NotChosen
    if (notes == null || appLock == null) return WidgetState.Loading
    if (appLock) return WidgetState.AppLocked
    val note = notes.firstOrNull { it.id == noteId } ?: return WidgetState.Gone
    return if (note.isLocked) WidgetState.Private else WidgetState.Show(note)
}
