package com.notestudio.app.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.notestudio.app.MainActivity
import com.notestudio.app.NoteStudioApp
import com.notestudio.app.R
import com.notestudio.app.domain.Note
import kotlinx.coroutines.launch

const val EXTRA_NOTE_ID = "noteId"
private const val ACTION_FIRE = "com.notestudio.app.FIRE"
private const val ACTION_SNOOZE = "com.notestudio.app.SNOOZE"
private const val CHANNEL = "reminders"
private const val SNOOZE_MINUTES = 10

/** The one place that talks to AlarmManager. */
object Reminders {
    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Exact when Android allows it, otherwise the system may deliver it late. */
    fun schedule(context: Context, noteId: String, triggerAt: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val operation = fire(context, noteId)
        if (canBeExact(context)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        }
    }

    fun cancel(context: Context, noteId: String) {
        context.getSystemService(AlarmManager::class.java).cancel(fire(context, noteId))
        context.getSystemService(NotificationManager::class.java).cancel(noteId, 0)
    }

    // The note id is in the data URI, so every note gets its own PendingIntent.
    private fun intent(context: Context, action: String, noteId: String) =
        Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .setData(Uri.fromParts("note", noteId, null))

    private fun broadcast(context: Context, intent: Intent) =
        PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun fire(context: Context, noteId: String) = broadcast(context, intent(context, ACTION_FIRE, noteId))

    fun show(context: Context, note: Note) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .setData(Uri.fromParts("note", note.id, null))
                .putExtra(EXTRA_NOTE_ID, note.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snooze = Notification.Action.Builder(
            null, "Snooze $SNOOZE_MINUTES min", broadcast(context, intent(context, ACTION_SNOOZE, note.id)),
        ).build()
        manager.notify(
            note.id,
            0,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(note.displayTitle)
                .setContentText(note.content)
                // Note text stays off the lock screen unless the user allows it.
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(snooze)
                .build(),
        )
    }
}

/** Alarms firing and the snooze button. Not exported. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val noteId = intent.data?.schemeSpecificPart ?: return
        val app = context.applicationContext as NoteStudioApp
        val result = goAsync()
        app.scope.launch {
            try {
                if (intent.action == ACTION_SNOOZE) {
                    val at = System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L
                    Reminders.cancel(context, noteId)
                    app.repository.setReminder(noteId, at)
                    Reminders.schedule(context, noteId, at)
                } else {
                    app.repository.fireReminder(noteId)?.let { Reminders.show(context, it) }
                }
            } finally {
                result.finish()
            }
        }
    }
}

/** Android drops alarms on reboot and update; this sets them again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as NoteStudioApp
        val result = goAsync()
        app.scope.launch {
            try {
                app.repository.pendingReminders().forEach { (id, at) -> Reminders.schedule(context, id, at) }
            } finally {
                result.finish()
            }
        }
    }
}
