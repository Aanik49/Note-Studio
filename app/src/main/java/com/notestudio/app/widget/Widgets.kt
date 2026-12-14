package com.notestudio.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.notestudio.app.EXTRA_NEW
import com.notestudio.app.MainActivity
import com.notestudio.app.NoteStudioApp
import com.notestudio.app.data.prefs.Appearance
import com.notestudio.app.data.prefs.ThemeMode
import com.notestudio.app.domain.ChecklistItem
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.NoteType
import com.notestudio.app.domain.WidgetState
import com.notestudio.app.domain.arrange
import com.notestudio.app.domain.widgetState
import com.notestudio.app.reminders.EXTRA_NOTE_ID
import com.notestudio.app.ui.theme.NoteColor

/** Which note a widget shows. */
val WIDGET_NOTE = stringPreferencesKey("noteId")

/** Widgets follow the app's theme choice, and the system's when the app does. */
private class Palette(private val mode: ThemeMode) {
    fun of(light: Color, dark: Color) = ColorProvider(
        day = if (mode == ThemeMode.DARK) dark else light,
        night = if (mode == ThemeMode.LIGHT) light else dark,
    )

    fun card(note: NoteColor = NoteColor.DEFAULT) = of(note.light, note.dark)
    val heading = of(Color(0xFF120A3A), Color(0xFFF2F0FF))
    val muted = of(Color(0xFF6E6890), Color(0xFFA9A4C4))
    val accent = of(Color(0xFF6A3BE1), Color(0xFFB199FF))
    val button = of(Color(0xFFF0E9FF), Color(0xFF2E2650))
}

private val Context.app get() = applicationContext as NoteStudioApp

@Composable
private fun palette(context: Context): Palette {
    val look by context.app.appearance.value.collectAsState(initial = Appearance())
    return Palette(look.theme)
}

/** Each target gets its own data URI, so one widget's tap never reuses another's intent. */
private fun launch(context: Context, extra: String, value: String): Action = actionStartActivity(
    Intent(context, MainActivity::class.java)
        .setData(Uri.fromParts(extra, value, null))
        .putExtra(extra, value)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
)

private fun frame(colors: Palette, note: NoteColor = NoteColor.DEFAULT) =
    GlanceModifier.fillMaxSize().background(colors.card(note)).cornerRadius(20.dp).padding(12.dp)

class QuickNoteWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val colors = palette(context)
        Column(frame(colors), verticalAlignment = Alignment.CenterVertically) {
            Text("Note Studio", style = TextStyle(colors.muted, 12.sp), maxLines = 1)
            Row(GlanceModifier.fillMaxWidth().padding(top = 6.dp)) {
                QuickButton("+ Note", launch(context, EXTRA_NEW, NoteType.TEXT.name), colors)
                Spacer(GlanceModifier.width(8.dp))
                QuickButton("+ List", launch(context, EXTRA_NEW, NoteType.CHECKLIST.name), colors)
            }
        }
    }
}

@Composable
private fun QuickButton(label: String, action: Action, colors: Palette) = Text(
    label,
    GlanceModifier.background(colors.button).cornerRadius(14.dp).padding(horizontal = 12.dp, vertical = 10.dp)
        .clickable(action),
    style = TextStyle(colors.accent, 14.sp, FontWeight.Bold),
    maxLines = 1,
)

/** Shared by the widgets that show one chosen note: every state but the note itself. */
@Composable
private fun ChosenNote(context: Context, show: @Composable (Note, Palette) -> Unit) {
    val notes by context.app.repository.notes.collectAsState(initial = null)
    val lock by context.app.appLock.settings.collectAsState()
    val noteId = currentState<Preferences>()[WIDGET_NOTE]
    val colors = palette(context)
    when (val state = widgetState(noteId, notes, lock?.appLock)) {
        is WidgetState.Show -> show(state.note, colors)
        else -> {
            val message = when (state) {
                WidgetState.NotChosen -> "No note chosen"
                WidgetState.AppLocked -> "Note Studio is locked"
                WidgetState.Gone -> "This note was deleted"
                WidgetState.Private -> "Private note"
                else -> "Loading…"
            }
            val open = noteId?.takeIf { state != WidgetState.Gone }
            Column(
                frame(colors).clickable(
                    if (open != null) launch(context, EXTRA_NOTE_ID, open) else actionStartActivity<MainActivity>(),
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { Text(message, style = TextStyle(colors.muted, 14.sp)) }
        }
    }
}

class StickyNoteWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        ChosenNote(context) { note, colors ->
            val open = launch(context, EXTRA_NOTE_ID, note.id)
            // The list takes no taps below its text, so the frame around it opens the note there.
            Column(frame(colors, NoteColor.of(note.colorKey)).clickable(open)) {
                LazyColumn {
                    item {
                        Column(GlanceModifier.fillMaxWidth().clickable(open)) {
                            Text(note.displayTitle, style = TextStyle(colors.heading, 16.sp, FontWeight.Bold), maxLines = 2)
                            Text(note.content, style = TextStyle(colors.heading, 14.sp))
                        }
                    }
                }
            }
        }
    }
}

class ChecklistWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        ChosenNote(context) { note, colors ->
            // Keyed on the edit time, so ticking an item in the app redraws the list.
            val items by produceState(emptyList<ChecklistItem>(), note.id, note.updatedAt, note.checklistSort) {
                value = arrange(context.app.repository.items(note.id), note.checklistSort)
            }
            val open = launch(context, EXTRA_NOTE_ID, note.id)
            Column(frame(colors, NoteColor.of(note.colorKey)).clickable(open)) {
                Text(note.displayTitle, style = TextStyle(colors.heading, 16.sp, FontWeight.Bold), maxLines = 1)
                LazyColumn {
                    items(items) { item ->
                        val mark = if (item.isSection) "" else if (item.isChecked) "☑  " else "☐  "
                        Text(
                            mark + item.text,
                            GlanceModifier.fillMaxWidth().padding(vertical = 3.dp).clickable(open),
                            style = TextStyle(
                                if (item.isChecked) colors.muted else colors.heading,
                                14.sp,
                                if (item.isSection) FontWeight.Bold else FontWeight.Normal,
                            ),
                        )
                    }
                }
            }
        }
    }
}

class QuickNoteReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = QuickNoteWidget()
}

class StickyNoteReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = StickyNoteWidget()
}

class ChecklistReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ChecklistWidget()
}

suspend fun updateWidgets(context: Context) {
    QuickNoteWidget().updateAll(context)
    StickyNoteWidget().updateAll(context)
    ChecklistWidget().updateAll(context)
}
