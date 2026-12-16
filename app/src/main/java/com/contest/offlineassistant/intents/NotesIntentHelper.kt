package com.contest.offlineassistant.intents

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.contest.offlineassistant.utils.AppLogger

/**
 * Создание заметки через системный Intent.
 *
 * Предпочтительно работает с Xiaomi/MIUI/HyperOS приложением «Заметки»
 * (пакет `com.miui.notes`), а при его отсутствии — предлагает пользователю
 * выбрать стандартное приложение заметок через `Intent.createChooser`.
 */
object NotesIntentHelper {

    private const val TAG = "NotesIntentHelper"

    /** Пакет системного приложения заметок Xiaomi (MIUI / HyperOS). */
    const val MIUI_NOTES_PACKAGE = "com.miui.notes"

    /**
     * Проверить, установлено ли приложение MIUI «Заметки».
     */
    fun isMiuiNotesInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(MIUI_NOTES_PACKAGE, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * Создать заметку через системный Intent.
     *
     * @param context Контекст.
     * @param title   Заголовок заметки (может быть пустым).
     * @param text    Текст заметки.
     * @return true, если Intent был успешно отправлен.
     */
    fun createNoteViaIntent(context: Context, title: String, text: String): Boolean {
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val intentToStart: Intent = if (isMiuiNotesInstalled(context)) {
                // Направляем напрямую в MIUI Заметки.
                sendIntent.setPackage(MIUI_NOTES_PACKAGE)
                sendIntent
            } else {
                // Открываем системный выбор приложения.
                Intent.createChooser(sendIntent, "Создать заметку")
                    .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }

            context.startActivity(intentToStart)
            AppLogger.d(TAG, "Note creation Intent dispatched (miui=${isMiuiNotesInstalled(context)})")
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to dispatch note creation Intent", e)
            false
        }
    }
}
