package com.notestudio.app.domain

/** The list order is the manual order; checking an item never moves it. */
data class ChecklistItem(
    val id: String,
    val text: String,
    val isSection: Boolean = false,
    val isChecked: Boolean = false,
    val checkedAt: Long? = null,
)

enum class ChecklistSort(val label: String) {
    MANUAL("Manual order"),
    COMPLETED_BOTTOM("Completed to bottom"),
    UNCHECKED_TOP("Unchecked on top"),
}

/** What is shown. Sorting stays inside each section, and the manual order is untouched. */
fun arrange(items: List<ChecklistItem>, sort: ChecklistSort): List<ChecklistItem> {
    if (sort == ChecklistSort.MANUAL) return items
    val sections = mutableListOf(mutableListOf<ChecklistItem>())
    items.forEach { if (it.isSection) sections += mutableListOf(it) else sections.last() += it }
    return sections.flatMap { section ->
        val (header, rows) = section.partition { it.isSection }
        val (done, open) = rows.partition { it.isChecked }
        header + open + if (sort == ChecklistSort.COMPLETED_BOTTOM) done.sortedByDescending { it.checkedAt } else done
    }
}

fun List<ChecklistItem>.move(id: String, targetId: String): List<ChecklistItem> {
    val from = indexOfFirst { it.id == id }
    val to = indexOfFirst { it.id == targetId }
    if (from < 0 || to < 0 || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** Checked and total items; section titles are not items, and neither are empty rows. */
fun progress(items: List<ChecklistItem>): Pair<Int, Int> {
    val rows = items.filter { !it.isSection && it.text.isNotBlank() }
    return rows.count { it.isChecked } to rows.size
}

fun checklistPreview(items: List<ChecklistItem>): String =
    items.filter { !it.isSection && it.text.isNotBlank() }.joinToString(", ") { it.text }

fun checklistShareText(title: String, items: List<ChecklistItem>): String =
    shareText(
        title,
        items.filter { it.text.isNotBlank() }.joinToString("\n") {
            when {
                it.isSection -> it.text
                it.isChecked -> "[x] ${it.text}"
                else -> "[ ] ${it.text}"
            }
        },
    )
