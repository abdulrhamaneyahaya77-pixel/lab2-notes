package edu.androidsec.notes.ui.note

import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.androidsec.notes.R
import edu.androidsec.notes.appContainer
import edu.androidsec.notes.domain.NoteError
import edu.androidsec.notes.domain.NoteRules
import edu.androidsec.notes.photo.PhotoStore
import edu.androidsec.notes.photo.rememberPhotoPicker
import edu.androidsec.notes.reminder.rememberNotificationPermission
import edu.androidsec.notes.share.ShareNote

@Composable
fun NoteScreen(noteId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val container = context.appContainer
    val viewModel: NoteViewModel = viewModel(key = "note-$noteId") {
        NoteViewModel(
            noteId,
            container.notesRepository,
            container.photoStore,
            container.reminderScheduler,
            container.pendingDeletions,
            container.secretTemplateStore,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // ЛР3, пункт 6: окно секретной заметки нельзя снять на скриншот и увидеть в «Недавних».
    SecureWindowEffect(secure = state.isSecret)

    // Системные диалоги (разрешение, выбор фото) живут в UI; результат уходит во ViewModel.
    val requestNotificationPermission = rememberNotificationPermission(onGranted = viewModel::scheduleReminder)
    val pickPhoto = rememberPhotoPicker(onPicked = viewModel::onPhotoPicked)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is NoteEvent.Message -> Toast.makeText(context, event.resId, Toast.LENGTH_SHORT).show()
                NoteEvent.Close -> onBack()
            }
        }
    }

    NoteContent(
        state = state,
        viewModel = viewModel,
        photoStore = container.photoStore,
        onBack = onBack,
        onAttachPhoto = pickPhoto,
        onRemind = requestNotificationPermission,
        onShare = { ShareNote.shareNoteAsFile(context, viewModel.currentNote()) },
        onCopy = {
            copyNoteText(
                context = context,
                label = context.getString(R.string.note_field_body),
                text = viewModel.body.text.toString(),
                sensitive = state.isSecret,
            )
            // С Android 13 система сама показывает подтверждение копирования.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, R.string.note_copied, Toast.LENGTH_SHORT).show()
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteContent(
    state: NoteUiState,
    viewModel: NoteViewModel,
    photoStore: PhotoStore,
    onBack: () -> Unit,
    onAttachPhoto: () -> Unit,
    onRemind: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (state.isNew) R.string.note_title_new else R.string.note_title_edit))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.note_back),
                        )
                    }
                },
                actions = {
                    if (!state.notFound) {
                        IconButton(onClick = viewModel::delete) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.note_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                // ipc-3: несуществующий id — сообщение вместо пустого редактора.
                state.notFound -> Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.note_not_found), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.note_not_found_hint), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = onBack) { Text(stringResource(R.string.note_back)) }
                }
                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RuleTextField(
                        state = viewModel.title,
                        label = stringResource(R.string.note_field_title),
                        transformation = viewModel.titleTransformation,
                        error = state.titleError,
                        hint = "${viewModel.title.text.length} / ${NoteRules.TITLE_MAX_LENGTH}",
                        lineLimits = TextFieldLineLimits.SingleLine,
                    )
                    RuleTextField(
                        state = viewModel.body,
                        label = stringResource(R.string.note_field_body),
                        transformation = viewModel.bodyTransformation,
                        error = state.bodyError,
                        hint = "${viewModel.body.text.length} / ${NoteRules.BODY_MAX_LENGTH}",
                        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 4),
                    )
                    RuleTextField(
                        state = viewModel.tags,
                        label = stringResource(R.string.note_field_tags),
                        transformation = viewModel.tagsTransformation,
                        error = state.tagsError,
                        hint = stringResource(R.string.note_tags_hint),
                        lineLimits = TextFieldLineLimits.SingleLine,
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.note_secret), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.note_secret_hint), style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = state.isSecret, onCheckedChange = viewModel::onSecretChange)
                    }

                    state.photoPath?.let { NotePhoto(path = it, photoStore = photoStore) }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onAttachPhoto) { Text(stringResource(R.string.note_attach_photo)) }
                        if (state.photoPath != null) {
                            OutlinedButton(onClick = viewModel::removePhoto) {
                                Text(stringResource(R.string.note_remove_photo))
                            }
                        }
                    }

                    Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.note_save))
                    }
                    OutlinedButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.note_copy))
                    }
                    OutlinedButton(onClick = onRemind, enabled = !state.isNew, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.note_remind))
                    }
                    OutlinedButton(onClick = onShare, enabled = !state.isNew, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.note_share))
                    }
                    if (state.isNew) {
                        Text(stringResource(R.string.note_save_first), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Поле с белым списком: под полем — причина отказа или подсказка. */
@Composable
private fun RuleTextField(
    state: TextFieldState,
    label: String,
    transformation: InputTransformation,
    error: NoteError?,
    hint: String,
    lineLimits: TextFieldLineLimits,
) {
    OutlinedTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        supportingText = { Text(if (error != null) noteErrorText(error) else hint) },
        isError = error != null,
        inputTransformation = transformation,
        lineLimits = lineLimits,
    )
}

@Composable
private fun noteErrorText(error: NoteError): String = stringResource(
    when (error) {
        NoteError.TITLE_TOO_LONG -> R.string.error_title_too_long
        NoteError.TITLE_MULTILINE -> R.string.error_title_multiline
        NoteError.BODY_TOO_LONG -> R.string.error_body_too_long
        NoteError.TAG_INVALID_CHARS -> R.string.error_tag_invalid_chars
        NoteError.TAG_TOO_LONG -> R.string.error_tag_too_long
        NoteError.TAG_EMPTY -> R.string.error_tag_empty
        NoteError.TOO_MANY_TAGS -> R.string.error_too_many_tags
    },
)

@Composable
private fun NotePhoto(path: String, photoStore: PhotoStore) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = photoStore.loadPreview(path)
    }
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = stringResource(R.string.note_photo_description),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
        )
    }
}
