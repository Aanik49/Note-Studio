package com.notestudio.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.monthGrid
import com.notestudio.app.ui.components.EmptyState
import com.notestudio.app.ui.components.NoteActions
import com.notestudio.app.ui.components.NoteCard
import com.notestudio.app.ui.theme.LocalAppColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields

@Composable
fun CalendarScreen(
    insets: PaddingValues,
    notes: List<Note>,
    actions: NoteActions,
    onNewNote: (epochDay: Long) -> Unit,
    onNewChecklist: (epochDay: Long) -> Unit,
) {
    var selectedDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var shown by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(shown)
    val selected = LocalDate.ofEpochDay(selectedDay)
    val colors = LocalAppColors.current
    val locale = LocalConfiguration.current.locales[0]
    val firstDay = WeekFields.of(locale).firstDayOfWeek.value

    // A note belongs to its own day and to the day of its pending reminder.
    val zone = ZoneId.systemDefault()
    val byDay = buildMap<LocalDate, MutableList<Note>> {
        notes.forEach { note ->
            val days = setOfNotNull(
                LocalDate.ofEpochDay(note.noteDate),
                note.reminderAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() },
            )
            days.forEach { getOrPut(it) { mutableListOf() }.add(note) }
        }
    }
    val dayNotes = byDay[selected].orEmpty()

    fun show(target: YearMonth) {
        shown = target.toString()
        selectedDay = target.atDay(1).toEpochDay()
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(bottom = insets.calculateBottomPadding()),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "month") {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { show(month.minusMonths(1)) },
                        modifier = Modifier.semantics { contentDescription = "Previous month" },
                    ) { Text("‹", fontSize = 24.sp) }
                    Text(
                        month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)), Modifier.weight(1f),
                        color = colors.heading, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(
                        onClick = { show(month.plusMonths(1)) },
                        modifier = Modifier.semantics { contentDescription = "Next month" },
                    ) { Text("›", fontSize = 24.sp) }
                }
                Row {
                    repeat(7) {
                        Text(
                            DayOfWeek.of((firstDay - 1 + it) % 7 + 1).getDisplayName(TextStyle.SHORT, locale),
                            Modifier.weight(1f), color = colors.muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                        )
                    }
                }
                monthGrid(month, firstDay).chunked(7).forEach { week ->
                    Row {
                        week.forEach { date ->
                            Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                                if (date != null) {
                                    DayCell(date, date == selected, date in byDay) { selectedDay = date.toEpochDay() }
                                }
                            }
                        }
                    }
                }
                Text(
                    selected.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)),
                    Modifier.padding(top = 12.dp), color = colors.heading, fontWeight = FontWeight.Bold,
                )
                Row {
                    TextButton(onClick = { onNewNote(selectedDay) }) { Text("+ New note") }
                    TextButton(onClick = { onNewChecklist(selectedDay) }) { Text("+ New checklist") }
                }
            }
        }
        if (dayNotes.isEmpty()) item(key = "empty") { EmptyState("Nothing on this day") }
        items(dayNotes, key = { it.id }) { NoteCard(it, actions) }
    }
}

/** A dot marks a day with notes or reminders. */
@Composable
private fun DayCell(date: LocalDate, selected: Boolean, marked: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val today = date == LocalDate.now()
    Column(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accent else Color.Transparent)
            .border(1.dp, if (today) colors.accent else Color.Transparent, CircleShape)
            .selectable(selected, onClick = onClick)
            .semantics { contentDescription = if (marked) "$date, has notes" else "$date" },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${date.dayOfMonth}", color = if (selected) Color.White else colors.heading, fontSize = 14.sp)
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (!marked) Color.Transparent else if (selected) Color.White else colors.accent),
        )
    }
}
