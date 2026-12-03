package it.bugnenno.promemoria

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.StateFlow

class NotesViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = NoteRepository.getInstance(app)
    val notes: StateFlow<List<Note>> = repo.notes

    fun find(id: Long): Note? = repo.find(id)

    fun save(note: Note) {
        repo.upsert(note)
        ReminderScheduler.cancelSnoozeAndNotification(getApplication(), note.id)
        ReminderScheduler.schedule(getApplication(), ReminderScheduler.normalize(getApplication(), note))
    }

    fun delete(id: Long) {
        repo.delete(id)
        ReminderScheduler.cancel(getApplication(), id)
    }

    /**
     * Nota semplice: segna/toglie "fatto".
     * Nota ricorrente: spuntarla completa l'occorrenza attuale e passa alla prossima.
     */
    fun toggleDone(note: Note) {
        val app = getApplication<Application>()
        val at = note.reminderAt
        if (note.repeat != Repeat.NONE && at != null && !note.done) {
            val now = System.currentTimeMillis()
            val next = note.copy(reminderAt = note.repeat.nextAfter(maxOf(at, now), now))
            repo.upsert(next)
            ReminderScheduler.cancelSnoozeAndNotification(app, note.id)
            ReminderScheduler.schedule(app, next)
            return
        }
        val updated = note.copy(done = !note.done)
        repo.upsert(updated)
        if (updated.done) ReminderScheduler.cancel(app, note.id)
        else ReminderScheduler.schedule(app, ReminderScheduler.normalize(app, updated))
    }
}
