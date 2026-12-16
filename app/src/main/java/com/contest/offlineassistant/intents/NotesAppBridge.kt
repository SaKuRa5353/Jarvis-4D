package com.contest.offlineassistant.intents

import android.content.Context
import android.content.Intent
import com.contest.offlineassistant.utils.AppLogger
import java.util.Locale

/**
 * Мост между ассистентом и системным приложением «Заметки».
 *
 * Пытается найти установленное приложение для заметок (по label или по
 * способности обработать ACTION_INSERT с text/plain) и делегировать ему
 * операции создания и просмотра заметок. Если такого приложения нет —
 * возвращает null, чтобы вызывающий код использовал внутреннее хранилище.
 */
object NotesAppBridge {

    private const val TAG = "NotesAppBridge"

    /**
     * Известные пакеты системных приложений заметок (по имени пакета).
     * Проверяются В ПЕРВУЮ очередь — это исключает ложные срабатывания
     * (например, крипто-кошелёк «Keeper» содержит «keep» в label).
     */
    private val knownNotesPackages = listOf(
        "com.miui.notes",           // Xiaomi / MIUI / HyperOS
        "com.android.notes",        // Pixel / stock
        "com.google.android.keep",  // Google Keep
        "com.samsung.android.notes",// Samsung Notes
        "com.sonymobile.notes"      // Sony Notes
    )

    /**
     * Ключевые слова в label, по которым распознаём приложение заметок.
     * «keep» исключён — слишком часто даёт ложные совпадения («Keeper»).
     */
    private val notesLabelKeywords = listOf(
        "заметки", "заметка", "note", "notes", "notepad", "блокнот",
        "memo", "записки"
    )

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun isReady(): Boolean = ::appContext.isInitialized

    /**
     * Найти установленное приложение заметок.
     * Возвращает AppInfo, если найдено приложение, которое:
     *  1) имеет label, содержащий ключевое слово «заметки/notes/keep/…», И запускаемое;
     *  2) либо может обработать ACTION_INSERT с типом text/plain.
     */
    fun findNotesApp(): AppLauncher.AppInfo? {
        if (!isReady()) return null

        val installed = AppLauncher.getInstalledApps()

        // 1) Сначала — по известному имени пакета (самый надёжный способ).
        for (pkg in knownNotesPackages) {
            val match = installed.firstOrNull { it.packageName == pkg }
            if (match != null) {
                AppLogger.d(TAG, "Notes app found by package: ${match.label} (${match.packageName})")
                return match
            }
        }

        // 2) По label (только надёжные ключевые слова, без «keep»).
        //    Дополнительно отсекаем приложения-кошельки и прочее по имени пакета.
        val byLabel = installed.firstOrNull { app ->
            val label = app.label.lowercase(Locale.getDefault())
            val packageLower = app.packageName.lowercase(Locale.getDefault())
            val looksLikeWallet = packageLower.contains("keeper") ||
                packageLower.contains("wallet") ||
                packageLower.contains("crypto") ||
                packageLower.contains("coin")
            !looksLikeWallet && notesLabelKeywords.any { keyword -> label.contains(keyword) }
        }
        if (byLabel != null) {
            AppLogger.d(TAG, "Notes app found by label: ${byLabel.label} (${byLabel.packageName})")
            return byLabel
        }

        // 3) По способности обработать ACTION_INSERT с text/plain.
        val insertIntent = buildInsertIntent("")
        val resolved = appContext.packageManager.resolveActivity(insertIntent, 0)
        if (resolved != null) {
            val packageName = resolved.activityInfo.packageName
            // Исключаем само приложение и низкоуровневые обработчики.
            if (packageName != appContext.packageName) {
                val label = resolved.loadLabel(appContext.packageManager)?.toString()
                if (!label.isNullOrBlank()) {
                    AppLogger.d(TAG, "Notes app found by ACTION_INSERT: $label ($packageName)")
                    return AppLauncher.AppInfo(packageName, label)
                }
            }
        }
        return null
    }

    /** Доступно ли внешнее приложение заметок. */
    fun isNotesAppAvailable(): Boolean = findNotesApp() != null

    /**
     * Создать заметку во внешнем приложении через системный Intent.
     * Делегирует в [NotesIntentHelper], который предпочитает MIUI Заметки.
     * Возвращает true, если удалось передать текст внешнему приложению.
     */
    fun createNote(noteText: String): Boolean {
        if (!isReady()) return false
        return NotesIntentHelper.createNoteViaIntent(appContext, "Заметка от ассистента 4D", noteText)
    }

    /**
     * Найти и отредактировать заметку через AccessibilityService.
     * Требует, чтобы сервис был включён и команда была поставлена в очередь.
     *
     * Возвращает true, если команда успешно добавлена в очередь; фактический
     * результат выполнения доступен через [NotesAutomationManager.lastResult].
     */
    fun editNoteViaAccessibility(searchQuery: String, newText: String, append: Boolean): Boolean {
        if (!isReady()) return false
        if (!NotesAutomationManager.isAccessibilityServiceEnabled(appContext)) {
            NotesAutomationManager.openAccessibilitySettings(appContext)
            return false
        }
        NotesAutomationManager.enqueue(
            NotesAutomationManager.Action.EditNote(searchQuery, newText, append)
        )
        // Открываем приложение заметок, чтобы сервис начал работу.
        openNotesApp()
        return true
    }

    /**
     * Прочитать список системных заметок через AccessibilityService.
     * Открывает приложение «Заметки» и ставит [Action.ListNotes] в очередь.
     * Результат придёт асинхронно через
     * [NotesAutomationManager.onNotesListReadyListener].
     *
     * @return true, если команда поставлена в очередь.
     */
    fun listNotesViaAccessibility(): Boolean {
        if (!isReady()) return false
        if (!NotesAutomationManager.isAccessibilityServiceEnabled(appContext)) {
            NotesAutomationManager.openAccessibilitySettings(appContext)
            return false
        }
        NotesAutomationManager.enqueue(NotesAutomationManager.Action.ListNotes)
        openNotesApp()
        return true
    }

    /**
     * Открыть приложение заметок (для просмотра списка).
     * Возвращает true, если удалось открыть.
     */
    fun openNotesApp(): Boolean {
        if (!isReady()) return false
        val app = findNotesApp() ?: return false
        return AppLauncher.launch(app.packageName)
    }

    /**
     * Построить Intent для создания заметки.
     * Используем ACTION_INSERT с text/plain как наиболее универсальный контракт,
     * а также пробрасываем text/plain через ACTION_SEND как резерв.
     */
    private fun buildInsertIntent(noteText: String): Intent {
        val intent = Intent(Intent.ACTION_INSERT)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_TEXT, noteText)
        intent.putExtra(Intent.EXTRA_TITLE, "Заметка от ассистента 4D")
        return intent
    }
}
