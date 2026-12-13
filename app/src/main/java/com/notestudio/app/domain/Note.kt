package com.notestudio.app.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class NoteType { TEXT, CHECKLIST }

const val LOCKED_TITLE = "🔒 Locked note"

data class Note(
    val id: String,
    val title: String,
    val content: String,
    val type: NoteType,
    val isPinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val tags: List<String>,
    val contentSpans: String = "",
    val checklistSort: ChecklistSort = ChecklistSort.MANUAL,
    val colorKey: String = "default",
    val isFavorite: Boolean = false,
    val folderId: String? = null,
    val noteDate: Long = 0,
    /** Set only while a reminder is still to come or unanswered. */
    val reminderAt: Long? = null,
    val attachments: List<Attachment> = emptyList(),
    /** Private: in lists its title is [LOCKED_TITLE] and its content is empty. */
    val isLocked: Boolean = false,
) {
    val displayTitle: String
        get() = title.ifBlank { content.lineSequence().firstOrNull { it.isNotBlank() } ?: "Untitled" }
}

fun shareText(title: String, content: String): String =
    listOf(title, content).filter { it.isNotBlank() }.joinToString("\n\n")

enum class NoteSort(val label: String) {
    MODIFIED("Recently modified"),
    CREATED("Creation date"),
    TITLE("Alphabetical"),
    OLDEST("Oldest first"),
}

fun List<Note>.sortedBy(sort: NoteSort): List<Note> = when (sort) {
    NoteSort.MODIFIED -> sortedByDescending { it.updatedAt }
    NoteSort.CREATED -> sortedByDescending { it.createdAt }
    NoteSort.TITLE -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayTitle })
    NoteSort.OLDEST -> sortedBy { it.createdAt }
}

/** "Today, 9:15 AM", "Yesterday, 6:20 PM", otherwise the date. */
fun timeLabel(millis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val day = when (time.toLocalDate()) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> DateTimeFormatter.ofPattern(if (time.year == today.year) "d MMM" else "d MMM yyyy", locale).format(time)
    }
    return "$day, ${DateTimeFormatter.ofPattern("h:mm a", locale).format(time)}"
}
