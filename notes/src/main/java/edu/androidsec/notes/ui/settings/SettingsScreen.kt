package edu.androidsec.notes.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.androidsec.notes.R
import edu.androidsec.notes.appContainer
import edu.androidsec.notes.domain.NoteRules
import edu.androidsec.notes.settings.SecretTemplateStore
import edu.androidsec.notes.ui.input.RejectingInputTransformation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** ЛР4, пункт 5: настройка шаблона новой секретной заметки (хранится зашифрованным). */
class SettingsViewModel(private val store: SecretTemplateStore) : ViewModel() {

    val template = TextFieldState()

    /** Те же правила, что у текста заметки: шаблон станет её текстом. */
    val templateTransformation = RejectingInputTransformation(NoteRules::checkBody) {}

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _saved = Channel<Unit>(Channel.CONFLATED)
    val saved = _saved.receiveAsFlow()

    init {
        viewModelScope.launch {
            template.setTextAndPlaceCursorAtEnd(store.template.first())
            _loading.value = false
        }
    }

    fun save() {
        val text = template.text.toString()
        if (NoteRules.checkBody(text) != null) return
        viewModelScope.launch {
            store.save(text)
            _saved.send(Unit)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val container = context.appContainer
    val viewModel: SettingsViewModel = viewModel { SettingsViewModel(container.secretTemplateStore) }
    val loading by viewModel.loading.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.saved.collect {
            Toast.makeText(context, R.string.settings_template_saved, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.note_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.settings_template_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.settings_template_hint), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                state = viewModel.template,
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading,
                label = { Text(stringResource(R.string.settings_template_label)) },
                supportingText = {
                    Text("${viewModel.template.text.length} / ${NoteRules.BODY_MAX_LENGTH}")
                },
                inputTransformation = viewModel.templateTransformation,
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 5),
            )
            Button(onClick = viewModel::save, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.note_save))
            }
        }
    }
}
