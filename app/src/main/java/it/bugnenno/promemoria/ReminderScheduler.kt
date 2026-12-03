package it.bugnenno.promemoria

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

object ReminderScheduler {

    const val CHANNEL_ID = "promemoria"
    const val EXTRA_NOTE_ID = "note_id"
    const val ACTION_FIRE = "it.bugnenno.promemoria.FIRE"
    const val ACTION_FIRE_SNOOZED = "it.bugnenno.promemoria.FIRE_SNOOZED"
    const val ACTION_DONE = "it.bugnenno.promemoria.DONE"
    const val ACTION_SNOOZE = "it.bugnenno.promemoria.SNOOZE"

    /** Pianifica (o annulla) l'allarme principale in base allo stato della nota. */
    fun schedule(context: Context, note: Note) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(context, ACTION_FIRE, note.id)
        val at = note.reminderAt

        if (at == null || note.done || at <= System.currentTimeMillis()) {
            am.cancel(pi)
            return
        }
        setAlarm(am, at, pi)
    }

    /** Allarme "rimanda" separato: per le note ricorrenti non tocca la serie. */
    fun scheduleSnooze(context: Context, noteId: Long, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        setAlarm(am, at, alarmIntent(context, ACTION_FIRE_SNOOZED, noteId))
    }

    /**
     * Per una nota ricorrente il cui orario è già passato (telefono spento, nota
     * spuntata, modifica...) avanza alla prossima occorrenza futura e la salva.
     */
    fun normalize(context: Context, note: Note): Note {
        val at = note.reminderAt ?: return note
        if (note.repeat == Repeat.NONE || note.done) return note
        val now = System.currentTimeMillis()
        if (at > now) return note
        val updated = note.copy(reminderAt = note.repeat.nextAfter(at, now))
        NoteRepository.getInstance(context).upsert(updated)
        return updated
    }

    /** Annulla tutto: allarme, eventuale "rimanda" e notifica visibile. */
    fun cancel(context: Context, noteId: Long) {
        context.getSystemService(AlarmManager::class.java)
            .cancel(alarmIntent(context, ACTION_FIRE, noteId))
        cancelSnoozeAndNotification(context, noteId)
    }

    fun cancelSnoozeAndNotification(context: Context, noteId: Long) {
        context.getSystemService(AlarmManager::class.java)
            .cancel(alarmIntent(context, ACTION_FIRE_SNOOZED, noteId))
        context.getSystemService(NotificationManager::class.java).cancel(requestCode(noteId))
    }

    fun rescheduleAll(context: Context) {
        NoteRepository.getInstance(context).notes.value.forEach {
            schedule(context, normalize(context, it))
        }
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = context.getString(R.string.channel_desc) }
            nm.createNotificationChannel(channel)
        }
    }

    fun requestCode(noteId: Long): Int = (noteId xor (noteId ushr 32)).toInt()

    /** Intent verso il receiver; azione + URI rendono ogni PendingIntent unico. */
    fun receiverIntent(context: Context, action: String, noteId: Long): Intent =
        Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .setData(Uri.parse("promemoria://note/$noteId"))
            .putExtra(EXTRA_NOTE_ID, noteId)

    private fun setAlarm(am: AlarmManager, at: Long, pi: PendingIntent) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun alarmIntent(context: Context, action: String, noteId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode(noteId),
            receiverIntent(context, action, noteId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
