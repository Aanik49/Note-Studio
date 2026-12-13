package com.notestudio.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.notestudio.app.NoteStudioApp
import com.notestudio.app.data.prefs.Appearance
import com.notestudio.app.domain.NoteType
import com.notestudio.app.ui.security.LockGate
import com.notestudio.app.ui.theme.NoteStudioTheme
import kotlinx.coroutines.launch

/** Picks the note for a sticky note or checklist widget. Exported, as launchers start it. */
class WidgetConfigActivity : ComponentActivity() {
    private val app get() = application as NoteStudioApp

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        // Any app can start this; only a widget of ours is configured.
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider
        if (provider == null || provider.packageName != packageName) {
            finish()
            return
        }
        val checklist = provider.className == ChecklistReceiver::class.java.name
        val type = if (checklist) NoteType.CHECKLIST else NoteType.TEXT

        setContent {
            val look by app.appearance.value.collectAsStateWithLifecycle(initialValue = Appearance())
            val lock by app.appLock.settings.collectAsStateWithLifecycle()
            val notes by app.repository.notes.collectAsStateWithLifecycle(initialValue = null)
            NoteStudioTheme(look) {
                Surface(Modifier.fillMaxSize()) {
                    // Nothing is listed until the lock setting is known and passed.
                    val settings = lock ?: return@Surface
                    if (settings.appLock && !app.appLock.unlocked) {
                        LockGate(true, onCancel = ::finish)
                        return@Surface
                    }
                    val choices = notes?.filter { it.type == type && !it.isLocked } ?: return@Surface
                    Column(Modifier.safeDrawingPadding()) {
                        Text(
                            if (checklist) "Choose a checklist" else "Choose a note",
                            Modifier.padding(16.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (choices.isEmpty()) Text("Nothing to show yet. Private notes are not offered.", Modifier.padding(16.dp))
                        LazyColumn {
                            items(choices, key = { it.id }) { note ->
                                Text(
                                    note.displayTitle,
                                    Modifier.fillMaxWidth().clickable { choose(widgetId, checklist, note.id) }.padding(16.dp),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // The same relock rules as the main screen, or unlocking here would leave the app open.
    override fun onStart() {
        super.onStart()
        app.appLock.onReturn()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) app.appLock.onLeave(false)
    }

    private fun choose(widgetId: Int, checklist: Boolean, noteId: String) {
        lifecycleScope.launch {
            val context = applicationContext
            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)
            updateAppWidgetState(context, glanceId) { it[WIDGET_NOTE] = noteId }
            val widget = if (checklist) ChecklistWidget() else StickyNoteWidget()
            widget.update(context, glanceId)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}
