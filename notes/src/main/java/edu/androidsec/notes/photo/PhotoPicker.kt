package edu.androidsec.notes.photo

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * ipc-2: выбор фото без разрешений на медиафайлы.
 *
 * Системный Photo Picker (`PickVisualMedia`) работает в процессе системы и возвращает
 * `content://`-URI с временным правом на чтение только выбранного файла. Поэтому в манифесте
 * нет ни `READ_MEDIA_IMAGES`, ни `READ_EXTERNAL_STORAGE`, ни `CAMERA`: приложение не видит
 * галерею целиком. Выбранный файл сразу копируется во внутреннее хранилище (`PhotoStore`).
 */
@Composable
fun rememberPhotoPicker(onPicked: (Uri) -> Unit): () -> Unit {
    val currentOnPicked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        // null — пользователь закрыл выбор, ничего не делаем.
        if (uri != null) currentOnPicked(uri)
    }
    return {
        launcher.launch(
            PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly)
                .build(),
        )
    }
}
