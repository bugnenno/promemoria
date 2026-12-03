package it.bugnenno.promemoria

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Note(
    val id: Long,
    val title: String,
    val body: String,
    val reminderAt: Long?,   // epoch millis, null = nessun promemoria
    val done: Boolean,
    val createdAt: Long,
    val repeat: Repeat = Repeat.NONE,
)

/**
 * Archivio delle note su file JSON (nessuna dipendenza esterna).
 * Singleton condiviso tra Activity e BroadcastReceiver.
 */
class NoteRepository private constructor(context: Context) {

    private val file = File(context.filesDir, "notes.json")
    private val _notes = MutableStateFlow(load())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    fun find(id: Long): Note? = _notes.value.firstOrNull { it.id == id }

    @Synchronized
    fun upsert(note: Note) {
        save(_notes.value.filterNot { it.id == note.id } + note)
    }

    @Synchronized
    fun delete(id: Long) {
        save(_notes.value.filterNot { it.id == id })
    }

    @Synchronized
    fun update(id: Long, transform: (Note) -> Note): Note? {
        val current = find(id) ?: return null
        val updated = transform(current)
        upsert(updated)
        return updated
    }

    private fun load(): List<Note> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Note(
                    id = o.getLong("id"),
                    title = o.optString("title"),
                    body = o.optString("body"),
                    reminderAt = if (o.isNull("reminderAt")) null else o.getLong("reminderAt"),
                    done = o.optBoolean("done"),
                    createdAt = o.optLong("createdAt"),
                    repeat = Repeat.parse(o.optString("repeat")),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(list: List<Note>) {
        _notes.value = list
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("title", n.title)
                    .put("body", n.body)
                    .put("reminderAt", n.reminderAt ?: JSONObject.NULL)
                    .put("done", n.done)
                    .put("createdAt", n.createdAt)
                    .put("repeat", n.repeat.name)
            )
        }
        // scrittura atomica: file temporaneo + rename
        val tmp = File(file.parentFile, "notes.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }

    companion object {
        @Volatile
        private var instance: NoteRepository? = null

        fun getInstance(context: Context): NoteRepository =
            instance ?: synchronized(this) {
                instance ?: NoteRepository(context.applicationContext).also { instance = it }
            }
    }
}
