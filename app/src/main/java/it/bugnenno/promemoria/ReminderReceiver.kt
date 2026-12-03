package it.bugnenno.promemoria

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ReminderScheduler.EXTRA_NOTE_ID, -1L)
        if (id == -1L) return
        val repo = NoteRepository.getInstance(context)

        when (intent.action) {
            ReminderScheduler.ACTION_FIRE -> {
                val note = repo.find(id) ?: return
                if (note.done) return
                showNotification(context, note)
                // Nota ricorrente: pianifica subito la prossima occorrenza
                val at = note.reminderAt
                if (note.repeat != Repeat.NONE && at != null) {
                    val next = note.copy(
                        reminderAt = note.repeat.nextAfter(at, System.currentTimeMillis())
                    )
                    repo.upsert(next)
                    ReminderScheduler.schedule(context, next)
                }
            }

            ReminderScheduler.ACTION_FIRE_SNOOZED -> {
                val note = repo.find(id) ?: return
                if (!note.done) showNotification(context, note)
            }

            ReminderScheduler.ACTION_DONE -> {
                val note = repo.find(id) ?: return
                if (note.repeat == Repeat.NONE) {
                    repo.update(id) { it.copy(done = true) }
                    ReminderScheduler.cancel(context, id)
                } else {
                    // ricorrente: chiude solo questa occorrenza, la serie continua
                    ReminderScheduler.cancelSnoozeAndNotification(context, id)
                }
            }

            ReminderScheduler.ACTION_SNOOZE -> {
                val note = repo.find(id) ?: return
                val at = System.currentTimeMillis() + SNOOZE_MS
                ReminderScheduler.cancelSnoozeAndNotification(context, id)
                if (note.repeat == Repeat.NONE) {
                    val snoozed = repo.update(id) { it.copy(reminderAt = at) } ?: return
                    ReminderScheduler.schedule(context, snoozed)
                } else {
                    ReminderScheduler.scheduleSnooze(context, id, at)
                }
            }
        }
    }

    private fun showNotification(context: Context, note: Note) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        ReminderScheduler.ensureChannel(context)
        val code = ReminderScheduler.requestCode(note.id)

        val openApp = PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java)
                .putExtra(ReminderScheduler.EXTRA_NOTE_ID, note.id)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            context, code,
            ReminderScheduler.receiverIntent(context, ReminderScheduler.ACTION_DONE, note.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snooze = PendingIntent.getBroadcast(
            context, code,
            ReminderScheduler.receiverIntent(context, ReminderScheduler.ACTION_SNOOZE, note.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = note.title.ifBlank { "Promemoria" }
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(note.body.ifBlank { "È ora!" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(note.body.ifBlank { "È ora!" }))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .addAction(0, "Fatto", done)
            .addAction(0, "Rimanda 10 min", snooze)
            .build()

        context.getSystemService(NotificationManager::class.java).notify(code, notification)
    }

    companion object {
        private const val SNOOZE_MS = 10 * 60 * 1000L
    }
}
