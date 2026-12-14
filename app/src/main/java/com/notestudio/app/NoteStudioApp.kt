package com.notestudio.app

import android.app.Application
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.notestudio.app.billing.Billing
import com.notestudio.app.data.AttachmentStore
import com.notestudio.app.data.NoteRepository
import com.notestudio.app.data.db.AppDatabase
import com.notestudio.app.data.prefs.AppearancePrefs
import com.notestudio.app.data.seedSampleNotes
import com.notestudio.app.security.AppLock
import com.notestudio.app.security.Crypto
import com.notestudio.app.security.deviceKey
import com.notestudio.app.widget.updateWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/** Several saves in a row redraw the widgets once. */
private const val WIDGET_DELAY_MILLIS = 500L

/** Holds the app's single instances; screens reach them through the Application. */
class NoteStudioApp : Application() {
    /** Outlives screens, so a save in flight is not cancelled by leaving the editor. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val database: AppDatabase by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, "notes.db")
            .apply {
                if (BuildConfig.DEBUG) {
                    addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            scope.launch { seedSampleNotes(database.notes()) }
                        }
                    })
                }
            }
            .build()
    }

    private val crypto = Crypto { deviceKey() }

    val repository: NoteRepository by lazy {
        NoteRepository(database.notes(), AttachmentStore(File(filesDir, "attachments"), crypto), crypto)
    }

    val appLock: AppLock by lazy { AppLock(this, scope) }

    val appearance: AppearancePrefs by lazy { AppearancePrefs(this) }

    val billing: Billing by lazy { Billing(this, scope) }

    override fun onCreate() {
        super.onCreate()
        scope.launch { repository.purgeExpired(appearance.value.first().retentionDays) }
        // A widget that is not running keeps its old picture, so tell them when what they show changes.
        scope.launch {
            combine(repository.notes, appLock.settings, appearance.value) { _, _, _ -> }.collectLatest {
                delay(WIDGET_DELAY_MILLIS)
                updateWidgets(this@NoteStudioApp)
            }
        }
    }
}
