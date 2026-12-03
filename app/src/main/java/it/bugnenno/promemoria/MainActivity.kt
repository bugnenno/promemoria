package it.bugnenno.promemoria

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.CheckCircle as CheckCircleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: NotesViewModel by viewModels()

    /** Id della nota da aprire quando si tocca una notifica. */
    private var openNoteId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ReminderScheduler.ensureChannel(this)
        readIntent(intent)

        setContent {
            val dark = isSystemInDarkTheme()
            val colors = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = colors) {
                NotificationPermissionRequest()
                App(
                    viewModel = viewModel,
                    openNoteId = openNoteId,
                    onOpenHandled = { openNoteId = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        val id = intent?.getLongExtra(ReminderScheduler.EXTRA_NOTE_ID, -1L) ?: -1L
        if (id != -1L) openNoteId = id
    }
}

// ---------------------------------------------------------------------------
// Permesso notifiche (Android 13+)
// ---------------------------------------------------------------------------

@Composable
private fun NotificationPermissionRequest() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

// ---------------------------------------------------------------------------
// Navigazione: lista <-> editor
// ---------------------------------------------------------------------------

@Composable
private fun App(viewModel: NotesViewModel, openNoteId: Long?, onOpenHandled: () -> Unit) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Note?>(null) }

    LaunchedEffect(openNoteId) {
        if (openNoteId != null) {
            viewModel.find(openNoteId)?.let { editing = it }
            onOpenHandled()
        }
    }

    val current = editing
    if (current == null) {
        NoteListScreen(
            notes = notes,
            onAdd = {
                val now = System.currentTimeMillis()
                editing = Note(now, "", "", null, false, now)
            },
            onOpen = { editing = it },
            onToggleDone = viewModel::toggleDone,
        )
    } else {
        val isNew = viewModel.find(current.id) == null
        NoteEditorScreen(
            initial = current,
            isNew = isNew,
            onSave = { note ->
                if (note.title.isNotBlank() || note.body.isNotBlank()) viewModel.save(note)
                editing = null
            },
            onDelete = {
                viewModel.delete(current.id)
                editing = null
            },
            onCancel = { editing = null },
        )
    }
}

// ---------------------------------------------------------------------------
// Lista note
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteListScreen(
    notes: List<Note>,
    onAdd: () -> Unit,
    onOpen: (Note) -> Unit,
    onToggleDone: (Note) -> Unit,
) {
    var showDone by rememberSaveable { mutableStateOf(true) }

    val sorted = remember(notes, showDone) {
        notes
            .filter { showDone || !it.done }
            .sortedWith(
                compareBy<Note> { it.done }
                    .thenBy { it.reminderAt ?: Long.MAX_VALUE }
                    .thenByDescending { it.createdAt }
            )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Promemoria") },
                actions = {
                    IconButton(onClick = { showDone = !showDone }) {
                        Icon(
                            if (showDone) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircleOutline,
                            contentDescription = if (showDone) "Nascondi completate" else "Mostra completate",
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = "Nuova nota")
            }
        },
    ) { padding ->
        if (sorted.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(
                    "Nessuna nota.\nTocca + per aggiungerne una.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sorted, key = { it.id }) { note ->
                    NoteCard(note, onClick = { onOpen(note) }, onToggleDone = { onToggleDone(note) })
                }
            }
        }
    }
}

