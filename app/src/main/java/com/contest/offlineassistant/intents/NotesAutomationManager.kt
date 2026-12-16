package com.contest.offlineassistant.intents

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.contest.offlineassistant.utils.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Контроллер очереди команд для автоматизации приложения «Заметки»
 * через AccessibilityService.
 *
 * Голосовой помощник кладёт сюда [Action], а [NotesAccessibilityService]
 * забирает и исполняет их в порядке очереди.
 */
object NotesAutomationManager {

    private const val TAG = "NotesAutomationManager"

    /** Действия, которые умеет выполнять AccessibilityService. */
    sealed class Action {
        /** Создать и сохранить заметку. */
        data class CreateAndSave(val title: String, val content: String) : Action()

        /** Найти заметку по тексту и изменить её (дописать или заменить). */
        data class EditNote(val searchQuery: String, val newText: String, val append: Boolean) : Action()

        /** Прочитать список заметок, видимых на главном экране приложения. */
        object ListNotes : Action()
    }

    /** Состояние очереди: текущая команда (null — очередь пуста). */
    private val _currentAction = MutableStateFlow<Action?>(null)
    val currentAction: StateFlow<Action?> = _currentAction.asStateFlow()

    private val _lastResult = MutableStateFlow<Result?>(null)
    val lastResult: StateFlow<Result?> = _lastResult.asStateFlow()

    /**
     * Колбэк, вызываемый при завершении команды [Action.ListNotes].
     * Передаёт список прочитанных заметок (null — ошибка/пусто).
     * Устанавливается из MainActivity/IntentRouter для озвучки результата.
     */
    var onNotesListReadyListener: ((List<String>?) -> Unit)? = null

    /** Результат выполнения команды. */
    sealed class Result {
        object Success : Result()

        /** Успешное чтение списка заметок. */
        data class NotesList(val notes: List<String>) : Result()

        data class Failure(val reason: String) : Result()
        object AccessibilityDisabled : Result()
    }

    /** Поставить команду в очередь (заменяет текущую, если та ещё не выполнена). */
    fun enqueue(action: Action) {
        AppLogger.d(TAG, "Enqueue action: $action")
        _currentAction.value = action
        _lastResult.value = null
    }

    /** Пометить текущую команду выполненной. */
    fun complete(result: Result) {
        AppLogger.d(TAG, "Complete with result: $result")
        _lastResult.value = result
        _currentAction.value = null
        // Если это результат чтения списка — уведомляем слушателя.
        if (result is Result.NotesList) {
            onNotesListReadyListener?.invoke(result.notes)
        }
    }

    /** Очистить очередь. */
    fun clear() {
        _currentAction.value = null
        _lastResult.value = null
    }

    /** Проверить, включён ли наш AccessibilityService. */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expected = "${context.packageName}/${NotesAccessibilityService::class.java.name}"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        return enabledServices
            .split(':')
            .any { it.equals(expected, ignoreCase = true) || it.endsWith(NotesAccessibilityService::class.java.simpleName) }
    }

    /** Открыть системные настройки Accessibility, если сервис ещё не включён. */
    fun openAccessibilitySettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to open accessibility settings", e)
            false
        }
    }
}
