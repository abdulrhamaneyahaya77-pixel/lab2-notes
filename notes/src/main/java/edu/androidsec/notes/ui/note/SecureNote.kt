package edu.androidsec.notes.ui.note

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * ЛР3, пункт 6: пока на экране секретная заметка, окно помечено FLAG_SECURE — система
 * не даёт сделать скриншот или запись экрана, а в «Недавних» вместо содержимого пустая
 * миниатюра (на API 33+ дополнительно `setRecentsScreenshotEnabled(false)`).
 * Флаг снимается, как только заметка перестаёт быть секретной или экран закрывается,
 * поэтому скриншоты обычных заметок работают.
 */
@Composable
fun SecureWindowEffect(secure: Boolean) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity, secure) {
        if (secure && activity != null) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.setRecentsScreenshotEnabled(false)
            }
        }
        onDispose {
            if (secure && activity != null) {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activity.setRecentsScreenshotEnabled(true)
                }
            }
        }
    }
}

/**
 * Копирует текст заметки. Для секретной заметки содержимое помечается как чувствительное:
 * система не показывает его в превью буфера обмена и в подсказках клавиатуры.
 */
fun copyNoteText(context: Context, label: String, text: String, sensitive: Boolean) {
    val clip = ClipData.newPlainText(label, text)
    if (sensitive) {
        clip.description.extras = PersistableBundle().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            } else {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
    }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
