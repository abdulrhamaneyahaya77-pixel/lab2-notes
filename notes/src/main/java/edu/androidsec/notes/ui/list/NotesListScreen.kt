package edu.androidsec.notes.ui.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.androidsec.notes.R
import edu.androidsec.notes.appContainer
import edu.androidsec.notes.domain.Note
import edu.androidsec.notes.ui.common.NoteRow
import edu.androidsec.notes.ui.navigation.NoteRoute
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun NotesListScreen(onOpenNote: (Long) -> Unit, onSearch: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val container = context.appContainer
    val viewModel: NotesListViewModel = viewModel {
        NotesListViewModel(container.notesRepository, container.pendingDeletions)
    }
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val pending by viewModel.pendingDeletion.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // ЛР3, пункт 5: «Заметка удалена» + «Отменить» ровно до окончательного удаления.
    // Снэкбар показывается и после удаления с экрана заметки: состояние живёт вне экрана.
    LaunchedEffect(pending) {
        val deletion = pending ?: return@LaunchedEffect
        val remaining = deletion.deadline - System.currentTimeMillis()
        if (remaining <= 0) return@LaunchedEffect
        val result = withTimeoutOrNull(remaining) {
            snackbarHostState.showSnackbar(
                message = context.getString(R.string.note_deleted),
                actionLabel = context.getString(R.string.note_undo),
                duration = SnackbarDuration.Indefinite,
            )
        }
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(deletion.noteId)
    }

    NotesListContent(
        notes = notes,
        snackbarHostState = snackbarHostState,
        onOpen = onOpenNote,
        onAdd = { onOpenNote(NoteRoute.NEW_NOTE_ID) },
        onSearch = onSearch,
        onSettings = onSettings,
        onDelete = viewModel::delete,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotesListContent(
    notes: List<Note>?,
    snackbarHostState: SnackbarHostState,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onDelete: (Long) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.list_title)) },
                actions = {
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_title))
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.list_add))
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                notes == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                notes.isEmpty() -> Text(
                    text = stringResource(R.string.list_empty),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                )

                else -> LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(notes, key = { it.id }) { note ->
                        NoteRow(
                            note = note,
                            onClick = { onOpen(note.id) },
                            onDelete = { onDelete(note.id) },
                        )
                    }
                }
            }
        }
    }
}
