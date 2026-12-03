package it.bugnenno.promemoria

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Gli allarmi vengono cancellati al riavvio: qui li ripianifichiamo. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderScheduler.rescheduleAll(context)
    }
}
