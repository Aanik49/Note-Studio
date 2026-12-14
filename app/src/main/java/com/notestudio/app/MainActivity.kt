package com.notestudio.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notestudio.app.data.prefs.Appearance
import com.notestudio.app.navigation.AppNav
import com.notestudio.app.reminders.EXTRA_NOTE_ID
import com.notestudio.app.ui.theme.NoteStudioTheme
import com.notestudio.app.ui.theme.isDark

/** Extra asking for a new note: a [com.notestudio.app.domain.NoteType] name. */
const val EXTRA_NEW = "new"

class MainActivity : ComponentActivity() {
    // True while a picker or other screen of ours is up, so picking a photo does not relock at once.
    private var awaitingResult = false

    private val appLock get() = (application as NoteStudioApp).appLock

    // Every launcher goes through here, so it is the one place to see a picker open.
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        awaitingResult = true
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onStart() {
        super.onStart()
        appLock.onReturn()
    }

    override fun onResume() {
        super.onResume()
        awaitingResult = false
        // A subscription can be bought, cancelled or lapse while the app is away.
        (application as NoteStudioApp).billing.refresh()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) appLock.onLeave(awaitingResult)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Only on a fresh start: a recreated activity has already opened it.
        val noteId = intent.getStringExtra(EXTRA_NOTE_ID).takeIf { savedInstanceState == null }
        val newType = intent.getStringExtra(EXTRA_NEW).takeIf { savedInstanceState == null }
        setContent {
            // The splash is all that is drawn before the saved choice arrives.
            val prefs = (application as NoteStudioApp).appearance
            val appearance by prefs.value.collectAsStateWithLifecycle(initialValue = Appearance())
            // Status bar icons must contrast with the app's theme, not only the system's.
            val dark = isDark(appearance.theme)
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            NoteStudioTheme(appearance) { AppNav(noteId, newType) }
        }
    }
}
