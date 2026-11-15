package edu.androidsec.notes.reminder

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import edu.androidsec.notes.R

/**
 * ipc-2: разрешение на уведомления.
 *
 * Возвращает лямбду «запросить разрешение и, если оно есть, выполнить [onGranted]».
 * - Запрос идёт только по нажатию «Напомнить», а не при запуске.
 * - До API 33 разрешения нет: сразу [onGranted].
 * - Если система советует объяснить (после первого отказа), сначала диалог с объяснением.
 * - Отказ: сообщение, приложение работает дальше.
 * - Повторный отказ: система больше не показывает запрос, предлагаем открыть настройки.
 */
@Composable
fun rememberNotificationPermission(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentOnGranted by rememberUpdatedState(onGranted)

    var showRationale by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // Советовала ли система объяснение ДО запроса: нужно, чтобы отличить повторный отказ.
    var rationaleBeforeRequest by rememberSaveable { mutableStateOf(false) }

    val prefs = remember(context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            currentOnGranted()
            return@rememberLauncherForActivityResult
        }
        val rationaleAfter = context.shouldShowNotificationRationale()
        when {
            // Первый отказ: система ещё готова спросить снова.
            rationaleAfter -> {
                prefs.edit { putBoolean(KEY_DENIED_ONCE, true) }
                Toast.makeText(context, R.string.permission_denied_toast, Toast.LENGTH_LONG).show()
            }
            // Повторный отказ (только что или раньше): запрос больше не показывается.
            rationaleBeforeRequest || prefs.getBoolean(KEY_DENIED_ONCE, false) -> showSettings = true
            // Диалог закрыли, не ответив: это не отказ, можно спросить в следующий раз.
            else -> Toast.makeText(context, R.string.permission_denied_toast, Toast.LENGTH_LONG).show()
        }
    }

    fun launchRequest() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            rationaleBeforeRequest = context.shouldShowNotificationRationale()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    if (showRationale) {
        AlertDialog(
            onDismissRequest = { showRationale = false },
            title = { Text(stringResource(R.string.permission_rationale_title)) },
            text = { Text(stringResource(R.string.permission_rationale_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showRationale = false
                    launchRequest()
                }) { Text(stringResource(R.string.permission_rationale_continue)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRationale = false
                    Toast.makeText(context, R.string.permission_denied_toast, Toast.LENGTH_LONG).show()
                }) { Text(stringResource(R.string.permission_rationale_cancel)) }
            },
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text(stringResource(R.string.permission_settings_title)) },
            text = { Text(stringResource(R.string.permission_settings_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showSettings = false
                    context.openNotificationSettings()
                }) { Text(stringResource(R.string.permission_settings_open)) }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text(stringResource(R.string.permission_settings_cancel))
                }
            },
        )
    }

    return {
        when {
            context.hasNotificationPermission() -> currentOnGranted()
            context.shouldShowNotificationRationale() -> showRationale = true
            else -> launchRequest()
        }
    }
}

/** Есть ли у приложения право показывать уведомления (до API 33 — всегда). */
fun Context.hasNotificationPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

private fun Context.shouldShowNotificationRationale(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    val activity = findActivity() ?: return false
    return ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
}

private fun Context.openNotificationSettings() {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    if (findActivity() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val PREFS = "notification_permission"
private const val KEY_DENIED_ONCE = "denied_once"