@Composable
private fun NoteCard(note: Note, onClick: () -> Unit, onToggleDone: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
            Checkbox(checked = note.done, onCheckedChange = { onToggleDone() })
            Column(Modifier.weight(1f).padding(top = 10.dp)) {
                val deco = if (note.done) TextDecoration.LineThrough else null
                if (note.title.isNotBlank()) {
                    Text(
                        note.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = deco,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (note.body.isNotBlank()) {
                    Text(
                        note.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textDecoration = deco,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                note.reminderAt?.let { at ->
                    val overdue = !note.done && at < System.currentTimeMillis()
                    Row(
                        Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (note.repeat != Repeat.NONE) Icons.Filled.Refresh else Icons.Filled.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (overdue) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            formatDate(at) +
                                (if (note.repeat != Repeat.NONE) " · ${note.repeat.shortLabel}" else "") +
                                (if (overdue) " · scaduto" else ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (overdue) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Editor
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteEditorScreen(
    initial: Note,
    isNew: Boolean,
    onSave: (Note) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    var title by rememberSaveable(initial.id) { mutableStateOf(initial.title) }
    var body by rememberSaveable(initial.id) { mutableStateOf(initial.body) }
    var reminderAt by rememberSaveable(initial.id) { mutableStateOf(initial.reminderAt) }
    var repeat by rememberSaveable(initial.id) { mutableStateOf(initial.repeat) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Se il promemoria viene spostato nel futuro, la nota torna "da fare"
    fun build(): Note {
        val effectiveRepeat = if (reminderAt == null) Repeat.NONE else repeat
        // "Giorni feriali" impostato di sabato/domenica: parte dal lunedì
        val at = reminderAt?.let {
            if (effectiveRepeat == Repeat.WEEKDAYS) Repeat.nextWeekday(toLocal(it)).toMillis() else it
        }
        val reopened = (at != initial.reminderAt || effectiveRepeat != initial.repeat) &&
            (at ?: 0L) > System.currentTimeMillis()
        return initial.copy(
            title = title.trim(),
            body = body.trim(),
            reminderAt = at,
            repeat = effectiveRepeat,
            done = if (reopened) false else initial.done,
        )
    }

    BackHandler { onSave(build()) }

    fun pickDateTime() {
        val start = reminderAt?.let { toLocal(it) } ?: LocalDateTime.now().plusHours(1).withMinute(0)
        DatePickerDialog(
            context,
            { _, y, m, d ->
                TimePickerDialog(
                    context,
                    { _, h, min ->
                        reminderAt = LocalDateTime.of(y, m + 1, d, h, min).toMillis()
                    },
                    start.hour, start.minute, true,
                ).show()
            },
            start.year, start.monthValue - 1, start.dayOfMonth,
        ).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "Nuova nota" else "Modifica") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Annulla")
                    }
                },
                actions = {
                    if (!isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Elimina")
                        }
                    }
                    IconButton(onClick = { onSave(build()) }) {
                        Icon(Icons.Filled.Check, contentDescription = "Salva")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Titolo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Cosa devi fare?") },
                minLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Promemoria", style = MaterialTheme.typography.titleSmall)

            val at = reminderAt
            if (at != null) {
                InputChip(
                    selected = true,
                    onClick = { pickDateTime() },
                    label = { Text(formatDate(at)) },
                    leadingIcon = { Icon(Icons.Filled.Notifications, null, Modifier.size(18.dp)) },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.Close, "Rimuovi promemoria",
                            Modifier.size(18.dp).clickable { reminderAt = null; repeat = Repeat.NONE },
                        )
                    },
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val now = LocalDateTime.now()
                AssistChip(
                    onClick = { reminderAt = now.plusHours(1).toMillis() },
                    label = { Text("Tra 1 ora") },
                )
                val tonight = LocalDate.now().atTime(20, 0)
                if (tonight.isAfter(now)) {
                    AssistChip(onClick = { reminderAt = tonight.toMillis() }, label = { Text("Stasera 20:00") })
                }
                AssistChip(
                    onClick = { reminderAt = LocalDate.now().plusDays(1).atTime(LocalTime.of(9, 0)).toMillis() },
                    label = { Text("Domani 9:00") },
                )
                AssistChip(
                    onClick = { pickDateTime() },
                    label = { Text("Scegli data e ora…") },
                    leadingIcon = { Icon(Icons.Filled.DateRange, null, Modifier.size(18.dp)) },
                )
            }

            if (reminderAt != null) {
                Text("Ripeti", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Repeat.entries.forEach { option ->
                        FilterChip(
                            selected = repeat == option,
                            onClick = { repeat = option },
                            label = { Text(option.label) },
                        )
                    }
                }
                if (repeat == Repeat.WEEKDAYS) {
                    Text(
                        "Da lunedì a venerdì, alla stessa ora.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminare la nota?") },
            text = { Text("L'operazione non si può annullare.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("Elimina") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla") } },
        )
    }
}

// ---------------------------------------------------------------------------
// Utilità date
// ---------------------------------------------------------------------------

private val dateFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm", Locale.ITALIAN)

private fun formatDate(millis: Long): String = toLocal(millis).format(dateFormatter)

