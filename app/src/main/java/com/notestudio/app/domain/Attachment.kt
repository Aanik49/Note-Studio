package com.notestudio.app.domain

enum class AttachmentKind { IMAGE, AUDIO, DRAWING }

data class Attachment(
    val id: String,
    val kind: AttachmentKind,
    val fileName: String,
    val displayName: String,
    val durationMs: Long = 0,
    /** Drawings only: the strokes, so the drawing can be changed later. */
    val strokesFile: String? = null,
)

/** "📷 2  🎙 1" for note cards; empty without attachments. */
fun attachmentSummary(attachments: List<Attachment>): String =
    AttachmentKind.entries.mapNotNull { kind ->
        val count = attachments.count { it.kind == kind }
        val icon = when (kind) {
            AttachmentKind.IMAGE -> "📷"
            AttachmentKind.AUDIO -> "🎙"
            AttachmentKind.DRAWING -> "✏️"
        }
        if (count == 0) null else "$icon $count"
    }.joinToString("  ")

/** "1:05". */
fun durationLabel(millis: Long): String = "%d:%02d".format(millis / 60_000, millis / 1000 % 60)
